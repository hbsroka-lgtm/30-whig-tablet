package com.sroka.whigtablet

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class EState(val value: String, val attrs: JSONObject)

/** Talks to Home Assistant's REST API with a long-lived access token. */
class Ha(private val prefs: SharedPreferences) {
    var baseUrl by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    private var token = prefs.getString("token", "") ?: ""
    var signedIn by mutableStateOf(baseUrl.isNotBlank() && token.isNotBlank())
        private set
    var message by mutableStateOf<String?>(null)

    /** False while Home Assistant can't be reached (the tablet's Wi-Fi may have dozed). */
    var online by mutableStateOf(true)
        private set

    suspend fun signIn(url: String, newToken: String): String? {
        val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
        val saved = baseUrl to token
        baseUrl = clean
        token = newToken.trim()
        return try {
            request("api/")
            prefs.edit().putString("url", baseUrl).putString("token", token).apply()
            signedIn = true
            message = null
            null
        } catch (e: Exception) {
            baseUrl = saved.first
            token = saved.second
            e.message ?: "Couldn't connect."
        }
    }

    fun signOut() {
        prefs.edit().remove("token").apply()
        token = ""
        signedIn = false
    }

    private suspend fun request(path: String, body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            val conn = URL("$baseUrl/$path").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 8000
                conn.readTimeout = 10000
                conn.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = conn.responseCode
                if (code == 401) throw IOException("Sign in again: the token was rejected.")
                if (code !in 200..299) throw IOException("Home Assistant returned error $code.")
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }

    /** Retries once after a short pause, since a sleepy tablet's first request often fails. */
    private suspend fun requestWithRetry(path: String, body: JSONObject? = null): String {
        try {
            return request(path, body).also { online = true }
        } catch (e: Exception) {
            if (e.message?.startsWith("Sign in again") == true) throw e
            kotlinx.coroutines.delay(700)
            return try {
                request(path, body).also { online = true }
            } catch (e2: Exception) {
                if (e2 is IOException && e2.message?.startsWith("Home Assistant returned") == true) {
                    online = true   // reachable, the server just refused
                } else {
                    online = false
                }
                throw e2
            }
        }
    }

    suspend fun call(domain: String, service: String, data: Map<String, Any?>) {
        try {
            requestWithRetry("api/services/$domain/$service", JSONObject(data))
            message = null
        } catch (e: Exception) {
            message = if (!online) "Can't reach Home Assistant. Retrying…" else e.message
        }
    }

    suspend fun state(entity: String): EState? = try {
        val json = JSONObject(requestWithRetry("api/states/$entity"))
        EState(json.getString("state"), json.optJSONObject("attributes") ?: JSONObject())
    } catch (e: Exception) {
        null
    }

    // MARK: Remote actions

