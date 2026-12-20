package com.sroka.whigtablet

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

class EState(val value: String, val attrs: JSONObject)

/** Talks to Home Assistant's REST API with a long-lived access token. */
class Ha(private val prefs: SharedPreferences, private val context: Context? = null) {
    var baseUrl by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    private var token = loadToken()

    /** The token is kept encrypted with a key that never leaves this tablet. */
    private fun loadToken(): String {
        prefs.getString("token_enc", null)?.let { Vault.open(it) }?.let { return it }
        val plain = prefs.getString("token", "") ?: ""
        if (plain.isNotBlank()) saveToken(plain)     // move an older plain copy into the vault
        return plain
    }

    private fun saveToken(value: String) {
        val sealed = Vault.seal(value)
        // Only drop the plain copy once the encrypted one is proven readable.
        if (sealed != null && Vault.open(sealed) == value) {
            prefs.edit().putString("token_enc", sealed).remove("token").apply()
        } else {
            prefs.edit().putString("token", value).apply()
        }
    }
    var signedIn by mutableStateOf(baseUrl.isNotBlank() && token.isNotBlank())
        private set
    var message by mutableStateOf<String?>(null)

    /** While tuning, service calls must not erase the header status. */
    private var keepMessage = false

    /** False while Home Assistant can't be reached (the tablet's Wi-Fi may have dozed). */
    var online by mutableStateOf(true)
        private set

    /** True when commands are going straight over the home network, not the cloud relay. */
    var local by mutableStateOf(isLocalAddress(baseUrl))
        private set
    val pathLabel: String get() = if (local) "Local" else "Cloud"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder().pingInterval(8, TimeUnit.SECONDS).build()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var wsReady = false
    private val wsGen = AtomicInteger(0)
    private val msgId = AtomicInteger(1)
    @Volatile private var statesId = -1
    private val stateCache = ConcurrentHashMap<String, EState>()
    @Volatile private var started = false
    private var reconnectJob: Job? = null
    private var reconnectDelayMs = 3000L
    private class Queued(val domain: String, val service: String, val data: Map<String, Any?>) {
        val at = System.currentTimeMillis()
    }
    private val offlineQueue = java.util.ArrayDeque<Queued>()
    /** Commands sent over the socket that Home Assistant has not answered yet. */
    private val awaiting = ConcurrentHashMap<Int, String>()

    init {
        start()
        watchNetwork()
    }

