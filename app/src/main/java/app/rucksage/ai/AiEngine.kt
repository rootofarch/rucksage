package app.rucksage.ai

import app.rucksage.core.Lang
import app.rucksage.core.Language
import app.rucksage.core.tr
import app.rucksage.nature.speciesNames

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import app.rucksage.core.Storage
import app.rucksage.nature.NatureEngine
import app.rucksage.nature.Ranking
import app.rucksage.nature.SpeciesHit
import app.rucksage.nature.Species
import app.rucksage.nature.AtlasQuestion
import app.rucksage.wiki.RagSource
import app.rucksage.wiki.TextTools
import app.rucksage.wiki.WikiLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

enum class Role { USER, ASSISTANT }

data class ChatMessage(
    val id: Long,
    val role: Role,
    val text: String,
    val sources: List<RagSource> = emptyList(),
    val pending: Boolean = false,
    val note: String? = null,
    val image: String? = null,        // Path of the photo (user messages)
    val aboutImage: Boolean = false,  // The answer is about a photo
    val species: List<SpeciesHit> = emptyList(), // Result of the species recognition for the photo
    val speciesUnclear: Boolean = false,
    /** Title of the handbook chapter shown instead of an AI answer */
    val card: String? = null,
    /** Not written by a language model */
    val fixed: Boolean = false,
)

/** Sources from the emergency handbook have this «address»; the chat then shows the text itself. */
const val GUIDE_URL_PREFIX = "notfall:"
const val ATLAS_SPECIES_PREFIX = "atlas:"
const val ATLAS_REGION_PREFIX = "atlas-region:"

