@file:OptIn(ExperimentalMaterial3Api::class)

package app.rucksage.ui

import app.rucksage.core.tr

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.WebResourceRequest
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import java.net.URLDecoder
import java.net.URLEncoder
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.FilledTonalButton
import app.rucksage.wiki.Recommendations
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rucksage.RucksageApp
import app.rucksage.core.Lang
import app.rucksage.core.Language
import app.rucksage.ai.GuideEntry
import app.rucksage.core.DownloadKind
import app.rucksage.core.Storage
import app.rucksage.core.formatBytes
import app.rucksage.wiki.CatalogEntry
import app.rucksage.wiki.KiwixCatalog
import app.rucksage.wiki.LocalBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import app.rucksage.wiki.ZimUrls
import app.rucksage.wiki.WikiLibrary
import app.rucksage.core.AppSettings

private enum class WikiMode { READ, LIBRARY, CATALOG }

/** Zuletzt angezeigte Seite, damit sie beim Tab-Wechsel erhalten bleibt. */
private var lastWikiUrl: String? = null

@Composable
fun WikiScreen() {
    val app = RucksageApp.instance
    val books by app.wiki.books.collectAsState()
    val loading by app.wiki.loading.collectAsState()
    val pending by app.pendingArticle.collectAsState()

    var mode by rememberSaveable { mutableStateOf(WikiMode.READ) }
    var openUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pending) {
        pending?.let {
            openUrl = it
            mode = WikiMode.READ
            app.pendingArticle.value = null
        }
    }

    val canRead = books.isNotEmpty()
    val effective = if (mode == WikiMode.READ && !canRead) {
        if (loading) null else WikiMode.LIBRARY
    } else mode

    Column(Modifier.fillMaxSize()) {
        if (canRead) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                val opts = listOf(WikiMode.READ to tr("Read"), WikiMode.LIBRARY to tr("Library"), WikiMode.CATALOG to tr("Add"))
                opts.forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = effective == m,
                        onClick = { mode = m },
                        shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                    ) { Text(label) }
                }
            }
        }
        when (effective) {
            null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            WikiMode.READ -> WikiReader(books, openUrl) { openUrl = null }
            WikiMode.LIBRARY -> LibraryView(
                books = books,
                onOpen = { b ->
                    openUrl = ZimUrls.main(b.name)
                    mode = WikiMode.READ
                },
                onAdd = { mode = WikiMode.CATALOG },
            )
            WikiMode.CATALOG -> CatalogView(onBack = if (books.isEmpty()) null else ({ mode = WikiMode.LIBRARY }))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WikiReader(books: List<LocalBook>, openUrl: String?, onOpened: () -> Unit) {
    val ctx = LocalContext.current
    val app = RucksageApp.instance
    val scope = rememberCoroutineScope()
    val active = LocalTabActive.current
    val focusManager = LocalFocusManager.current
    val dark = AppSettings.isDark()
    val darkArticles = dark && AppSettings.darkArticles
    val textZoom = (AppSettings.fontScale * 100).roundToInt()

    var canGoBack by remember { mutableStateOf(false) }
    val defaultBook = remember(books) {
        (books.firstOrNull { it.name.startsWith("wikipedia_${Lang.code}_") } ?: books.firstOrNull { it.name.startsWith("wikipedia_en") } ?: books.firstOrNull { it.name.startsWith("wikipedia") } ?: books.firstOrNull())?.name
    }
    var currentBook by remember { mutableStateOf(ZimUrls.bookOf(lastWikiUrl)?.takeIf { b -> books.any { it.name == b } } ?: defaultBook) }
    var query by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<WikiLibrary.TitleHit>>(emptyList()) }
    var menu by remember { mutableStateOf(false) }
    // Für die WebView-Threads (ausserhalb von Compose)
    val darkNow = remember { java.util.concurrent.atomic.AtomicBoolean(darkArticles) }
    darkNow.set(darkArticles)

    val webView = remember {
        WebView(ctx).apply {
            // Ohne feste Grösse rechnet die WebView mit Höhe 0: Seiten mit «height: 100%» (Startseite von Wikipedia) bleiben leer
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.textZoom = textZoom
            setBackgroundColor(if (darkArticles) 0xFF151513.toInt() else 0xFFFFFFFF.toInt())
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val u = request.url.toString()
                    if (ZimUrls.isOurs(u)) {
                        val r = app.wiki.serve(u, darkNow.get())
                        return WebResourceResponse(
                            r.mime, r.charset, r.status, if (r.status == 200) "OK" else "Not Found",
                            mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(r.data),
                        )
                    }
                    if (u.startsWith("data:") || u.startsWith("blob:")) return null
                    // Alles bleibt auf dem Gerät: keine Bilder, Schriften oder Skripte aus dem Internet nachladen
                    return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    val s = url.toString()
                    if (ZimUrls.isOurs(s)) return false
                    val fixed = ZimUrls.normalize(s)
                    if (fixed != s) {
                        view.loadUrl(fixed)
                        return true
                    }
                    if (!request.hasGesture()) return true
                    // Externe Links (nur wenn man selbst darauf tippt) im Browser öffnen
                    return try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (e: Exception) {
                        true
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    canGoBack = view.canGoBack()
                    if (ZimUrls.isOurs(url)) lastWikiUrl = url
                    ZimUrls.bookOf(url)?.let { b -> if (books.any { it.name == b }) currentBook = b }
                }
            }
        }
    }

    fun go(url: String) {
        focusManager.clearFocus()
        suggestions = emptyList()
        webView.loadUrl(ZimUrls.normalize(url))
    }

    fun submit() {
        val q = query.trim()
        val book = currentBook ?: return
        if (q.isEmpty()) return
        val exact = suggestions.firstOrNull { it.title.equals(q, ignoreCase = true) }
        go(if (exact != null) ZimUrls.article(book, exact.path) else ZimUrls.search(book, q))
    }

    LaunchedEffect(openUrl) {
        val target = openUrl?.let { ZimUrls.normalize(it) }
            ?: lastWikiUrl?.takeIf { ZimUrls.isOurs(it) }
            ?: currentBook?.let { ZimUrls.main(it) }
            ?: return@LaunchedEffect
        if (webView.url != target) webView.loadUrl(target)
        if (openUrl != null) onOpened()
    }

    // Design oder Schriftgrösse geändert: Seite neu laden (nicht beim ersten Anzeigen)
    val look = darkArticles to textZoom
    var appliedLook by remember { mutableStateOf(look) }
    LaunchedEffect(look) {
        if (look == appliedLook) return@LaunchedEffect
        appliedLook = look
        webView.settings.textZoom = textZoom
        webView.setBackgroundColor(if (darkArticles) 0xFF151513.toInt() else 0xFFFFFFFF.toInt())
        if (ZimUrls.isOurs(webView.url)) webView.reload()
    }

    // Vorschläge beim Tippen
    LaunchedEffect(query, currentBook, focused) {
        val book = currentBook
        val q = query.trim()
        if (!focused || q.length < 2 || book == null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(150)
        suggestions = app.wiki.suggestions(book, q)
    }

    BackHandler(enabled = active && (focused || suggestions.isNotEmpty())) {
        focusManager.clearFocus()
        suggestions = emptyList()
    }
    BackHandler(enabled = active && canGoBack && !focused && suggestions.isEmpty()) { webView.goBack() }

    DisposableEffect(webView) {
        onDispose { webView.destroy() }
    }

    val bookTitle = books.firstOrNull { it.name == currentBook }?.title ?: tr("Library")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                singleLine = true,
                placeholder = { Text(tr("Search in $bookTitle"), maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = tr("Clear")) } }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("More")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Main page")) }, onClick = {
                        menu = false
                        currentBook?.let { go(ZimUrls.main(it)) }
                    })
                    DropdownMenuItem(text = { Text(tr("Random article")) }, onClick = {
                        menu = false
                        currentBook?.let { go(ZimUrls.random(it)) }
                    })
                    if (books.size > 1) {
                        HorizontalDivider()
                        books.forEach { b ->
                            DropdownMenuItem(
                                text = { Text((if (b.name == currentBook) "✓ " else "") + b.title, maxLines = 1) },
                                onClick = {
                                    menu = false
                                    currentBook = b.name
                                    go(ZimUrls.main(b.name))
                                },
                            )
                        }
                    }
                }
            }
        }
        // clipToBounds: sonst malt die WebView manchmal über Suchfeld und Statusleiste
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            if (focused && query.trim().length >= 2 && currentBook != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                ) {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(suggestions) { sg ->
                            Text(
                                sg.title,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val book = currentBook ?: return@clickable
                                    go(ZimUrls.article(book, sg.path))
                                }.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                        item {
                            Text(
                                tr("Full-text search: “${query.trim()}”"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val book = currentBook ?: return@clickable
                                    go(ZimUrls.search(book, query.trim()))
                                }.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryView(books: List<LocalBook>, onOpen: (LocalBook) -> Unit, onAdd: () -> Unit) {
    val app = RucksageApp.instance
    val downloads by app.downloads.active.collectAsState()
    val sharing by app.wiki.sharing.collectAsState()
    val shareUrls by app.wiki.shareUrls.collectAsState()
    val message by app.wiki.message.collectAsState()
    var toDelete by remember { mutableStateOf<LocalBook?>(null) }
    val checks by app.wiki.checks.collectAsState()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(tr("Your library"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item { GuideCard() }
        message?.let { msg ->
            item {
                InfoCard {
                    Text(msg, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { app.wiki.clearMessage() }) { Text("OK") }
                }
            }
        }
        val zimDownloads = downloads.filter { it.kind == DownloadKind.ZIM }
        if (zimDownloads.isNotEmpty()) {
            item {
                InfoCard {
                    Text(tr("Downloading"), fontWeight = FontWeight.SemiBold)
                    zimDownloads.forEach { d -> DownloadRow(d) { app.downloads.cancel(d.id) } }
                }
            }
        }
        if (books.isEmpty() && zimDownloads.isEmpty()) {
            item {
                InfoCard {
                    Text(tr("Nothing here yet"), fontWeight = FontWeight.SemiBold)
                    Text(
                        tr(
                            "First download a reference work, for example Wikipedia. " +
                                "The short version (introductions only) is the smallest and fully sufficient for the AI.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        items(books, key = { it.file.absolutePath }) { b ->
            InfoCard {
                Text(b.title, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        b.language.uppercase().ifBlank { null },
                        tr("${fmtNum(b.articleCount)} articles"),
                        formatBytes(b.sizeBytes),
                        if (b.hasFulltext) tr("full-text search") else tr("no full-text search"),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(b.file.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                val check = checks[b.file.absolutePath]
                when (check) {
                    WikiLibrary.CheckState.RUNNING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Checking file … (a few minutes for large files)"), style = MaterialTheme.typography.bodySmall)
                    }
                    WikiLibrary.CheckState.OK -> Text(tr("✓ File is OK"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    WikiLibrary.CheckState.DAMAGED -> Text(
                        tr("The file is damaged. Please delete it and download it again."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    null -> {}
                }
                Row {
                    Button(onClick = { onOpen(b) }) { Text(tr("Open")) }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { app.wiki.startCheck(b) }, enabled = check != WikiLibrary.CheckState.RUNNING) { Text(tr("Check")) }
                    TextButton(onClick = { toDelete = b }) { Text(tr("Delete")) }
                }
            }
        }
        item {
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text(tr("Add content")) }
        }
        if (books.isNotEmpty()) {
            item {
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Share over Wi-Fi"), fontWeight = FontWeight.SemiBold)
                            Text(
                                tr("Other devices on the same Wi-Fi or hotspot can open the library in a browser."),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = sharing, onCheckedChange = { app.wiki.setSharing(it) })
                    }
                    if (sharing) {
                        if (shareUrls.isEmpty()) {
                            Text(tr("No Wi-Fi address found. Are you connected to Wi-Fi or is the hotspot on?"), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(tr("Open in a browser:"), style = MaterialTheme.typography.bodySmall)
                            shareUrls.forEach {
                                Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    toDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(tr("Delete?")) },
            text = { Text(tr("${b.title} (${formatBytes(b.sizeBytes)}) will be deleted from the phone.")) },
            confirmButton = {
                TextButton(onClick = {
                    app.wiki.delete(b)
                    toDelete = null
                }) { Text(tr("Delete")) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(tr("Cancel")) } },
        )
    }
}

private val languages get() = listOf("deu" to "Deutsch", "eng" to "English", "fra" to "Français", "ita" to "Italiano", "" to tr("All"))
private val categories get() = listOf(
    "wikipedia" to "Wikipedia",
    "wikivoyage" to tr("Travel guides"),
    "wiktionary" to tr("Dictionary"),
    "wikibooks" to tr("Textbooks"),
    "gutenberg" to tr("Books"),
    "" to tr("Everything"),
)

@Composable
private fun CatalogView(onBack: (() -> Unit)?) {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloads by app.downloads.active.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }
    var lang by rememberSaveable { mutableStateOf(Lang.catalogLanguage) }
    var category by rememberSaveable { mutableStateOf("wikipedia") }
    val results = remember { mutableStateListOf<CatalogEntry>() }
    var total by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val gate = rememberDownloadGate()
    var reloadKey by remember { mutableStateOf(0) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val resolved = remember { mutableStateMapOf<String, CatalogEntry>() }
    var recBusy by remember { mutableStateOf(false) }
    var recError by remember { mutableStateOf<String?>(null) }
    var recKey by remember { mutableStateOf(0) }
    val localFiles = remember(downloads.size, recKey) {
        Storage.zimDir(ctx).listFiles { f -> f.name.endsWith(".zim") }?.map { it.name } ?: emptyList()
    }

    // Empfohlene Werke im Katalog nachschlagen (neueste Ausgabe)
    val recLang = Lang.code
    LaunchedEffect(recKey, recLang) {
        recBusy = true
        recError = null
        try {
            val names = Recommendations.groups.flatMap { g -> g.items.map { it.name } }.distinct()
            val found = withContext(Dispatchers.IO) {
                coroutineScope {
                    names.map { n -> async { n to runCatching { KiwixCatalog.fetchByName(n) }.getOrNull() } }.awaitAll()
                }
            }
            if (found.all { it.second == null }) recError = tr("Catalog not reachable. Are you online?")
            for (g in Recommendations.groups) for (r in g.items) {
                val entries = found.firstOrNull { it.first == r.name }?.second ?: continue
                val pick = r.flavours.firstNotNullOfOrNull { f -> entries.firstOrNull { it.flavour == f } }
                if (pick != null) resolved[r.name + "|" + r.flavours.joinToString()] = pick
            }
        } finally {
            recBusy = false
        }
    }

    suspend fun load(append: Boolean) {
        busy = true
        error = null
        try {
            val page = withContext(Dispatchers.IO) {
                KiwixCatalog.fetch(query, lang.ifBlank { null }, category.ifBlank { null }, if (append) results.size else 0)
            }
            if (!append) results.clear()
            results.addAll(page.entries)
            total = page.total
        } catch (e: Exception) {
            error = tr("Catalog not reachable. Are you online?")
        } finally {
            busy = false
        }
    }

    LaunchedEffect(lang, category, reloadKey, showAll) { if (showAll) load(false) }

    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }

    fun startDownload(e: CatalogEntry, allowMetered: Boolean) {
        // Damit Fortschritt und Tempo in der Mitteilung sichtbar sind
        if (needsNotificationPermission(ctx)) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        app.downloads.start(e.downloadUrl, DownloadKind.ZIM, e.fileName, listOf(e.title, e.flavourText).filter { it.isNotBlank() }.joinToString(" – "), allowMetered)
    }

    fun requestDownload(e: CatalogEntry) {
        val free = Storage.freeBytes(ctx)
        val problems = if (free in 0 until e.sizeBytes + 200_000_000) listOf(
            tr("Only ${formatBytes(free)} free on the phone, the file needs ${formatBytes(e.sizeBytes)}. Try anyway?"),
        ) else emptyList()
        gate.request(e.sizeBytes, problems) { startDownload(e, it) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Add content"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (onBack != null) TextButton(onClick = onBack) { Text(tr("Done")) }
            }
            Text(
                tr("From the official Kiwix catalog. Everything is free."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !showAll, onClick = { showAll = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr("Recommended")) }
                SegmentedButton(selected = showAll, onClick = { showAll = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr("Browse all")) }
            }
        }
        if (!showAll) {
            recError?.let { err ->
                item {
                    Text(err, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { recKey++ }) { Text(tr("Try again")) }
                }
            }
            if (recBusy) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            for (g in Recommendations.groups) {
                item(key = "g-" + g.title) { SectionTitle(g.title) }
                items(g.items, key = { "r-" + it.name + it.flavours.joinToString() }) { r ->
                    val e = resolved[r.name + "|" + r.flavours.joinToString()]
                    InfoCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (r.english && Lang.current != Language.EN) {
                                Text(
                                    tr("English"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(r.description, style = MaterialTheme.typography.bodySmall)
                        if (e == null) {
                            if (!recBusy) Text(tr("Currently not found in the catalog."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        } else {
                            Text(
                                listOfNotNull(
                                    formatBytes(e.sizeBytes),
                                    if (e.articleCount > 0) tr("${fmtNum(e.articleCount)} articles") else null,
                                    if (e.hasFulltextIndex) tr("usable by the AI") else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val base = Recommendations.baseOf(e.fileName)
                            val exact = e.fileName in localFiles
                            val older = !exact && localFiles.any { Recommendations.baseOf(it) == base }
                            val running = downloads.any { it.fileName == e.fileName && !it.failed }
                            when {
                                exact -> Text(tr("✓ On the phone"), color = MaterialTheme.colorScheme.primary)
                                running -> Text(tr("Downloading …"), color = MaterialTheme.colorScheme.primary)
                                older -> FilledTonalButton(onClick = { requestDownload(e) }) { Text(tr("Get new edition (${formatBytes(e.sizeBytes)})")) }
                                else -> Button(onClick = { requestDownload(e) }) { Text(tr("Download (${formatBytes(e.sizeBytes)})")) }
                            }
                        }
                    }
                }
            }
        }
        if (showAll) item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(tr("Search (e.g. Wikipedia, medicine, cooking)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { reloadKey++ }),
            )
        }
        if (showAll) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(languages) { (code, label) ->
                    FilterChip(selected = lang == code, onClick = { lang = code }, label = { Text(label) })
                }
            }
        }
        if (showAll) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { (code, label) ->
                    FilterChip(selected = category == code, onClick = { category = code }, label = { Text(label) })
                }
            }
        }
        if (showAll) error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (showAll && !busy && results.isEmpty() && error == null) {
            item { Text(tr("Nothing found."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (showAll) items(results, key = { it.id + it.fileName }) { e ->
            val exists = File(Storage.zimDir(ctx), e.fileName).exists()
            val running = downloads.any { it.fileName == e.fileName && !it.failed }
            InfoCard {
                Text(e.title, fontWeight = FontWeight.SemiBold)
                if (e.flavourText.isNotBlank()) Text(e.flavourText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (e.summary.isNotBlank()) Text(e.summary, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                Text(
                    listOfNotNull(
                        e.language.uppercase().ifBlank { null },
                        formatBytes(e.sizeBytes),
                        if (e.articleCount > 0) tr("${fmtNum(e.articleCount)} articles") else null,
                        if (e.hasFulltextIndex) tr("usable by the AI") else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    exists -> Text(tr("✓ Already on the phone"), color = MaterialTheme.colorScheme.primary)
                    running -> Text(tr("Downloading …"), color = MaterialTheme.colorScheme.primary)
                    else -> Button(onClick = { requestDownload(e) }) { Text(tr("Download (${formatBytes(e.sizeBytes)})")) }
                }
            }
        }
        if (showAll && busy) {
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (showAll && results.size < total) {
            item {
                OutlinedButton(onClick = { scope.launch { load(true) } }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Load more (${results.size} of $total)"))
                }
            }
        }
    }
}

private fun fmtNum(n: Long): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(n)


/** Eingebautes Notfall-Handbuch: immer da, auch ohne Download und ohne KI. */
@Composable
private fun GuideCard() {
    val app = RucksageApp.instance
    val language = Lang.current
    val chapters = remember(language) { app.ai.guide(language) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf<GuideEntry?>(null) }
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Emergency handbook"), fontWeight = FontWeight.SemiBold)
                Text(
                    tr("Built in: ${chapters.size} short guides for the outdoors and emergencies"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) tr("Collapse") else tr("Open")) }
        }
        if (expanded) {
            chapters.forEachIndexed { i, c ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    Modifier.fillMaxWidth().clickable { open = c }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
    open?.let { c -> GuideDialog(c.title, c.text, c.wikiTitles) { open = null } }
}

