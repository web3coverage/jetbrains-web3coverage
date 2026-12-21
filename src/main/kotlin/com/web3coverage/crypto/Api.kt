package com.web3coverage.crypto

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.util.io.HttpRequests
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Read-only client for the public web3coverage endpoint. No API key, no account. */
object Api {
    const val ENDPOINT = "https://web3coverage.com/mcp"
    const val SOURCE = "jetbrains"
    private const val CACHE_MS = 2 * 60 * 1000L

    private class Hit(val at: Long, val data: JsonObject)

    private val cache = ConcurrentHashMap<String, Hit>()

    class ApiException(message: String) : Exception(message)

    fun callTool(name: String, args: JsonObject = JsonObject(), force: Boolean = false): JsonObject {
        val key = name + args.toString()
        val hit = cache[key]
        if (!force && hit != null && System.currentTimeMillis() - hit.at < CACHE_MS) return hit.data
        val data = extract(post(requestBody(name, args)))
        cache[key] = Hit(System.currentTimeMillis(), data)
        return data
    }

    fun requestBody(name: String, args: JsonObject): String {
        val params = JsonObject()
        params.addProperty("name", name)
        params.add("arguments", args)
        val body = JsonObject()
        body.addProperty("jsonrpc", "2.0")
        body.addProperty("id", 1)
        body.addProperty("method", "tools/call")
        body.add("params", params)
        return body.toString()
    }

    private fun post(body: String): String {
        try {
            return HttpRequests.post(ENDPOINT, "application/json")
                .accept("application/json, text/event-stream")
                .userAgent("web3coverage-$SOURCE/1.0")
                .connectTimeout(15000)
                .readTimeout(15000)
                .throwStatusCodeException(false)
                .connect { request ->
                    request.write(body)
                    val code = (request.connection as? HttpURLConnection)?.responseCode ?: 200
                    if (code == 429) throw ApiException("Too many requests, try again in a few minutes.")
                    if (code < 200 || code >= 300) throw ApiException("web3coverage is unavailable ($code).")
                    request.readString()
                }
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("No connection to web3coverage.")
        }
    }

    /** The endpoint answers with JSON, but an SSE frame is accepted too. */
    fun extract(text: String): JsonObject {
        val t = text.trim()
        val json = if (t.startsWith("{")) t else {
            val line = t.lineSequence().firstOrNull { it.startsWith("data:") }
                ?: throw ApiException("Unexpected response.")
            line.substring(5)
        }
        val root = try {
            JsonParser.parseString(json).asJsonObject
        } catch (e: Exception) {
            throw ApiException("Unexpected response.")
        }
        val error = root.obj("error")
        if (error != null) throw ApiException(error.str("message").ifEmpty { "No data." })
        return root.obj("result")?.obj("structuredContent") ?: throw ApiException("No data.")
    }

    /** Replaces the tracking tags of a web3coverage link with this add-on's tags. */
    fun tag(url: String, campaign: String): String {
        if (url.isBlank()) return url
        return try {
            val uri = URI(url)
            val host = uri.host ?: return url
            if (host != "web3coverage.com" && !host.endsWith(".web3coverage.com")) return url
            val kept = (uri.rawQuery ?: "").split("&").filter { it.isNotEmpty() && !it.startsWith("utm_") }
            val query = (kept + listOf("utm_source=$SOURCE", "utm_medium=addon", "utm_campaign=$campaign")).joinToString("&")
            val fragment = uri.rawFragment?.let { "#$it" } ?: ""
            "${uri.scheme}://${uri.rawAuthority}${uri.rawPath.orEmpty()}?$query$fragment"
        } catch (e: Exception) {
            url
        }
    }

    fun usd(n: Double?): String {
        if (n == null || n.isNaN()) return ""
        return when {
            n >= 1e12 -> String.format(Locale.US, "$%.2fT", n / 1e12)
            n >= 1e9 -> String.format(Locale.US, "$%.2fB", n / 1e9)
            n >= 1e6 -> String.format(Locale.US, "$%.2fM", n / 1e6)
            n >= 1 -> String.format(Locale.US, "$%,.2f", n)
            n > 0 -> String.format(Locale.US, "$%.4g", n)
            else -> "$0"
        }
    }

    fun pct(n: Double?): String {
        if (n == null || n.isNaN()) return ""
        return String.format(Locale.US, "%s%.2f%%", if (n > 0) "+" else "", n)
    }

    fun fearGreedZone(v: Int): String = when {
        v <= 25 -> "Extreme fear"
        v <= 46 -> "Fear"
        v <= 54 -> "Neutral"
        v <= 75 -> "Greed"
        else -> "Extreme greed"
    }
}

private fun JsonElement?.present(): JsonElement? = if (this == null || this.isJsonNull) null else this

fun JsonObject.obj(key: String): JsonObject? = get(key).present()?.takeIf { it.isJsonObject }?.asJsonObject

fun JsonObject.list(key: String): List<JsonObject> =
    get(key).present()?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonObject }?.map { it.asJsonObject } ?: emptyList()

fun JsonObject.str(key: String): String =
    get(key).present()?.takeIf { it.isJsonPrimitive }?.asString ?: ""

fun JsonObject.num(key: String): Double? =
    get(key).present()?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asDouble }.getOrNull() }