/** Controls the local language model and the chat. */
class AiEngine(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val wiki: WikiLibrary,
    private val nature: NatureEngine,
) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "llama") }.asCoroutineDispatcher()
    private val prefs = ctx.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val ids = AtomicLong(1)

    private val _loadedModel = MutableStateFlow<File?>(null)
    val loadedModel = _loadedModel.asStateFlow()

    /** Optional online AI, off by default */
    val online = OnlineAi(ctx)

    /** Can be asked right now: a model is running on the phone or online AI is switched on */
    val ready = combine(_loadedModel, online.enabled) { m, on -> m != null || on }
        .stateIn(scope, SharingStarted.Eagerly, online.enabled.value)

    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages = _messages.asStateFlow()

    private val _useWiki = MutableStateFlow(prefs.getBoolean("useWiki", true))
    val useWiki = _useWiki.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    /** Is image recognition ready for the loaded model? */
    private val _vision = MutableStateFlow(false)
    val vision = _vision.asStateFlow()

    private var job: Job? = null

    val lastModelName: String? get() = prefs.getString("lastModel", null)

    private val guideCache = HashMap<String, List<GuideEntry>>()

    /** Chapters of the built-in emergency handbook in the selected language (otherwise English). */
    fun guide(language: Language = Lang.current): List<GuideEntry> = guideCache[language.guideFile] ?: try {
        val file = "notfall/" + language.guideFile
        EmergencyGuide.parse(ctx.assets.open(file).bufferedReader().readText()).also { guideCache[language.guideFile] = it }
    } catch (e: Exception) {
        Log.e(TAG, "Notfall-Handbuch", e)
        emptyList()
    }

    fun localModels(): List<File> =
        Storage.modelDir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".gguf") && !f.name.startsWith("mmproj") }
            ?.sortedBy { it.length() } ?: emptyList()

    fun setUseWiki(on: Boolean) {
        _useWiki.value = on
        prefs.edit().putBoolean("useWiki", on).apply()
    }

    fun clearError() {
        _error.value = null
    }

    fun totalRamGb(): Double {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.totalMem / 1e9
    }

    private fun threads(): Int = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)

    fun load(file: File) {
        if (_busy.value) return
        scope.launch {
            _busy.value = true
            _status.value = tr("Loading ${file.name} …")
            _error.value = null
            try {
                val rc = withContext(worker) {
                    LlamaNative.ensureReady(ctx)
                    LlamaNative.unload()
                    LlamaNative.load(file.absolutePath.toByteArray(Charsets.UTF_8), CONTEXT, threads())
                }
                if (rc == LlamaNative.OK) {
                    _loadedModel.value = file
                    prefs.edit().putString("lastModel", file.name).apply()
                    Log.i(TAG, withContext(worker) { LlamaNative.info() })
                    _vision.value = false
                    loadVisionIfAvailable()
                } else {
                    _loadedModel.value = null
                    _error.value = tr("The model could not be loaded. Maybe there is not enough free memory – try a smaller model.")
                }
            } catch (e: Throwable) {
                Log.e(TAG, "load", e)
                _error.value = tr("Error while loading: ${e.message}")
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    /** Image recognition file of the current model (if there is one). */
    fun visionFileFor(model: File?): File? {
        val info = Models.byFile(model?.name ?: return null) ?: return null
        return info.visionFile?.let { File(Storage.modelDir(ctx), it) }
    }

    /** Loads image recognition if the extra file is there (also after a later download). */
    suspend fun loadVisionIfAvailable() {
        val f = visionFileFor(_loadedModel.value) ?: return
        if (!f.exists() || _vision.value) return
        _status.value = tr("Loading image recognition …")
        try {
            val rc = withContext(worker) { LlamaNative.loadVision(f.absolutePath.toByteArray(Charsets.UTF_8), threads()) }
            _vision.value = rc == LlamaNative.OK
            if (rc != LlamaNative.OK) _error.value = tr("Image recognition could not be loaded.")
        } catch (e: Throwable) {
            Log.e(TAG, "vision", e)
        } finally {
            _status.value = null
        }
    }

    fun enableVision() {
        if (_busy.value) return
        scope.launch {
            _busy.value = true
            try {
                loadVisionIfAvailable()
            } finally {
                _busy.value = false
            }
        }
    }

    fun unload() {
        if (_busy.value) stop()
        scope.launch {
            withContext(worker) {
                if (_loadedModel.value != null) LlamaNative.unload()
            }
            _loadedModel.value = null
            _vision.value = false
        }
    }

    fun deleteModel(file: File) {
        scope.launch {
            if (_loadedModel.value == file) {
                withContext(worker) { LlamaNative.unload() }
                _loadedModel.value = null
            }
            file.delete()
        }
    }

    fun newChat() {
        if (_busy.value) stop()
        _messages.value = emptyList()
        ImagePrep.chatDir(ctx).listFiles()?.forEach { it.delete() }
    }

    fun stop() {
        online.abort()
        try {
            if (_loadedModel.value != null) LlamaNative.abort()
        } catch (_: Throwable) {
        }
        job?.cancel()
    }

    /** Asks Gemini, with the same instructions, excerpts and safety rules as the model on the phone. */
    private suspend fun answerOnline(history: List<ChatMessage>, userMsg: ChatMessage, sources: List<RagSource>, imageInChat: Boolean, answerId: Long, about: Species?) {
        _status.value = tr("Asking Gemini (online) …")
        val window = PromptBuilder.cleanHistory(history).takeLast(ONLINE_HISTORY)
        val msgs = PromptBuilder.build(window, userMsg, sources, SOURCE_CHARS * 2, imageInChat, true)
        val jpeg = (window + userMsg).lastOrNull { it.image != null }?.image?.let { File(it) }?.takeIf { it.exists() }?.readBytes()
        val raw = StringBuilder()
        withContext(Dispatchers.IO) {
            try {
                online.stream(msgs, jpeg) { piece ->
                    raw.append(piece)
                    val shown = EatingGuard.withWarning(EatingGuard.clean(raw.toString()), about)
                    updateMsg(answerId) { it.copy(text = shown) }
                }
            } catch (e: java.io.IOException) {
                // stopped or connection lost: keep the text so far
                if (isActive) updateMsg(answerId) { it.copy(note = tr("Error: ${e.message}")) }
            }
        }
        updateMsg(answerId) { it.copy(text = EatingGuard.withWarning(EatingGuard.clean(raw.toString().trim()), about)) }
    }

    private fun updateMsg(id: Long, f: (ChatMessage) -> ChatMessage) {
        _messages.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    /** Photos go to the AI if it can see images or species recognition is installed. */
    fun canTakePhotos(): Boolean = _vision.value || online.enabled.value || nature.installed.value

    fun send(question: String, image: File? = null, knownRanking: Ranking? = null, aboutSpecies: Species? = null) {
        val english = Lang.english
        var q = question.trim()
        if (image != null && q.isEmpty()) q = tr("What can be seen in this photo?")
        if (q.isEmpty() || _busy.value || !ready.value) return
        val useOnline = online.usable()
        var userMsg = ChatMessage(ids.getAndIncrement(), Role.USER, q, image = image?.absolutePath)
        val history0 = _messages.value
        val imageInChat = image != null || history0.any { it.image != null }
        val answer = ChatMessage(ids.getAndIncrement(), Role.ASSISTANT, "", pending = true, aboutImage = imageInChat)
        val history = _messages.value.filter { !it.pending && it.text.isNotBlank() }
        _messages.value = _messages.value + userMsg + answer

        job = scope.launch {
            _busy.value = true
            _error.value = null
            try {
                var sources = emptyList<RagSource>()
                var about = aboutSpecies
                // Emergencies and questions about eating never reach a language model
                val plan = withContext(Dispatchers.Default) {
                    AnswerPlan.of(q, imageInChat, aboutSpecies, guide(), history.mapNotNull { it.card }.toSet()) { runCatching { app.rucksage.RucksageApp.instance.atlas.species }.getOrDefault(emptyList()) }
                }
                if (plan is AnswerPlan.Card) {
                    updateMsg(answer.id) { it.copy(
                        text = plan.chapter.text, card = plan.chapter.title, fixed = true,
                        // not shown, but a follow-up question can use it
                        sources = listOf(RagSource(1, plan.chapter.title, PromptBuilder.guideBook(), GUIDE_URL_PREFIX + plan.chapter.title, plan.chapter.text)),
                    ) }
                    return@launch
                }
                // Species recognition: a specialised model, far more accurate than the language model
                if (image != null && nature.installed.value) {
                    _status.value = tr("Identifying the species …")
                    val ranking = knownRanking ?: runCatching { nature.identify(image) }
                        .onFailure { Log.w(TAG, "species recognition", it) }.getOrNull()
                    if (ranking != null) {
                        userMsg = userMsg.copy(species = ranking.hits, speciesUnclear = ranking.unclear)
                        val updated = userMsg
                        updateMsg(updated.id) { updated }
                        val top = ranking.top
                        if (!ranking.unclear) about = top?.species
                        if (!ranking.unclear && top != null && _useWiki.value && wiki.books.value.isNotEmpty()) {
                            _status.value = tr("Searching the offline library …")
                            wiki.findArticle(speciesNames(top.species, english), SOURCE_CHARS)?.let {
                                sources = listOf(it)
                                updateMsg(answer.id) { a -> a.copy(sources = sources) }
                            }
                        }
                        // Where the species occurs (distribution data, offline)
                        if (!ranking.unclear && top != null) {
                            atlasSpeciesSource(top.species, sources.size + 1)?.let {
                                sources = sources + it
                                updateMsg(answer.id) { a -> a.copy(sources = sources) }
                            }
                        }
                    }
                }
                if (plan is AnswerPlan.Fixed) {
                    val known = plan.species ?: userMsg.species.firstOrNull()?.species?.takeIf { !userMsg.speciesUnclear }
                    val src = known?.let { atlasSpeciesSource(it, 1) }
                    updateMsg(answer.id) { it.copy(text = EatingGuard.answer(known), sources = listOfNotNull(src), fixed = true) }
                    return@launch
                }
                if (image == null) {
                    // Built-in emergency handbook first (checked texts, also without Wikipedia)
                    val guideHits = (plan as AnswerPlan.Search).handbook
                    sources = guideHits.mapIndexed { i, g ->
                        RagSource(i + 1, g.title, PromptBuilder.guideBook(), GUIDE_URL_PREFIX + g.title, g.text)
                    }
                    // Question about one species (from the species list) or about species in a country
                    val species = plan.species
                    about = species ?: plan.deadly
                    if (species != null) {
                        if (_useWiki.value && wiki.books.value.isNotEmpty()) {
                            wiki.findArticle(speciesNames(species, english), SOURCE_CHARS)?.let { sources = sources + it.copy(index = sources.size + 1) }
                        }
                        atlasSpeciesSource(species, sources.size + 1)?.let { sources = sources + it }
                    } else {
                        atlasRegionSource(q, sources.size + 1)?.let { sources = sources + it }
                    }
                    if (species == null && _useWiki.value && wiki.books.value.isNotEmpty() && sources.size < MAX_SOURCES) {
                        _status.value = tr("Searching the offline library …")
                        val wikiSources = wiki.searchForRag(q, MAX_SOURCES - sources.size, SOURCE_CHARS, guideHits.flatMap { it.wikiTitles })
                        sources = sources + wikiSources.mapIndexed { i, s -> s.copy(index = sources.size + i + 1) }
                    }
                    // Follow-up question («and how long?»): keep the sources of the last answer
                    if (sources.isEmpty()) sources = history.lastOrNull { it.role == Role.ASSISTANT }?.sources.orEmpty()
                    if (sources.isNotEmpty()) updateMsg(answer.id) { it.copy(sources = sources) }
                }
                val canSee = useOnline || _vision.value
                if (sources.isEmpty() && !(imageInChat && canSee)) {
                    updateMsg(answer.id) {
                        it.copy(text = if (image != null) AnswerPlan.noPhotoResult() else AnswerPlan.noSource(_useWiki.value && wiki.books.value.isNotEmpty()), fixed = true)
                    }
                    return@launch
                }

                if (useOnline) {
                    answerOnline(history, userMsg, sources, imageInChat, answer.id, about)
                    return@launch
                }
                if (_loadedModel.value == null) {
                    updateMsg(answer.id) { it.copy(note = tr("No internet for online AI, and no model is running on the phone.")) }
                    return@launch
                }
                _status.value = tr("Reading the question …")
                var keepHistory = MAX_HISTORY
                var chars = SOURCE_CHARS
                var rc: Int
                while (true) {
                    val window = PromptBuilder.cleanHistory(history).takeLast(keepHistory)
                    val msgs = PromptBuilder.build(window, userMsg, sources, chars, imageInChat, _vision.value)
                    val roles = msgs.map { it.first.toByteArray(Charsets.UTF_8) }.toTypedArray()
                    val contents = msgs.map { it.second.toByteArray(Charsets.UTF_8) }.toTypedArray()
                    // Send the newest photo of the conversation (for follow-up questions about it)
                    val all = window + userMsg
                    val imgIdx = all.indexOfLast { it.image != null }
                    val imgPath = if (imgIdx >= 0) all[imgIdx].image else null
                    rc = if (imgPath != null && _vision.value && File(imgPath).exists()) {
                        _status.value = tr("Looking at the photo …")
                        val bytes = File(imgPath).readBytes()
                        withContext(worker) { LlamaNative.startTurnImage(roles, contents, bytes, imgIdx + 1, MAX_ANSWER_TOKENS) }
                    } else {
                        withContext(worker) { LlamaNative.startTurn(roles, contents, MAX_ANSWER_TOKENS) }
                    }
                    if (rc != LlamaNative.TOO_LONG) break
                    when {
                        keepHistory > 0 -> keepHistory -= 2
                        chars > 300 && sources.isNotEmpty() -> chars -= 300
                        else -> break
                    }
                }
                when (rc) {
                    LlamaNative.OK -> {}
                    LlamaNative.ABORTED -> return@launch
                    LlamaNative.TOO_LONG -> {
                        updateMsg(answer.id) { it.copy(note = tr("The question is too long for the model.")) }
                        return@launch
                    }
                    else -> {
                        updateMsg(answer.id) { it.copy(note = tr("The AI could not process the question (error $rc).")) }
                        return@launch
                    }
                }

                _status.value = tr("Writing …")
                val raw = StringBuilder()
                val stops = stopSequences(sources)
                withContext(worker) {
                    var lastUi = 0L
                    while (isActive) {
                        val piece = LlamaNative.nextPiece() ?: break
                        raw.append(String(piece, Charsets.UTF_8))
                        // Small models sometimes start copying the excerpts: stop then
                        val cut = findStop(raw, stops)
                        if (cut >= 0) {
                            raw.setLength(cut)
                            break
                        }
                        if (Repetition.cutAt(raw) >= 0) break
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 60) {
                            lastUi = now
                            val shown = EatingGuard.withWarning(EatingGuard.clean(TextTools.stripThinking(raw.toString())), about)
                            updateMsg(answer.id) { it.copy(text = shown) }
                        }
                    }
                }
                updateMsg(answer.id) { it.copy(text = EatingGuard.withWarning(EatingGuard.clean(Repetition.clean(TextTools.stripThinking(raw.toString()).trim())), about)) }
            } catch (e: CancellationException) {
                // stopped by the user
            } catch (e: Throwable) {
                Log.e(TAG, "send", e)
                updateMsg(answer.id) { it.copy(note = tr("Error: ${e.message}")) }
            } finally {
                updateMsg(answer.id) {
                    val stopped = it.text.isBlank() && it.note == null
                    it.copy(pending = false, note = if (stopped) tr("Stopped.") else it.note)
                }
                _busy.value = false
                _status.value = null
            }
        }
    }

    /** Profile and distribution of a species as a source for the AI */
    private fun atlasSpeciesSource(s: Species, index: Int): RagSource? = try {
        val atlas = app.rucksage.RucksageApp.instance.atlas
        val text = buildString {
            append(s.displayName)
            if (s.hasCommonName) append(" (").append(s.scientific).append(")")
            append(", ").append(s.groupLabel).append(". ")
            if (s.danger.isNotBlank()) append(tr("Warning: ")).append(s.dangerText).append(". ")
            append(atlas.summary(s, 12)).append(".")
        }
        RagSource(index, tr("Distribution: ") + s.displayName, ATLAS_BOOK, ATLAS_SPECIES_PREFIX + s.scientific, text)
    } catch (e: Exception) {
        Log.w(TAG, "distribution", e)
        null
    }

    /** «Which poisonous plants are there in …?» → species list of the country */
    private fun atlasRegionSource(q: String, index: Int): RagSource? = try {
        val rk = app.rucksage.RucksageApp.instance
        val regions = rk.mapLibrary.regions
        val names = regions.map { r ->
            val en = if (r.iso.length == 2) java.util.Locale("", r.iso).getDisplayCountry(java.util.Locale.ENGLISH) else ""
            val de = if (r.iso.length == 2) java.util.Locale("", r.iso).getDisplayCountry(java.util.Locale.GERMAN) else ""
            r.id to listOf(r.name, en, de).filter { it.isNotBlank() }.distinct()
        }
        val m = AtlasQuestion.match(q, names)
        if (m == null) null else {
            val region = regions.first { it.id == m.regionId }
            val list = rk.atlas.speciesIn(region.id) { AtlasQuestion.fits(it, m.topics) }
            if (list.isEmpty()) null else {
                val text = buildString {
                    append(tr(
                        "Species in ${region.displayName} according to distribution data (observations since 2000, GBIF), most common first: "))
                    append(list.take(25).joinToString("; ") { sp ->
                        sp.displayName + (if (sp.hasCommonName) " (${sp.scientific})" else "") + ", " + sp.groupLabel +
                            (if (sp.danger.isNotBlank()) " – " + sp.dangerText else "")
                    })
                    if (list.size > 25) append(tr(" … and ${list.size - 25} more."))
                }
                RagSource(index, tr("Species in ${region.displayName}"), ATLAS_BOOK, ATLAS_REGION_PREFIX + region.id, text)
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "species list", e)
        null
    }

    private fun stopSequences(sources: List<RagSource>): List<String> {
        val list = mutableListOf(
            "\nFrage:", "\nPassende Auszüge", "\nAuszüge aus", "\nQuestion:", "\nExcerpts from", "<|im_start|>", "<start_of_turn>",
        )
        for (s in sources) {
            list += "\n[${s.index}] ${s.title}"
            list += "[${s.index}] ${s.title}:"
        }
        return list
    }

    private fun findStop(raw: StringBuilder, stops: List<String>): Int {
        var best = -1
        for (st in stops) {
            val i = raw.indexOf(st)
            if (i >= 0 && (best < 0 || i < best)) best = i
        }
        return best
    }

    companion object {
        private const val TAG = "AiEngine"
        const val CONTEXT = 4096
        private const val MAX_ANSWER_TOKENS = 768
        private const val MAX_HISTORY = 6
        private const val MAX_SOURCES = 3
        val ATLAS_BOOK get() = tr("Distribution data")
        private const val ONLINE_HISTORY = 12
        private const val SOURCE_CHARS = 1000
    }
}
