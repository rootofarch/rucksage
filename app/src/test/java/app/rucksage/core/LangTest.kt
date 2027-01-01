package app.rucksage.core

import app.rucksage.maps.MapTileServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class LangTest {
    private val assets = File("src/main/assets")

    @After
    fun reset() = Lang.select(Lang.Choice.DE)

    @Test
    fun templatesFillInValues() {
        I18n.load(
            "xx",
            """{"Library":"Bibliothek-X","{0} articles":"{0} Artikel-X","{0} of {1}":"{0} von {1} X",
               "{0}{1}: {2} of {3}":"{0}{1}: {2}/{3} X","%d h %d min left":"noch %d h %d min X"}""",
        )
        assertEquals("Bibliothek-X", I18n.translate("Library", "xx"))
        assertEquals("1 234 Artikel-X", I18n.translate("1 234 articles", "xx"))
        assertEquals("3 von 7 X", I18n.translate("3 of 7", "xx"))
        // mehrere Platzhalter: die Vorlage mit mehr festem Text gewinnt
        assertEquals("Karte · Teil: 2/5 X", I18n.translate("Karte · Teil: 2 of 5", "xx"))
        assertEquals("noch %d h %d min X", I18n.translate("%d h %d min left", "xx"))
        // Unbekanntes bleibt englisch
        assertEquals("Something new", I18n.translate("Something new", "xx"))
    }

    @Test
    fun allTablesComplete() {
        val list = org.json.JSONArray(File("../tools/i18n/strings.json").readText())
        val strings = (0 until list.length()).map { list.getJSONObject(it) }.filter { !it.optBoolean("unused") }
        assertTrue(strings.size > 500)
        for (l in Language.entries.filter { it != Language.DE && it != Language.EN }) {
            val f = File(assets, "i18n/${l.code}.json")
            assertTrue("fehlt: $f", f.exists())
            val o = JSONObject(f.readText())
            val keys = o.keys().asSequence().toSet()
            val needed = strings.filter { it.optString("only", l.code) == l.code }.map { it.getString("en") }.toSet()
            assertEquals(l.code, needed, keys)
            for (k in keys) {
                val v = o.getString(k)
                assertTrue("$l leer: $k", v.isNotBlank())
                assertEquals("$l Platzhalter: $k", Regex("\\{\\d+\\}").findAll(k).map { it.value }.sorted().toList(),
                    Regex("\\{\\d+\\}").findAll(v).map { it.value }.sorted().toList())
            }
        }
    }

    @Test
    fun trUsesSelectedLanguage() {
        for (l in listOf("fr", "ru", "zh", "ar")) I18n.load(l, File(assets, "i18n/$l.json").readText())

        Lang.select(Lang.Choice.DE)
        assertEquals("Bibliothek", tr("Bibliothek", "Library"))
        Lang.select(Lang.Choice.EN)
        assertEquals("Library", tr("Bibliothek", "Library"))
        assertEquals("Library", tx("Library"))

        Lang.select(Lang.Choice.FR)
        assertEquals("Bibliothèque", tr("Bibliothek", "Library"))
        assertEquals("1 234 articles", tr("1 234 Artikel", "1 234 articles"))
        assertEquals("Langue", tr("Sprache", "Language"))
        assertTrue(Lang.english)
        assertFalse(Lang.current.rtl)

        I18n.load("tr", File(assets, "i18n/tr.json").readText())
        Lang.select(Lang.Choice.TR)
        assertEquals("Kütüphane", tr("Bibliothek", "Library"))
        assertEquals("ölümcül zehirli", tr("tödlich giftig", "deadly poisonous"))
        assertEquals("42 madde", tr("42 Artikel", "42 articles"))
        assertTrue(Lang.english)

        Lang.select(Lang.Choice.RU)
        assertEquals("Статей: 42", tr("42 Artikel", "42 articles"))
        assertEquals("5 МБ из 20 МБ", "5 МБ" + tr(" von ", " of ") + "20 МБ")

        Lang.select(Lang.Choice.ZH)
        assertEquals("图书馆", tr("Bibliothek", "Library"))
        assertEquals("剩余 3 小时 12 分钟", String.format(tr("noch %d h %d min", "%d h %d min left"), 3, 12))

        Lang.select(Lang.Choice.AR)
        assertTrue(Lang.current.rtl)
        assertEquals("المكتبة", tr("Bibliothek", "Library"))
        // Gefahrenhinweise aus der Artenliste
        assertEquals("سام قاتل", tr("tödlich giftig", "deadly poisonous"))
    }

    @Test
    fun mapLabelsPerLanguage() {
        // Ohne Kartendateien bleibt nur die Hintergrund-Ebene; sie trägt hier das Namensfeld
        val fake = """{"version":8,"sources":{"protomaps":{"type":"vector"}},
            "layers":[{"id":"bg","type":"background","metadata":{"label":["get","name:de"]}}]}"""
        val server = MapTileServer { name -> if (name.startsWith("maps/style-")) fake.toByteArray() else null }
        server.start()
        run {
            fun style(path: String): String {
                val c = URL(server.baseUrl + path).openConnection() as HttpURLConnection
                return c.inputStream.readBytes().toString(Charsets.UTF_8).also { c.disconnect() }
            }
            assertTrue(style("/style-light.json").contains("\"name:de\""))
            val fr = style("/fr/style-dark.json")
            assertTrue(fr.contains("\"name:fr\"") && !fr.contains("\"name:de\""))
            assertTrue(style("/ru/style-light.json").contains("\"name:ru\""))
            assertEquals("en", Language.AR.mapLabels)
        }
    }

    /** Every danger note of the species list exists in every language: a warning must never appear half translated. */
    @Test
    fun dangerNotesAreTranslated() {
        val notes = File(assets, "nature/species.tsv").useLines { l -> l.mapNotNull { it.split('\t').getOrNull(6)?.takeIf { d -> d.isNotBlank() } }.toSet() }
        assertTrue(notes.size > 10)
        for (l in Language.entries.filter { it != Language.DE && it != Language.EN }) {
            val keys = JSONObject(File(assets, "i18n/${l.code}.json").readText()).keys().asSequence().toSet()
            assertEquals(l.code, emptySet<String>(), notes - keys)
        }
    }
}
