package app.rucksage.ai

import app.rucksage.core.NetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineAiTest {
    @Test
    fun requestUsesGeminiRolesAndAttachesPhotoToTheLastQuestion() {
        val r = OnlineAi.request(listOf("system" to "rules", "user" to "a", "assistant" to "b", "user" to "c"), byteArrayOf(1, 2, 3))
        assertEquals("rules", r.getJSONObject("system_instruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val c = r.getJSONArray("contents")
        assertEquals(listOf("user", "model", "user"), (0 until c.length()).map { c.getJSONObject(it).getString("role") })
        assertEquals(1, c.getJSONObject(0).getJSONArray("parts").length())
        assertEquals("AQID", c.getJSONObject(2).getJSONArray("parts").getJSONObject(1).getJSONObject("inline_data").getString("data"))
    }

    @Test
    fun readsStreamedTextAndSkipsThoughts() {
        assertEquals("Hi", OnlineAi.textOf("""{"candidates":[{"content":{"parts":[{"text":"hm","thought":true},{"text":"Hi"}]}}]}"""))
        assertEquals(null, OnlineAi.textOf("""{"usageMetadata":{}}"""))
        assertEquals(null, OnlineAi.textOf("{broken"))
    }

    @Test
    fun meteredConnectionNeedsPermission() {
        assertFalse(NetState(online = true, metered = true).allows(false))
        assertTrue(NetState(online = true, metered = true).allows(true))
        assertTrue(NetState(online = true, metered = false).allows(false))
    }
}