    suspend fun press(key: Key, tv: TVDevice, room: Room) {
        room.speaker?.let { speaker ->
            when (key) {
                Key.VOLUME_UP -> return call("media_player", "volume_up", mapOf("entity_id" to speaker))
                Key.VOLUME_DOWN -> return call("media_player", "volume_down", mapOf("entity_id" to speaker))
                Key.MUTE -> {
                    val current = state(speaker) ?: return
                    val muted = current.attrs.optBoolean("is_volume_muted", false)
                    return call(
                        "media_player", "volume_mute",
                        mapOf("entity_id" to speaker, "is_volume_muted" to !muted),
                    )
                }
                else -> {}
            }
        }
        when (tv.kind) {
            TVKind.SAMSUNG -> send(tv.remote, mapOf(
                Key.UP to "KEY_UP", Key.DOWN to "KEY_DOWN", Key.LEFT to "KEY_LEFT", Key.RIGHT to "KEY_RIGHT",
                Key.OK to "KEY_ENTER", Key.BACK to "KEY_RETURN", Key.HOME to "KEY_HOME", Key.MENU to "KEY_MENU",
                Key.VOLUME_UP to "KEY_VOLUP", Key.VOLUME_DOWN to "KEY_VOLDOWN", Key.MUTE to "KEY_MUTE",
                Key.PLAY_PAUSE to "KEY_PLAY_BACK", Key.REWIND to "KEY_REWIND", Key.FORWARD to "KEY_FF",
            )[key])
            TVKind.APPLE_TV -> send(tv.remote, mapOf(
                Key.UP to "up", Key.DOWN to "down", Key.LEFT to "left", Key.RIGHT to "right",
                Key.OK to "select", Key.BACK to "menu", Key.HOME to "home", Key.MENU to "top_menu",
                Key.VOLUME_UP to "volume_up", Key.VOLUME_DOWN to "volume_down",
                Key.PLAY_PAUSE to "play_pause", Key.REWIND to "skip_backward", Key.FORWARD to "skip_forward",
            )[key])
            TVKind.LG -> {
                if (key == Key.PLAY_PAUSE) {
                    call("media_player", "media_play_pause", mapOf("entity_id" to tv.player))
                } else {
                    val code = mapOf(
                        Key.UP to "UP", Key.DOWN to "DOWN", Key.LEFT to "LEFT", Key.RIGHT to "RIGHT",
                        Key.OK to "ENTER", Key.BACK to "BACK", Key.HOME to "HOME", Key.MENU to "MENU",
                        Key.VOLUME_UP to "VOLUMEUP", Key.VOLUME_DOWN to "VOLUMEDOWN", Key.MUTE to "MUTE",
                        Key.REWIND to "REWIND", Key.FORWARD to "FASTFORWARD",
                    )[key] ?: return
                    call("webostv", "button", mapOf("entity_id" to tv.player, "button" to code))
                }
            }
            TVKind.ANDROID_TV -> {
                val code = mapOf(
                    Key.UP to "UP", Key.DOWN to "DOWN", Key.LEFT to "LEFT", Key.RIGHT to "RIGHT",
                    Key.OK to "CENTER", Key.BACK to "BACK", Key.HOME to "HOME", Key.MENU to "MENU",
                    Key.VOLUME_UP to "VOLUME_UP", Key.VOLUME_DOWN to "VOLUME_DOWN", Key.MUTE to "MUTE",
                    Key.PLAY_PAUSE to "PLAY_PAUSE", Key.REWIND to "REWIND", Key.FORWARD to "FAST_FORWARD",
                )[key] ?: return
                call("androidtv", "adb_command", mapOf("entity_id" to tv.player, "command" to code))
            }
        }
    }

    private suspend fun send(remote: String?, command: String?) {
        if (remote == null || command == null) return
        call("remote", "send_command", mapOf("entity_id" to remote, "command" to command))
    }

    suspend fun power(tv: TVDevice) {
        val current = state(tv.player) ?: return
        val off = current.value in listOf("off", "standby", "unavailable")
        if (!off) return call("media_player", "turn_off", mapOf("entity_id" to tv.player))
        wake(tv, current)
    }

    /** Turns a device on: Home Assistant's own turn_on when it exists, otherwise Wake-on-LAN. */
    private suspend fun wake(tv: TVDevice, current: EState?) {
        // Bit 128 means Home Assistant knows how to turn this player on.
        val features = current?.attrs?.optInt("supported_features", 0) ?: 0
        when {
            current != null && current.value != "unavailable" && features and 128 != 0 ->
                call("media_player", "turn_on", mapOf("entity_id" to tv.player))
            tv.macs.isNotEmpty() -> {
                tv.macs.forEach { call("wake_on_lan", "send_magic_packet", mapOf("mac" to it)) }
            }
            else -> message = "Power on isn't set up in Home Assistant for ${tv.label} yet."
        }
    }

    suspend fun launch(app: StreamingApp, tv: TVDevice) {
        when (tv.kind) {
            TVKind.APPLE_TV -> openApp(app.appleSource, null)
            TVKind.SAMSUNG -> app.samsungId?.let {
                call("media_player", "play_media", mapOf(
                    "entity_id" to tv.player, "media_content_type" to "app", "media_content_id" to it))
            }
            else -> {}
        }
    }