    /** Wi-Fi coming back (after a doze or a router restart) reconnects right away. */
    private fun watchNetwork() {
        val ctx = context ?: return
        try {
            val manager = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            var first = true
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (first) { first = false; return }     // reported once at registration
                    if (signedIn && !wsReady) reconnectNow()
                }
            })
        } catch (e: Exception) { /* the timed reconnect still works */ }
    }

    private fun isLocalAddress(url: String): Boolean {
        val host = try { URL(url).host.lowercase() } catch (e: Exception) { return false }
        return host.endsWith(".local") || host == "localhost" ||
            host.startsWith("192.168.") || host.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host)
    }

    /** Finds the fastest path to Home Assistant and keeps it alive. Safe to call again. */
    fun start() {
        if (!signedIn || started) return
        started = true
        scope.launch {
            discoverLocal()
            connectWs()
            // Keep looking for a local path in case the tablet was away from home.
            while (signedIn) {
                delay(5 * 60_000)
                if (!local && discoverLocal()) connectWs()
            }
        }
    }

    private fun restartConnection() {
        started = false
        closeWs()
        stateCache.clear()
        start()
    }

    /**
     * Tries to reach Home Assistant on the home network: the last local
     * address that worked, homeassistant.local, then mDNS discovery.
     * Returns true when the active address changed to a local one.
     */
    private suspend fun discoverLocal(): Boolean {
        if (local) return false
        val candidates = linkedSetOf<String>()
        prefs.getString("local_url", null)?.let { candidates.add(it) }
        candidates.add("http://homeassistant.local:8123")
        mdnsAddress()?.let { candidates.add(it) }
        for (candidate in candidates) {
            if (candidate == baseUrl) continue
            if (probe(candidate)) {
                baseUrl = candidate
                local = true
                online = true
                prefs.edit().putString("local_url", candidate).apply()
                return true
            }
        }
        return false
    }

    /** Quick authenticated ping of one candidate address. */
    private suspend fun probe(candidate: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = URL("$candidate/api/").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 1500
                conn.readTimeout = 2000
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Asks the home network where Home Assistant lives, via mDNS. */
    private suspend fun mdnsAddress(): String? {
        val ctx = context ?: return null
        return withTimeoutOrNull(4000) {
            suspendCancellableCoroutine { cont ->
                var lock: WifiManager.MulticastLock? = null
                try {
                    val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    lock = wifi?.createMulticastLock("whig-mdns")?.apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                } catch (e: Exception) { /* discovery may still work */ }
                val nsd = ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager
                if (nsd == null) {
                    try { lock?.release() } catch (e: Exception) {}
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                var done = false
                var self: NsdManager.DiscoveryListener? = null
                fun finish(value: String?, listener: NsdManager.DiscoveryListener?) {
                    if (done) return
                    done = true
                    try { if (listener != null) nsd.stopServiceDiscovery(listener) } catch (e: Exception) {}
                    try { lock?.release() } catch (e: Exception) {}
                    if (cont.isActive) cont.resume(value)
                }
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        finish(null, self)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = info.host?.hostAddress
                                if (host != null) finish("http://$host:${info.port}", self)
                            }
                        })
                    }
                }
                self = listener
                cont.invokeOnCancellation { finish(null, listener) }
                try {
                    nsd.discoverServices("_home-assistant._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
                } catch (e: Exception) {
                    finish(null, null)
                }
            }
        }
    }

    private fun closeWs() {
        wsGen.incrementAndGet()
        reconnectJob?.cancel()
        wsReady = false
        try { ws?.close(1000, null) } catch (e: Exception) {}
        ws = null
    }

    /** Opens the persistent websocket: instant service calls and live state. */
    private fun connectWs() {
        if (!signedIn) return
        val gen = wsGen.incrementAndGet()
        wsReady = false
        try { ws?.cancel() } catch (e: Exception) {}
        val address = baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
            "/api/websocket"
        val request = Request.Builder().url(address).build()
        ws = http.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != wsGen.get()) return
                try {
                    val json = JSONObject(text)
                    when (json.optString("type")) {
                        "auth_required" -> webSocket.send(
                            JSONObject().put("type", "auth").put("access_token", token).toString()
                        )
                        "auth_ok" -> {
                            wsReady = true
                            online = true
                            reconnectDelayMs = 3000L
                            flushOfflineQueue()
                            statesId = msgId.getAndIncrement()
                            webSocket.send(
                                JSONObject().put("id", statesId).put("type", "get_states").toString()
                            )
                            webSocket.send(
                                JSONObject().put("id", msgId.getAndIncrement())
                                    .put("type", "subscribe_events")
                                    .put("event_type", "state_changed").toString()
                            )
                        }
                        "auth_invalid" -> {
                            wsReady = false
                            message = "Sign in again: the token was rejected."
                        }
                        "event" -> {
                            val data = json.optJSONObject("event")?.optJSONObject("data")
                            val newState = data?.optJSONObject("new_state")
                            val entity = data?.optString("entity_id")
                            if (newState != null && !entity.isNullOrBlank()) {
                                stateCache[entity] = EState(
                                    newState.optString("state"),
                                    newState.optJSONObject("attributes") ?: JSONObject(),
                                )
                            }
                        }
                        "result" -> {
                            // Home Assistant refused a command: say so instead of failing silently.
                            val what = awaiting.remove(json.optInt("id"))
                            if (what != null && !json.optBoolean("success", true)) {
                                val reason = json.optJSONObject("error")?.optString("message").orEmpty()
                                message = if (reason.isBlank()) "Home Assistant refused $what."
                                          else "$what: $reason"
                            }
                            if (json.optInt("id") == statesId) {
                                val states = json.optJSONArray("result")
                                if (states != null) {
                                    for (i in 0 until states.length()) {
                                        val s = states.optJSONObject(i) ?: continue
                                        stateCache[s.optString("entity_id")] = EState(
                                            s.optString("state"),
                                            s.optJSONObject("attributes") ?: JSONObject(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) { /* one bad frame should not kill the socket */ }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen != wsGen.get()) return
                wsReady = false
                scheduleReconnect(gen)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (gen != wsGen.get()) return
                wsReady = false
                scheduleReconnect(gen)
            }
        })
    }

    private fun scheduleReconnect(gen: Int) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(reconnectDelayMs)
            reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(30_000L)
            if (!signedIn || gen != wsGen.get()) return@launch
            // The local address may have moved; check before reconnecting.
            if (local && !probe(baseUrl)) {
                local = false
                baseUrl = prefs.getString("url", baseUrl) ?: baseUrl
                discoverLocal()
            }
            connectWs()
        }
    }

    private fun jsonOf(data: Map<String, Any?>): JSONObject =
        JSONObject().apply { for ((k, v) in data) put(k, v ?: JSONObject.NULL) }

    /** Sends one service call over the websocket. False when it is not up. */
    private fun wsCall(domain: String, service: String, data: Map<String, Any?>): Boolean {
        val socket = ws
        if (!wsReady || socket == null) return false
        val id = msgId.getAndIncrement()
        if (awaiting.size > 200) awaiting.clear()
        awaiting[id] = "$domain.$service"
        val payload = JSONObject()
            .put("id", id)
            .put("type", "call_service")
            .put("domain", domain)
            .put("service", service)
            .put("service_data", jsonOf(data))
        return try {
            socket.send(payload.toString()).also { sent -> if (!sent) awaiting.remove(id) }
        } catch (e: Exception) {
            awaiting.remove(id)
            false
        }
    }

    // Rapid volume taps are gathered into one level change, sent once.
    private var pendingVolumeSteps = 0
    private var volumeJob: Job? = null

    private fun nudgeVolume(speaker: String, steps: Int) {
        pendingVolumeSteps += steps
        if (volumeJob?.isActive == true) return
        volumeJob = scope.launch {
            delay(150)
            val total = pendingVolumeSteps
            pendingVolumeSteps = 0
            if (total == 0) return@launch
            val attrs = stateCache[speaker]?.attrs
            val level = if (attrs != null && attrs.has("volume_level") && !attrs.isNull("volume_level")) {
                attrs.getDouble("volume_level")
            } else null
            if (level != null) {
                val target = (level + total * 0.02).coerceIn(0.0, 1.0)
                call("media_player", "volume_set",
                    mapOf("entity_id" to speaker, "volume_level" to target), fast = true)
            } else {
                repeat(kotlin.math.abs(total)) {
                    call("media_player", if (total > 0) "volume_up" else "volume_down",
                        mapOf("entity_id" to speaker), fast = true)
                }
            }
        }
    }

    suspend fun signIn(url: String, newToken: String): String? {
        val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
        val saved = baseUrl to token
        baseUrl = clean
        token = newToken.trim()
        return try {
            request("api/")
            prefs.edit().putString("url", baseUrl).apply()
            saveToken(token)
            signedIn = true
            message = null
            local = isLocalAddress(baseUrl)
            restartConnection()
            null
        } catch (e: Exception) {
            baseUrl = saved.first
            token = saved.second
            e.message ?: "Couldn't connect."
        }
    }

    fun signOut() {
        closeWs()
        started = false
        stateCache.clear()
        prefs.edit().remove("token").remove("token_enc").apply()
        token = ""
        signedIn = false
    }

    private suspend fun request(path: String, body: JSONObject? = null, fast: Boolean = false): String =
        withContext(Dispatchers.IO) {
            val conn = URL("$baseUrl/$path").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = if (fast) 2000 else 8000
                conn.readTimeout = if (fast) 3000 else 10000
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

    /**
     * One service call. Over the websocket it is sent and forgotten, so the
     * remote never waits on a round trip. REST is the fallback; key presses
     * (fast) skip the retry so a dead connection cannot stack up lag.
     */
    suspend fun call(domain: String, service: String, data: Map<String, Any?>, fast: Boolean = false) {
        if (wsCall(domain, service, data)) {
            online = true
            if (!keepMessage) message = null
            return
        }
        try {
            if (fast) {
                request("api/services/$domain/$service", jsonOf(data), fast = true)
                online = true
            } else {
                requestWithRetry("api/services/$domain/$service", jsonOf(data))
            }
            if (!keepMessage) message = null
        } catch (e: Exception) {
            if (fast) {
                online = false
            } else {
                synchronized(offlineQueue) {
                    if (offlineQueue.size < 50) offlineQueue.addLast(Queued(domain, service, data))
                }
            }
            message = if (!online) "Can't reach Home Assistant. Retrying…" else e.message
        }
    }

    suspend fun state(entity: String): EState? {
        if (wsReady) stateCache[entity]?.let { return it }
        return try {
            val json = JSONObject(requestWithRetry("api/states/$entity"))
            EState(json.getString("state"), json.optJSONObject("attributes") ?: JSONObject())
                .also { stateCache[entity] = it }
        } catch (e: Exception) {
            stateCache[entity]
        }
    }

    // MARK: Remote actions

    suspend fun press(key: Key, tv: TVDevice, room: Room) {
        room.speaker?.let { speaker ->
            when (key) {
                Key.VOLUME_UP -> return nudgeVolume(speaker, 1)
                Key.VOLUME_DOWN -> return nudgeVolume(speaker, -1)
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
        call("remote", "send_command", mapOf("entity_id" to remote, "command" to command), fast = true)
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
            current != null && current.value != "unavailable" && features and 128 != 0 -> {
                call("media_player", "turn_on", mapOf("entity_id" to tv.player))
                // An Apple TV that is asleep sometimes ignores turn_on; its remote's wake-up is a second nudge.
                if (tv.kind == TVKind.APPLE_TV && tv.remote != null) {
                    call("remote", "send_command", mapOf("entity_id" to tv.remote, "command" to "wakeup"))
                }
            }
            tv.macs.isNotEmpty() -> {
                // One wake packet is easy to miss, mostly on Wi-Fi. Send up to four rounds,
                // stopping as soon as the TV reports that it is on.
                for (round in 0 until 4) {
                    tv.macs.forEach { call("wake_on_lan", "send_magic_packet", mapOf("mac" to it)) }
                    kotlinx.coroutines.delay(2500)
                    val now = stateCache[tv.player]?.value
                    if (now != null && now !in setOf("off", "standby", "unavailable", "unknown")) break
                }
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

    /** Opens YouTube TV tuned to RedZone, with search navigation as fallback. */
    suspend fun watchRedZone(channelId: String?) {
        tuneWithFallback("NFL RedZone", channelId?.let { "youtubetv://watch/$it" })
    }

    /**
     * Channel tune on Apple TV. Reality check Dec 13, 2026: tvOS YouTube TV
     * claims neither the youtubetv:// scheme nor the tv.youtube.com universal
     * link, so play_media links are ignored and the app simply opens. We
     * still try the link twice (cheap, and it may start working), verify
     * strictly against the channel name Home Assistant reports, then fall
     * back to driving YouTube TV search with remote commands. Header status
     * is kept through the whole sequence so a tap never looks dead.
     */
    private suspend fun tuneWithFallback(label: String, link: String?) {
        keepMessage = true
        try {
            message = "Opening YouTube TV for $label"
            val st = state(appleTv)
            val wasOff = st == null || st.value in setOf("off", "standby", "unavailable", "unknown")
            if (wasOff) watchTv()
            call("media_player", "select_source", mapOf("entity_id" to appleTv, "source" to "YouTube TV"))
            // Let the app fully open before sending anything else.
            kotlinx.coroutines.delay(if (wasOff) 10000 else 6000)
            if (link != null) {
                val https = if (link.startsWith("youtubetv://watch/")) {
                    "https://tv.youtube.com/watch/" + link.removePrefix("youtubetv://watch/")
                } else link
                repeat(2) { attempt ->
                    message = "Tuning $label on YouTube TV (try ${attempt + 1})"
                    call("media_player", "play_media", mapOf(
                        "entity_id" to appleTv, "media_content_type" to "url",
                        "media_content_id" to https))
                    if (verifyPlaying(label, checks = 3)) {
                        message = "Now playing $label"
                        return
                    }
                }
            }
            message = "Link did not land, searching YouTube TV for $label"
            if (searchNavigate(label)) {
                message = "Now playing $label"
            } else {
                message = "Could not tune $label automatically. YouTube TV is open, pick it in Live or Search."
            }
        } finally {
            keepMessage = false
        }
    }

    /** Poll Home Assistant a few times for a strict channel match. */
    private suspend fun verifyPlaying(label: String, checks: Int): Boolean {
        repeat(checks) {
            kotlinx.coroutines.delay(2500)
            if (playingMatches(label)) return true
        }
        return false
    }

    /**
     * Strict match: YouTube TV must be the app, something must be playing,
     * and the reported channel or program title must name the channel.
     * A different live game on CBS must never pass for RedZone.
     */
    private suspend fun playingMatches(label: String): Boolean {
        val current = state(appleTv) ?: return false
        if (current.value !in setOf("playing", "paused")) return false
        val attrs = current.attrs
        val app = attrs.optString("app_name")
        if (app.isNotEmpty() && !app.contains("YouTube TV", ignoreCase = true)) return false
        fun clean(v: String) = v.uppercase().replace(Regex("[^A-Z0-9]"), "")
        val needle = clean(label).removePrefix("NFL")
        if (needle.isEmpty()) return false
        val channel = clean(attrs.optString("media_channel") + " " + attrs.optString("channel_name"))
        if (channel.contains(needle)) return true
        val title = clean(attrs.optString("media_title") + " " + attrs.optString("media_series_title"))
        return title.contains(needle)
    }

    /**
     * YouTube TV search via remote, anchored to the right end of the top
     * bar: back out of playback twice, up to the tabs, right until focus
     * stops at the profile icon, one left lands on the search magnifier.
     * Then type the channel name and pick the first result. If that opens
     * a channel page instead of playing, one more select starts Watch live.
     * Returns true only when Home Assistant confirms the channel playing.
     */
    private suspend fun searchNavigate(label: String): Boolean {
        val room = rooms[0]
        val apple = room.devices.first { it.kind == TVKind.APPLE_TV }
        suspend fun tap(key: Key, pauseMs: Long) {
            press(key, apple, room)
            kotlinx.coroutines.delay(pauseMs)
        }
        message = "Searching YouTube TV for $label: opening search"
        tap(Key.BACK, 1500)
        tap(Key.BACK, 1500)
        repeat(4) { tap(Key.UP, 450) }
        repeat(10) { tap(Key.RIGHT, 300) }
        tap(Key.LEFT, 600)
        tap(Key.OK, 2500)
        message = "Searching YouTube TV for $label: typing"
        if (!sendText(label)) {
            message = "Apple TV would not accept typed search for $label"
            return false
        }
        kotlinx.coroutines.delay(4000)
        message = "Searching YouTube TV for $label: picking result"
        tap(Key.DOWN, 800)
        tap(Key.OK, 3500)
        if (verifyPlaying(label, checks = 2)) return true
        // Channel page rather than playback: select again for Watch live.
        tap(Key.OK, 3500)
        if (verifyPlaying(label, checks = 2)) return true
        tap(Key.DOWN, 800)
        tap(Key.OK, 3500)
        return verifyPlaying(label, checks = 2)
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
            // tvOS ignores the youtubetv:// scheme (it only works on iOS), so
            // channel links go out as https://tv.youtube.com/watch/<id>,
            // which the Apple TV routes into the YouTube TV app.
            val link = if (url.startsWith("youtubetv://watch/")) {
                "https://tv.youtube.com/watch/" + url.removePrefix("youtubetv://watch/")
            } else url
            // YouTube TV needs a moment to be ready for a channel deep link,
            // longer on a cold start. Send it, then send it once more in case
            // the first one landed before the app was listening.
            kotlinx.coroutines.delay(if (wasOff) 8000 else 4500)
            call("media_player", "play_media", mapOf("entity_id" to appleTv, "media_content_type" to "url", "media_content_id" to link))
            if (link.contains("tv.youtube.com/watch/")) {
                kotlinx.coroutines.delay(3500)
                call("media_player", "play_media", mapOf("entity_id" to appleTv, "media_content_type" to "url", "media_content_id" to link))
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
        val label = when (Channels.normalize(channel ?: "")) {
            "NFL REDZONE" -> "NFL RedZone"
            else -> channel?.trim().orEmpty()
        }
        if (label.isEmpty()) { openApp("YouTube TV", link); return link != null }
        tuneWithFallback(label, link)
        return link != null
    }


    private fun flushOfflineQueue() {
        val pending = synchronized(offlineQueue) {
            val copy = offlineQueue.toList()
            offlineQueue.clear()
            copy
        }
        // A command that waited more than 15 seconds is dropped: replaying an old power or
        // play/pause press long after the tap would do the opposite of what's wanted now.
        val cutoff = System.currentTimeMillis() - 15_000
        for (q in pending) if (q.at >= cutoff) wsCall(q.domain, q.service, q.data)
    }

    /** Manual reconnect, used by the health dot fix button. */
    fun reconnectNow() {
        reconnectDelayMs = 3000L
        scope.launch {
            if (!local) discoverLocal()
            connectWs()
        }
    }

    val wsUp: Boolean get() = wsReady

    /** Cached state without a network round trip, for health checks. */
    fun cachedState(entity: String): EState? = stateCache[entity]

    /** Every media_player Home Assistant currently reports, keyed by entity id. */
    fun mediaPlayers(): Map<String, EState> =
        stateCache.filterKeys { it.startsWith("media_player.") }

    /**
     * Recent viewing from HA history, for seeding Continue Watching.
     * Returns (entity, attributes, lastChangedMillis) for playing states.
     * Empty when history is unavailable or the recorder is off.
     */
    suspend fun historyPlaying(entities: List<String>, days: Int = 7): List<Triple<String, JSONObject, Long>> {
        if (entities.isEmpty()) return emptyList()
        return try {
            val start = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date(System.currentTimeMillis() - days * 86_400_000L))
            val filter = entities.take(16).joinToString(",")
            val body = request("api/history/period/$start?filter_entity_id=$filter")
            val root = org.json.JSONArray(body)
            val out = mutableListOf<Triple<String, JSONObject, Long>>()
            val parse = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            for (i in 0 until root.length()) {
                val series = root.optJSONArray(i) ?: continue
                for (j in 0 until series.length()) {
                    val s = series.optJSONObject(j) ?: continue
                    if (s.optString("state") != "playing") continue
                    val attrs = s.optJSONObject("attributes") ?: continue
                    val whenMs = try {
                        parse.parse(s.optString("last_changed").take(19))?.time ?: 0L
                    } catch (e: Exception) { 0L }
                    out.add(Triple(s.optString("entity_id"), attrs, whenMs))
                }
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Types text on the Apple TV, for search boxes. Home Assistant exposes
     * this on some remote entities; when it does not, the call simply fails
     * and the caller shows a note.
     */
    suspend fun sendText(text: String): Boolean {
        val remote = rooms[0].devices.firstOrNull { it.kind == TVKind.APPLE_TV }?.remote ?: return false
        if (wsCall("remote", "send_text", mapOf("entity_id" to remote, "text" to text))) return true
        return try {
            request("api/services/remote/send_text",
                jsonOf(mapOf("entity_id" to remote, "text" to text)), fast = true)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Downloads artwork bytes for a now-playing picture path or URL. */
    suspend fun fetchBytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val address = if (path.startsWith("http")) path else baseUrl + path
            val conn = URL(address).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 4000
                conn.readTimeout = 6000
                conn.setRequestProperty("Authorization", "Bearer $token")
                if (conn.responseCode in 200..299) conn.inputStream.use { it.readBytes() } else null
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Wakes one TV, used by the health dot fix button. */
    suspend fun wakeDevice(tv: TVDevice) {
        val s = state(tv.player)
        if (s == null || s.value in setOf("off", "standby", "unavailable", "unknown")) wake(tv, s)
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

/** AES-GCM with a key held in the Android Keystore. Any failure returns null. */
private object Vault {
    private const val ALIAS = "whig_token"

    private fun key(): javax.crypto.SecretKey {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? javax.crypto.SecretKey)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun seal(text: String): String? = try {
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        android.util.Base64.encodeToString(sealed, android.util.Base64.NO_WRAP)
    } catch (e: Exception) {
        null
    }

    fun open(sealed: String): String? = try {
        val raw = android.util.Base64.decode(sealed, android.util.Base64.NO_WRAP)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key(), javax.crypto.spec.GCMParameterSpec(128, raw, 0, 12))
        String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}
