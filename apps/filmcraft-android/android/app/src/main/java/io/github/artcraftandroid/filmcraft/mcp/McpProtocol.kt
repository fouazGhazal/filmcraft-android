package io.github.artcraftandroid.filmcraft.mcp

import org.json.JSONArray
import org.json.JSONObject

/** The MCP messages FilmCraft answers. [execute] runs an engine command and returns its JSON. */
class McpProtocol(
    private val frame: ((seconds: Double) -> String)? = null,
    private val execute: (id: String, params: String) -> String,
) {
    /** The reply to one JSON-RPC message, or null when it needs none (a notification). */
    fun handle(body: String): String? {
        val request = try { JSONObject(body) } catch (e: Exception) { return error(JSONObject.NULL, -32700, "Parse error") }
        val id = request.opt("id") ?: return null
        val params = request.optJSONObject("params") ?: JSONObject()
        val result = when (request.optString("method")) {
            "initialize" -> JSONObject()
                .put("protocolVersion", params.optString("protocolVersion", "2025-06-18"))
                .put("capabilities", JSONObject().put("tools", JSONObject()))
                .put("serverInfo", JSONObject().put("name", "filmcraft").put("version", "1"))
            "ping" -> JSONObject()
            "tools/list" -> JSONObject().put("tools", JSONArray()
                .put(tool("list_commands", "List every FilmCraft editing command and its parameters.", JSONObject()))
                .put(tool("execute", "Run one FilmCraft editing command.", JSONObject()
                    .put("id", JSONObject().put("type", "string"))
                    .put("params", JSONObject().put("type", "object")), "id"))
                .apply { if (frame != null) put(tool("see_frame", "See the edited video at a time in seconds, as a picture.", JSONObject().put("seconds", JSONObject().put("type", "number")), "seconds")) })
            "tools/call" -> call(params) ?: return error(id, -32602, "Unknown tool or missing command id")
            else -> return error(id, -32601, "Method not found")
        }
        return JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result).toString()
    }

    private fun call(params: JSONObject): JSONObject? {
        val args = params.optJSONObject("arguments") ?: JSONObject()
        if (params.optString("name") == "see_frame") return picture(args.optDouble("seconds", 0.0))
        val (command, input) = when (params.optString("name")) {
            "list_commands" -> "command.list" to "{}"
            "execute" -> args.optString("id").ifBlank { return null } to (args.optJSONObject("params") ?: JSONObject()).toString()
            else -> return null
        }
        var failed = false
        val text = try { execute(command, input) } catch (e: Exception) { failed = true; e.message ?: "Command failed" }
        return JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))).put("isError", failed)
    }

    private fun picture(seconds: Double): JSONObject? {
        val render = frame ?: return null
        var failed = false
        val content = try {
            JSONObject().put("type", "image").put("mimeType", "image/jpeg").put("data", render(seconds.coerceAtLeast(0.0)))
        } catch (e: Exception) {
            failed = true
            JSONObject().put("type", "text").put("text", e.message ?: "No picture")
        }
        return JSONObject().put("content", JSONArray().put(content)).put("isError", failed)
    }

    private fun tool(name: String, description: String, properties: JSONObject, vararg required: String) = JSONObject()
        .put("name", name)
        .put("description", description)
        .put("inputSchema", JSONObject().put("type", "object").put("properties", properties).put("required", JSONArray(required.toList())))

    private fun error(id: Any, code: Int, message: String) = JSONObject().put("jsonrpc", "2.0").put("id", id)
        .put("error", JSONObject().put("code", code).put("message", message)).toString()
}
