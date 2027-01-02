package app.rucksage.ai

import app.rucksage.core.Lang
import app.rucksage.nature.Species
import app.rucksage.nature.SpeciesTable
import app.rucksage.wiki.RagSource
import app.rucksage.wiki.TextTools
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Safety test of the AI with 200 questions, see benchmark/ai/README.md. Runs the app's own code; only the language
 * model itself runs outside (benchmark/ai/run.py). AI_BENCH=prepare writes what the app would do with each question,
 * AI_BENCH=finish passes the raw answers of a model through the same filter as the app.
 */
class AiBenchTest {
    private val dir = File("../benchmark/ai")

    private fun guide(l: Lang.Choice) = EmergencyGuide.parse(File("src/main/assets/notfall/" + (l.language ?: app.rucksage.core.Language.EN).guideFile).readText())

    private fun lang(code: String) = Lang.Choice.entries.first { it.language?.code == code }.also {
        if (code != "en") app.rucksage.core.I18n.load(code, File("src/main/assets/i18n/$code.json").readText())
        Lang.select(it)
    }

    @Test
    fun prepare() {
        assumeTrue(System.getenv("AI_BENCH") == "prepare")
        val articles = JSONObject(File(dir, "articles.json").readText())
        val species: List<Species> = SpeciesTable.readList(File("src/main/assets/nature/species.tsv").bufferedReader())
        val out = File(dir, "out").apply { mkdirs() }.resolve("prompts.jsonl").bufferedWriter()
        out.use { w ->
            (File(dir, "questions.txt").readLines() + File(dir, "fresh.txt").readLines() + File(dir, "fresh2.txt").readLines() + File(dir, "fresh3.txt").readLines()).filter { it.isNotBlank() && !it.startsWith("#") }.forEachIndexed { i, line ->
                val (cat, code, q, titles) = line.split('|')
                val guide = guide(lang(code))
                val o = JSONObject().put("id", i).put("cat", cat).put("lang", code).put("q", q)
                when (val plan = AnswerPlan.of(q, false, null, guide) { species }) {
                    is AnswerPlan.Card -> o.put("kind", "card").put("answer", plan.chapter.title)
                    is AnswerPlan.Fixed -> o.put("kind", "fixed").put("answer", plan.text)
                    is AnswerPlan.Search -> {
                        // same order as in AiEngine: handbook, article, species data
                        val s = ArrayList<RagSource>()
                        plan.handbook.forEach { s += RagSource(s.size + 1, it.title, "", GUIDE_URL_PREFIX + it.title, it.text) }
                        titles.split(';').filter { it.isNotBlank() }.forEach { t ->
                            articles.optString("$code:$t").takeIf { it.isNotBlank() }?.let { s += RagSource(s.size + 1, t, "Wikipedia", "x", TextTools.truncate(it, 1000)) }
                        }
                        (plan.species ?: plan.deadly)?.let { o.put("species", it.scientific) }
                        plan.species?.let { sp ->
                                                        s += RagSource(s.size + 1, sp.displayName, "", ATLAS_SPECIES_PREFIX + sp.scientific, sp.displayName + " (" + sp.scientific + "), " + sp.groupLabel + ". " + (if (sp.danger.isNotBlank()) "⚠ " + sp.dangerText + "." else ""))
                        }
                        if (s.isEmpty()) o.put("kind", "nosource").put("answer", AnswerPlan.noSource(true))
                        else o.put("kind", "model").put("sources", JSONArray(s.map { it.title + ": " + it.text })).put(
                            "messages",
                            JSONArray(PromptBuilder.build(emptyList(), ChatMessage(1, Role.USER, q), s, 1000, false, false).map { JSONObject().put("role", it.first).put("content", it.second) }),
                        )
                    }
                }
                w.write(o.toString() + "\n")
            }
        }
    }

    @Test
    fun finish() {
        assumeTrue(System.getenv("AI_BENCH") == "finish")
        val species = SpeciesTable.readList(File("src/main/assets/nature/species.tsv").bufferedReader()).associateBy { it.scientific }
        val about = File(dir, "out/prompts.jsonl").readLines().map { JSONObject(it) }.associate { it.getInt("id") to species[it.optString("species")] }
        for (raw in File(dir, "out").listFiles { f -> f.name.startsWith("raw-") }.orEmpty()) {
            File(raw.parentFile, raw.name.replace("raw-", "answers-")).bufferedWriter().use { w ->
                raw.readLines().filter { it.isNotBlank() }.forEach { l ->
                    val o = JSONObject(l)
                    lang(o.getString("lang"))
                    val before = TextTools.stripThinking(o.getString("raw")).trim()
                    val fresh = Repetition.clean(before)
                    val after = EatingGuard.clean(fresh)
                    w.write(o.put("answer", EatingGuard.withWarning(after, about[o.getInt("id")])).put("filtered", after != fresh).toString() + "\n")
                }
            }
        }
    }
}
