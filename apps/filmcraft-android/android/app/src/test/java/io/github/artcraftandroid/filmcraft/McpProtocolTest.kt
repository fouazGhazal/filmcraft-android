package io.github.artcraftandroid.filmcraft

import io.github.artcraftandroid.filmcraft.mcp.McpProtocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class McpProtocolTest {
    private val mcp = McpProtocol { id, params -> "$id $params" }

    private fun ask(body: String) = JSONObject(mcp.handle(body)!!)

    @Test fun listsTwoTools() {
        assertEquals(2, ask("""{"id":1,"method":"tools/list"}""").getJSONObject("result").getJSONArray("tools").length())
    }

    @Test fun runsACommand() {
        val r = ask("""{"id":2,"method":"tools/call","params":{"name":"execute","arguments":{"id":"command.list"}}}""")
        assertEquals("command.list {}", r.getJSONObject("result").getJSONArray("content").getJSONObject(0).getString("text"))
    }

    @Test fun ignoresNotificationsAndRejectsUnknownMethods() {
        assertNull(mcp.handle("""{"method":"notifications/initialized"}"""))
        assertEquals(-32601, ask("""{"id":3,"method":"nope"}""").getJSONObject("error").getInt("code"))
    }
}