    /** One tap: wake the TV and Apple TV, then point the TV at HDMI and the soundbar at TV audio. */
    suspend fun watchTv() {
        val devices = rooms[0].devices
        val apple = devices.first { it.kind == TVKind.APPLE_TV }
        val frame = devices.first { it.kind == TVKind.SAMSUNG }
        var frameWasOff = false
        for (d in listOf(apple, frame)) {
            val s = state(d.player)
            if (s == null || s.value in setOf("off", "standby", "unavailable", "unknown")) {
                if (d === frame) frameWasOff = true
                wake(d, s)
            }
        }
        if (frameWasOff) kotlinx.coroutines.delay(9000)
        repeat(2) {
            call("media_player", "select_source", mapOf("entity_id" to frame.player, "source" to "HDMI"))
            kotlinx.coroutines.delay(3000)
        }
        call("media_player", "select_source", mapOf("entity_id" to "media_player.living_room", "source" to "TV"))
    }

    /** Opens YouTube TV, tuned to RedZone when a channel link has been saved. */
    suspend fun watchRedZone(channelId: String?) {
        openApp("YouTube TV", channelId?.let { "youtubetv://watch/$it" })
    }

    private val appleTv = "media_player.living_room_2_living_room_2"

    suspend fun installedApps(): List<String> =
        state(appleTv)?.attrs?.optJSONArray("source_list")?.strings() ?: emptyList()

    /** Opens an app on the Apple TV, waking everything first if it is off. */
    suspend fun openApp(name: String, url: String?) {
        val st = state(appleTv)
        val wasOff = st == null || st.value in setOf("off", "standby", "unavailable", "unknown")
        if (wasOff) watchTv()
        call("media_player", "select_source", mapOf("entity_id" to appleTv, "source" to name))
        if (url != null) {
            // YouTube TV needs a moment to be ready for a channel deep link,
            // longer on a cold start. Send it, then send it once more in case
            // the first one landed before the app was listening.
            kotlinx.coroutines.delay(if (wasOff) 8000 else 4500)
            call("media_player", "play_media", mapOf("entity_id" to appleTv, "media_content_type" to "url", "media_content_id" to url))
            if (url.startsWith("youtubetv://")) {
                kotlinx.coroutines.delay(3500)
                call("media_player", "play_media", mapOf("entity_id" to appleTv, "media_content_type" to "url", "media_content_id" to url))
            }
        }
    }

    /**
     * Tunes YouTube TV straight to a channel. Returns true when a deep link
     * was sent, false when the channel has no known id yet (local and
     * regional channels need a link pasted once) and YouTube TV was simply
     * opened for a manual pick in the guide.
     */
    suspend fun tuneChannel(channel: String?, overrides: Map<String, String>): Boolean {
        val link = Channels.deepLink(channel, overrides)
        openApp("YouTube TV", link)
        return link != null
    }

    /** Outdoor weather from Home Assistant, when a weather entity exists. */
    suspend fun weather(): Pair<String, Int?>? {
        for (entity in listOf("weather.home", "weather.forecast_home", "weather.home_assistant")) {
            val s = state(entity) ?: continue
            if (s.value in setOf("unavailable", "unknown")) continue
            val temp = if (s.attrs.isNull("temperature")) null
            else s.attrs.optDouble("temperature").toInt()
            return s.value.replace('-', ' ') to temp
        }
        return null
    }

    suspend fun selectSource(entity: String, source: String) =
        call("media_player", "select_source", mapOf("entity_id" to entity, "source" to source))

    suspend fun setVolume(level: Double, entity: String) =
        call("media_player", "volume_set", mapOf("entity_id" to entity, "volume_level" to level))

    /** Turns off every TV that is on. */
    suspend fun allOff() {
        var count = 0
        for (room in rooms) for (tv in room.devices) {
            val s = state(tv.player) ?: continue
            if (s.value in listOf("off", "standby", "unavailable", "unknown")) continue
            call("media_player", "turn_off", mapOf("entity_id" to tv.player))
            count++
        }
        message = if (count == 0) "No TVs were on." else "Turned off $count TV${if (count == 1) "" else "s"}."
    }
}

@Suppress("unused")
private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
