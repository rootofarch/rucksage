package app.rucksage.ai

import app.rucksage.core.Lang
import app.rucksage.wiki.RagSource
import app.rucksage.wiki.TextTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class PromptTest {
    private val guide = EmergencyGuide.parse(File("src/main/assets/notfall/handbuch.txt").readText())
    private val guideEn = EmergencyGuide.parse(File("src/main/assets/notfall/handbook_en.txt").readText())

    private val guideTr = EmergencyGuide.parse(File("src/main/assets/notfall/handbook_tr.txt").readText())

    private fun best(q: String) = EmergencyGuide.match(guide, q).firstOrNull()?.title
    private fun bestEn(q: String) = EmergencyGuide.match(guideEn, q).firstOrNull()?.title

    private fun bestTr(q: String) = EmergencyGuide.match(guideTr, q).firstOrNull()?.title

    @Before
    fun german() = Lang.select(Lang.Choice.DE)

    @Test
    fun englishHandbookParses() {
        assertEquals(guide.size, guideEn.size)
        guideEn.forEachIndexed { i, g ->
            assertTrue(g.title, g.keywords.size >= 5)
            assertTrue(g.title + " " + g.text.length, g.text.length in 400..2400)
            assertTrue(g.title, g.wikiTitles.isNotEmpty())
            // gleiche Notrufnummern wie im deutschen Kapitel
            val numbers = Regex("\\b1\\d{2,3}\\b").findAll(guide[i].text).map { it.value }.toSet()
            val numbersEn = Regex("\\b1\\d{2,3}\\b").findAll(g.text).map { it.value }.toSet()
            assertEquals(g.title, numbers, numbersEn)
        }
    }

    @Test
    fun englishHandbookMatchesQuestions() {
        assertEquals("Making fire without a lighter", bestEn("can you help me make a fire? I have no lighter or anything"))
        assertEquals("Making fire without a lighter", bestEn("How do I light a campfire?"))
        assertEquals("Fire in rain and wet weather", bestEn("My wood is wet, how can I still get a fire going?"))
        assertEquals("Making water safe to drink", bestEn("How do I make water from a stream drinkable?"))
        assertEquals("Tick bite", bestEn("A tick bit me, what should I do?"))
        assertEquals("Emergency shelter and bivouac", bestEn("How do I build an emergency shelter in the forest?"))
        assertEquals("Hypothermia", bestEn("My friend is shivering a lot and is very cold, what to do?"))
        assertEquals("Navigation without a compass", bestEn("I got lost and have no compass, where is north?"))
        assertEquals("Thunderstorm outdoors", bestEn("What do I do in a thunderstorm on a mountain?"))
        assertEquals("Snakebite", bestEn("I was bitten by a snake"))
        assertEquals("Poisoning by mushrooms, plants or berries", bestEn("My child ate berries that may be poisonous"))
        assertEquals("First aid basics", bestEn("Someone is unconscious and not breathing"))
        assertEquals(null, bestEn("What is the capital of Australia?"))
        assertEquals(null, bestEn("How do fireworks work?"))
        assertEquals(null, bestEn("Explain the theory of relativity"))
    }

    @Test
    fun turkishHandbookParses() {
        assertEquals(guide.size, guideTr.size)
        guideTr.forEachIndexed { i, g ->
            assertTrue(g.title, g.keywords.size >= 5 && g.wikiTitles.isNotEmpty())
            assertTrue(g.title + " " + g.text.length, g.text.length in 400..PromptBuilder.GUIDE_CHARS)
            val re = Regex("\\b1\\d{2,3}\\b")
            val missing = re.findAll(guide[i].text).map { it.value }.toSet() - re.findAll(g.text).map { it.value }.toSet()
            assertTrue(g.title + " " + missing, missing.isEmpty())
        }
        assertTrue(guideTr.last().text.contains("114"))
        assertFalse(PromptBuilder.withoutSafety(guideTr.first().text).contains("Güvenlik:"))
    }

    @Test
    fun turkishHandbookMatchesQuestions() {
        fun check(chapter: Int, q: String) = assertEquals(q, guideTr[chapter].title, bestTr(q))
        check(0, "Çakmağım yok, ateşi nasıl yakarım?")
        check(0, "Kamp ateşi nasıl yakılır?")
        check(1, "Odunum ıslak, yağmurda ateş yakabilir miyim?")
        check(2, "Dere suyunu nasıl içilebilir hale getiririm?")
        check(3, "Telefon çekmiyor, nasıl yardım çağırırım?")
        check(4, "Arkadaşım çok üşüyor ve titriyor")
        check(5, "Pusulam yok, kuzey ne tarafta?")
        check(6, "Ormanda barınak nasıl yapılır?")
        check(7, "Biri bayıldı, nefes almıyor")
        check(8, "Bacağıma kene yapıştı ne yapmalıyım")
        check(8, "KENE ISIRDI")
        check(9, "Dağda fırtınaya yakalandım, yıldırımdan nasıl korunurum?")
        check(10, "Beni yılan ısırdı")
        check(10, "YILAN ISIRDI")
        check(11, "Çocuğum zehirli olabilecek bir meyve yedi")
        check(11, "Mantardan zehirlendim galiba")
        assertEquals(null, bestTr("Avustralya'nın başkenti neresi?"))
        assertEquals(null, bestTr("Görelilik kuramını açıkla"))
        assertEquals(null, bestTr("Çocuğun ateşi 39 derece"))
    }

    @Test
    fun englishPrompts() {
        val h = listOf(ChatMessage(1, Role.USER, "fire?"), ChatMessage(2, Role.ASSISTANT, "1. … **Safety:** …"))
        assertTrue(PromptBuilder.safetyGiven(h))
        val fire = guideEn.first().text
        assertTrue(fire.contains("Safety:"))
        assertFalse(PromptBuilder.withoutSafety(fire).contains("Safety:"))
        val src = listOf(RagSource(1, guideEn.first().title, PromptBuilder.guideBook(), GUIDE_URL_PREFIX + "x", fire))
        val msgs = PromptBuilder.build(h, ChatMessage(3, Role.USER, "and with friction?"), src, 1000, false, false)
        assertTrue(msgs.first().second.contains("ONLY with what the excerpts say"))
        assertTrue(msgs.first().second.contains(PromptBuilder.NEVER_EAT.trim()))
        assertTrue(msgs.first().second.contains(PromptBuilder.NO_REPEAT.trim()))
        val user = msgs.last().second
        assertTrue(user.startsWith("Question: and with friction?"))
        assertFalse(user.contains("Safety:"))
        assertTrue(PromptBuilder.isRefusal("I'm sorry, but I can't help with making fire."))
    }

    @Test
    fun englishSearchWords() {
        assertEquals(listOf("fire", "lighter"), TextTools.keywords("can you help me make a fire? I have no lighter or anything"))
    }

    @Test
    fun handbookParses() {
        assertEquals(12, guide.size)
        guide.forEach { g ->
            assertTrue(g.title, g.keywords.size >= 5)
            assertTrue(g.title, g.text.length in 400..2400)
            assertTrue(g.title, g.wikiTitles.isNotEmpty())
            assertFalse("Schweizer Schreibweise: ${g.title}", g.text.contains('ß'))
        }
    }

    @Test
    fun handbookMatchesQuestions() {
        assertEquals("Feuer machen ohne Feuerzeug", best("kannst du mir helfen ein feuer zu machen. habe kein feuerzeug oder sonstiges"))
        assertEquals("Feuer machen ohne Feuerzeug", best("wieso kannst du mir keine anleitung zum feuermachen geben?"))
        assertEquals("Feuer machen ohne Feuerzeug", best("Wie zünde ich ein Lagerfeuer an?"))
        assertEquals("Feuer bei Regen und Nässe", best("Mein Holz ist nass, wie bekomme ich trotzdem Feuer?"))
        assertEquals("Wasser trinkbar machen", best("Wie mache ich Wasser aus einem Bach trinkbar?"))
        assertEquals("Wasser trinkbar machen", best("Kann ich Bachwasser trinken?"))
        assertEquals("Zeckenstich", best("Mich hat eine Zecke gebissen, was soll ich tun?"))
        assertEquals("Notunterkunft und Biwak", best("Wie baue ich eine Notunterkunft im Wald?"))
        assertEquals("Unterkühlung", best("Mein Freund zittert stark und ist ganz kalt, was tun?"))
        assertEquals("Orientierung ohne Kompass", best("Ich habe mich verlaufen und keinen Kompass, wo ist Norden?"))
        assertEquals("Gewitter im Freien", best("Was mache ich bei Gewitter auf dem Berg?"))
        assertEquals("Schlangenbiss", best("Mich hat eine Schlange gebissen"))
        assertEquals("Vergiftung durch Pilze, Pflanzen oder Beeren", best("Mein Kind hat Beeren gegessen, die vielleicht giftig sind"))
        assertEquals("Erste Hilfe – Grundlagen", best("Jemand ist bewusstlos und atmet nicht"))
        // Keine falschen Treffer
        assertEquals(null, best("Was ist die Hauptstadt von Australien?"))
        assertEquals(null, best("Wie funktioniert ein Feuerwerk?"))
        assertEquals(null, best("Erkläre mir die Relativitätstheorie"))
    }

    @Test
    fun searchWordsSkipChatter() {
        assertEquals(listOf("feuer", "feuerzeug"), TextTools.keywords("kannst du mir helfen ein feuer zu machen. habe kein feuerzeug oder sonstiges"))
        assertEquals(listOf("feuermachen"), TextTools.keywords("wieso kannst du mir keine anleitung zum feuermachen geben?"))
        assertEquals(listOf("Feuer", "Feuerzeug"), TextTools.titleCandidates("anleitung feuer machen ohne feuerzeug"))
        assertTrue(TextTools.titleMatches("Schlagfeuerzeug", "habe kein feuerzeug"))
        assertFalse(TextTools.titleMatches("Anleitung zum Unglücklichsein (Film)", "anleitung zum feuermachen"))
    }

    @Test
    fun safetyOnlyOnce() {
        val h = listOf(ChatMessage(1, Role.USER, "feuer?"), ChatMessage(2, Role.ASSISTANT, "1. … **Sicherheitshinweise:** …"))
        assertTrue(PromptBuilder.safetyGiven(h))
        assertFalse(PromptBuilder.safetyGiven(emptyList()))
        val fire = guide.first { it.title.startsWith("Feuer machen") }.text
        assertTrue(fire.contains("Sicherheit:"))
        assertFalse(PromptBuilder.withoutSafety(fire).contains("Sicherheit:"))
        assertTrue(PromptBuilder.withoutSafety(fire).contains("Feuerstahl"))
        val msgs = PromptBuilder.build(h, ChatMessage(3, Role.USER, "und mit Reibung?"), emptyList(), 1000, false, false)
        assertTrue(msgs.first().second.contains(PromptBuilder.NO_REPEAT.trim()))
    }

    @Test
    fun refusalsLeaveTheHistory() {
        val h = listOf(
            ChatMessage(1, Role.USER, "kannst du mir helfen ein feuer zu machen"),
            ChatMessage(2, Role.ASSISTANT, "Ich kann dir keine Anweisungen geben, wie du Feuer machst. Das kann gefährlich sein."),
            ChatMessage(3, Role.USER, "Was ist ein Biwak?"),
            ChatMessage(4, Role.ASSISTANT, "Ein Biwak ist ein Nachtlager im Freien."),
        )
        assertEquals(listOf(3L, 4L), PromptBuilder.cleanHistory(h).map { it.id })
    }
}
