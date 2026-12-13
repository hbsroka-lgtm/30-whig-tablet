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
import java.util.TimeZone

/** "I want to watch a rom-com" / "the Giants game": Claude picks the app, the Apple TV opens it. */
object Assistant {
    class Decision(
        val app: String?, val url: String?, val say: String, val channel: String? = null,
        val house: String? = null, val houseValue: Double? = null,
    )

    /** One game today, for the sports strip and for the assistant prompt. */
    class Game(
        val league: String,
        val name: String,
        val shortName: String,
        val startUtc: String,
        val status: String,
        val live: Boolean,
        val networks: List<String>,
    ) {
        /** "7:30 PM" in local time, or the live status. */
        fun whenLabel(): String {
            if (live) return status
            return try {
                val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", Locale.US)
                parser.timeZone = TimeZone.getTimeZone("UTC")
                val date = parser.parse(startUtc) ?: return status
                SimpleDateFormat("h:mm a", Locale.US).format(date)
            } catch (_: Exception) {
                status
            }
        }
    }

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
    suspend fun games(): List<Game> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Game>()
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
                    val type = e.getJSONObject("status").getJSONObject("type")
                    out.add(
                        Game(
                            league = league.substringAfter('/'),
                            name = e.getString("name"),
                            shortName = e.optString("shortName", e.getString("name")),
                            startUtc = e.getString("date"),
                            status = type.getString("description"),
                            live = type.optString("state") == "in",
                            networks = nets,
                        ),
                    )
                }
            } catch (_: Exception) {
            }
        }
        // Live games first, then by start time.
        out.sortedWith(compareByDescending<Game> { it.live }.thenBy { it.startUtc })
    }

    /** The games list as text for the assistant prompt. */
    fun gamesText(games: List<Game>): String =
        games.joinToString("\n") { g ->
            "${g.league}: ${g.name} | ${g.startUtc} | ${g.status} | " +
                g.networks.joinToString("/").ifBlank { "unknown network" }
        }.take(7000)

    suspend fun sports(): String = gamesText(games())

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
Reply with ONLY a JSON object: {"app": "<exact name from the installed apps list>", "url": "<optional>", "channel": "<optional>", "house": "<optional>", "house_value": <optional number>, "say": "<one short friendly sentence>"}.
House commands: if the request is about the room rather than the TV, set "app" to null and set "house" to one of "lights_on", "lights_off", "lights_dim" (with "house_value" as brightness percent 1 to 100 when a level is given), or "thermostat" (with "house_value" as the target temperature in Fahrenheit). Examples: "turn the lights off", "dim the lights to 30 percent", "set the thermostat to 70", "make it warmer" (thermostat, house_value 72). Confirm in "say", for example: "Lights dimmed." or "Thermostat set to 70."
Installed apps (the person subscribes to all of them): ${apps.joinToString(", ")}
Current time: $now
Games today (league: matchup | start time UTC | status | network):
$games
YouTube TV channels that can be tuned directly, by exact name: ${if (channels.isEmpty()) "none" else channels.joinToString(", ")}
Rules:
- Anything on live TV (games, news, channels, live events): open "YouTube TV" if it is installed, instead of the individual network apps. Always set "channel" to the network carrying it, using the exact name from the channel list when it is there (for example "FOX", "ESPN", "NFL NETWORK", "YES NETWORK"). The tablet tunes straight to that channel, so in "say" just confirm, for example: "Tuning to FOX for the Giants game." Never tell the person to find anything in a guide.
- If the network is not in the channel list, still set "channel" to the network name. The tablet opens YouTube TV and the person may need one tap in the guide, so say that plainly.
- Only if YouTube TV is not installed, use the network's own app (CBS -> Paramount+, NBC -> Peacock or NBC, FOX -> FOX NOW, ESPN/ESPN2/ABC -> ESPN, Prime Video -> Prime Video).
- "RedZone" means NFL RedZone, a live channel: open YouTube TV and set "channel" to "NFL REDZONE". For "the Giants game" use the New York Giants game from today's list; if none today, say so. Same for the Jets, Yankees, Mets, Knicks, Nets, Rangers and Islanders: find their game today and tune to its network.
- Games that are only on a streamer (Prime Video, Netflix, Peacock exclusive, Apple TV) go to that app.
- For movies or shows, pick the app most likely to have it, preferring Netflix, Max/HBO Max, Hulu, Disney+, Prime Video, Paramount+, Peacock, Apple TV.
- "url" is optional and only allowed in these forms, with the search term URL-encoded: https://www.netflix.com/search?q=TERM, https://www.youtube.com/results?search_query=TERM, https://www.disneyplus.com/search?q=TERM, https://www.hulu.com/search?q=TERM. Otherwise leave it out.
- If nothing fits, set "app" to null and explain in "say"."""
            val body = JSONObject()
                .put("model", "claude-haiku-5-5")
                .put("max_tokens", 1024)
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
                val raw = c.inputStream.use { String(it.readBytes()) }
                val reply = JSONObject(raw)
                // Content can lead with a non-text block (for example thinking),
                // so gather text from every block that carries it.
                val blocks = reply.optJSONArray("content") ?: JSONArray()
                val text = buildString {
                    for (i in 0 until blocks.length()) {
                        val block = blocks.optJSONObject(i) ?: continue
                        if (block.optString("type") == "text" || block.has("text")) {
                            append(block.optString("text"))
                        }
                    }
                }
                if (text.isBlank()) {
                    val stop = reply.optString("stop_reason", "unknown")
                    return@withContext Decision(
                        null, null,
                        "The assistant sent no answer (stop: $stop). ${raw.take(120)}",
                    )
                }
                val start = text.indexOf('{')
                val end = text.lastIndexOf('}')
                if (start < 0 || end <= start) {
                    return@withContext Decision(null, null, "The assistant answered oddly: ${text.take(120)}")
                }
                val json = JSONObject(text.substring(start, end + 1))
                val app = if (json.isNull("app")) null else json.getString("app")
                val url = if (json.has("url") && !json.isNull("url")) json.getString("url").ifBlank { null } else null
                Decision(
                    app, url, json.optString("say", "On it"),
                    if (json.has("channel") && !json.isNull("channel")) json.getString("channel") else null,
                    if (json.has("house") && !json.isNull("house")) json.getString("house") else null,
                    if (json.has("house_value") && !json.isNull("house_value")) json.getDouble("house_value") else null,
                )
            } catch (e: Exception) {
                Decision(null, null, "Couldn't reach the assistant (${e.javaClass.simpleName}: ${e.message?.take(80)})")
            } finally {
                c.disconnect()
            }
        }
}
