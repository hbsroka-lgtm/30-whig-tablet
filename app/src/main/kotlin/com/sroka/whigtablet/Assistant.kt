package com.sroka.whigtablet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "I want to watch a rom-com" / "the Giants game": Claude picks the app, the Apple TV opens it. */
object Assistant {
    class Decision(val app: String?, val url: String?, val say: String, val channel: String? = null)

    private val leagues = listOf(
        "football/nfl", "basketball/nba", "hockey/nhl", "baseball/mlb",
        "football/college-football", "basketball/mens-college-basketball",
    )

    private fun fetch(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 10000
            return c.inputStream.use { String(it.readBytes()) }
        } finally {
            c.disconnect()
        }
    }

    /** Today's games and the networks showing them, from ESPN's public scoreboard. */
    suspend fun sports(): String = withContext(Dispatchers.IO) {
        val out = StringBuilder()
        for (league in leagues) {
            try {
                val events = JSONObject(fetch("https://site.api.espn.com/apis/site/v2/sports/$league/scoreboard"))
                    .getJSONArray("events")
                for (i in 0 until events.length()) {
                    val e = events.getJSONObject(i)
                    val comp = e.getJSONArray("competitions").getJSONObject(0)
                    val nets = mutableListOf<String>()
                    val broadcasts = comp.optJSONArray("broadcasts") ?: JSONArray()
                    for (b in 0 until broadcasts.length()) {
                        val names = broadcasts.getJSONObject(b).optJSONArray("names") ?: continue
                        for (n in 0 until names.length()) nets.add(names.getString(n))
                    }
                    val status = e.getJSONObject("status").getJSONObject("type").getString("description")
                    out.append("${league.substringAfter('/')}: ${e.getString("name")} | ${e.getString("date")} | $status | ${nets.joinToString("/").ifBlank { "unknown network" }}\n")
                }
            } catch (_: Exception) {
            }
        }
        out.toString().take(7000)
    }

    /** Parses lines like "FOX = https://tv.youtube.com/watch/AbC123" into name -> id. */
    fun parseChannels(raw: String): Map<String, String> =
        raw.lines().mapNotNull { line ->
            val name = line.substringBefore('=').trim()
            val id = line.substringAfter('=', "").trim().substringBefore('?').trimEnd('/').substringAfterLast('/')
            if (name.isNotEmpty() && id.isNotEmpty()) name.uppercase() to id else null
        }.toMap()

    suspend fun decide(apiKey: String, request: String, apps: List<String>, games: String, channels: List<String>): Decision =
        withContext(Dispatchers.IO) {
            val now = SimpleDateFormat("EEEE h:mm a z", Locale.US).format(Date())
            val system = """You control an Apple TV in a living room. Choose the best app for the request.
Reply with ONLY a JSON object: {"app": "<exact name from the installed apps list>", "url": "<optional>", "say": "<one short friendly sentence>"}.
Installed apps (the person subscribes to all of them): ${apps.joinToString(", ")}
Current time: $now
Games today (league: matchup | start time UTC | status | network): 
$games
Known YouTube TV channels that can be opened directly: ${if (channels.isEmpty()) "none" else channels.joinToString(", ")}
Rules:
- If you choose "YouTube TV" and the channel is in the known channels list, also set "channel" to that exact name.
- Anything on live TV (games, news, channels, live events): open "YouTube TV" if it is installed, instead of the individual network apps. In "say", name the channel to tap in the guide (for example: "Opening YouTube TV. The Giants game is on FOX, find FOX in the guide"). Only if YouTube TV is not installed, use the network's own app (CBS -> Paramount+, NBC -> Peacock or NBC, FOX -> FOX NOW, ESPN/ESPN2/ABC -> ESPN, Prime Video -> Prime Video).
- "RedZone" means NFL RedZone, a live channel: open YouTube TV and set "channel" to "NFL RedZone" if known. For "the Giants game" use the New York Giants game from today's list; if none today, say so.
- Games that are only on a streamer (Prime Video, Netflix, Peacock exclusive, Apple TV) go to that app.
- For movies or shows, pick the app most likely to have it, preferring Netflix, Max/HBO Max, Hulu, Disney+, Prime Video, Paramount+, Peacock, Apple TV.
- "url" is optional and only allowed in these forms, with the search term URL-encoded: https://www.netflix.com/search?q=TERM, https://www.youtube.com/results?search_query=TERM, https://www.disneyplus.com/search?q=TERM, https://www.hulu.com/search?q=TERM. Otherwise leave it out.
- If nothing fits, set "app" to null and explain in "say"."""
            val body = JSONObject()
                .put("model", "claude-haiku-5-5")
                .put("max_tokens", 400)
                .put("system", system)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", request)))
            val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 10000
                c.readTimeout = 30000
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.setRequestProperty("x-api-key", apiKey)
                c.setRequestProperty("anthropic-version", "2023-06-01")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                if (c.responseCode !in 200..299) {
                    val err = (c.errorStream ?: c.inputStream).use { String(it.readBytes()) }
                    val msg = try { JSONObject(err).getJSONObject("error").getString("message") } catch (_: Exception) { "HTTP ${c.responseCode}" }
                    return@withContext Decision(null, null, "Claude said: $msg")
                }
                val text = JSONObject(c.inputStream.use { String(it.readBytes()) })
                    .getJSONArray("content").getJSONObject(0).getString("text")
                val json = JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
                val app = if (json.isNull("app")) null else json.getString("app")
                val url = if (json.has("url") && !json.isNull("url")) json.getString("url").ifBlank { null } else null
                Decision(app, url, json.optString("say", "On it"), if (json.has("channel") && !json.isNull("channel")) json.getString("channel") else null)
            } catch (e: Exception) {
                Decision(null, null, "Couldn't reach the assistant (${e.javaClass.simpleName}: ${e.message?.take(80)})")
            } finally {
                c.disconnect()
            }
        }
}
