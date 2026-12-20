package com.sroka.whigtablet

import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.SharedPreferences
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val blue = Color(0xFF5CB0FF)
private val deepBlue = Color(0xFF2F6BFF)
private val inactive = setOf("off", "standby", "unavailable", "unknown")

private fun org.json.JSONObject.str(key: String): String? =
    if (has(key) && !isNull(key)) getString(key).ifBlank { null } else null

private fun Modifier.glassPanel(radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f))))
        // Lit from above, like glass: a bright top edge fading to almost nothing.
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.04f))), shape)
}

@Composable
fun App(ha: Ha, prefs: SharedPreferences) {
    Surface(Modifier.fillMaxSize(), color = Color(0xFF0B0D10), contentColor = Color.White) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.linearGradient(listOf(Color(0xFF101318), Color(0xFF0B0D10), Color(0xFF0E1016))))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF2F7BFF).copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(200f, 0f), radius = 800f,
                    ),
                )
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF1F4D9E).copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(2100f, 1300f), radius = 800f,
                    ),
                ),
        ) {
            if (ha.signedIn) RemoteScreen(ha, prefs) else SignIn(ha)
            // Calmer after dark: a soft veil over everything, taps pass through.
            var hour by remember { mutableStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
            LaunchedEffect(Unit) {
                while (true) {
                    hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    delay(60_000)
                }
            }
            if (hour >= 22 || hour < 6) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
            }
        }
    }
}

@Composable
private fun SignIn(ha: Ha) {
    var url by remember { mutableStateOf(ha.baseUrl) }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp).fillMaxWidth(0.55f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("30 Whig Tablet", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                "Connect to Home Assistant. In Home Assistant open your profile, then Security, " +
                    "and create a long-lived access token. Type or paste it here on this tablet.",
                color = Color.White.copy(alpha = 0.7f),
            )
            OutlinedTextField(
                url, { url = it }, label = { Text("Home Assistant address") }, colors = fieldColors(),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            OutlinedTextField(
                token, { token = it }, label = { Text("Long-lived access token") }, colors = fieldColors(),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
            )
            error?.let { Text(it, color = Color(0xFFFFA040)) }
            Button(
                enabled = !busy && url.isNotBlank() && token.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        error = ha.signIn(url, token)
                        busy = false
                    }
                },
            ) { Text(if (busy) "Connecting…" else "Connect") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoteScreen(ha: Ha, prefs: SharedPreferences) {
    val room = rooms[0]
    var deviceId by remember { mutableStateOf(prefs.getString("device_living", null)) }
    val tv = room.devices.firstOrNull { it.player == deviceId } ?: room.devices[0]
    val haptic = LocalHapticFeedback.current

    // Commands go out one at a time, in order.
    val queue = remember { Channel<suspend () -> Unit>(Channel.UNLIMITED) }
    LaunchedEffect(Unit) {
        for (job in queue) {
            job()
        }
    }
    fun enqueue(job: suspend () -> Unit) { queue.trySend(job) }
    fun buzz() { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    var opening by remember { mutableStateOf<String?>(null) }
    val feedbackScope = rememberCoroutineScope()
    fun announce(message: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        opening = message
        feedbackScope.launch {
            delay(3500)
            if (opening == message) opening = null
        }
    }
    // Spoken confirmation for voice requests.
    val context0 = LocalContext.current
    val tts = remember { android.speech.tts.TextToSpeech(context0) { } }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    fun speak(message: String) {
        try {
            tts.speak(message, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "whig")
        } catch (_: Exception) {
        }
    }

    var assistOpen by remember { mutableStateOf(false) }
    var assistPreset by remember { mutableStateOf<String?>(null) }
    var assistSpeak by remember { mutableStateOf(false) }

    /** One-tap voice: hear the request, decide, tune, confirm out loud. */
    fun runAssistant(request: String) {
        val key = prefs.getString("claude_key", null)
        if (key == null) {
            assistPreset = request
            assistOpen = true
            return
        }
        announce("On it…")
        feedbackScope.launch {
            val overrides = Assistant.parseChannels(prefs.getString("yt_channels", "") ?: "")
            val d = Assistant.decide(
                key, request, ha.installedApps(),
                Assistant.gamesText(Assistant.games()),
                Channels.knownNames(overrides),
            )
            if (d.house != null) {
                announce(d.say)
                speak(d.say)
                enqueue { executeHouse(ha, d) }
            } else if (d.app == null) {
                announce(d.say)
                speak(d.say)
            } else if (d.channel != null) {
                val tuned = Channels.idFor(d.channel, overrides) != null
                val say = if (tuned) d.say
                else "Opening YouTube TV. ${d.channel} needs one tap in the guide."
                announce(say)
                speak(say)
                enqueue { ha.tuneChannel(d.channel, overrides) }
            } else {
                announce(d.say)
                speak(d.say)
                enqueue { ha.openApp(d.app, d.url) }
            }
        }
    }

    var lastActive by remember { mutableStateOf(System.currentTimeMillis()) }
    var idle by remember { mutableStateOf(false) }
    fun wake() {
        lastActive = System.currentTimeMillis()
        idle = false
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) runAssistant(heard)
        else announce("Didn't hear that. Tap the mic and try again")
    }
    fun listen() {
        wake()
        if (prefs.getString("claude_key", null) == null) {
            assistSpeak = false
            assistOpen = true
            return
        }
        announce("Listening…")
        try {
            voiceLauncher.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "What do you want to watch?"),
            )
        } catch (_: Exception) {
            assistSpeak = true
            assistOpen = true
        }
    }

    var pendingNav by remember { mutableStateOf(0) }
    fun press(key: Key) {
        wake()
        val nav = key == Key.UP || key == Key.DOWN || key == Key.LEFT || key == Key.RIGHT
        if (nav) {
            if (pendingNav >= 4) return
            pendingNav++
            buzz()
            enqueue { try { ha.press(key, tv, room) } finally { pendingNav-- } }
        } else {
            buzz()
            enqueue { ha.press(key, tv, room) }
        }
    }

    var title by remember { mutableStateOf<String?>(null) }
    var subtitle by remember { mutableStateOf<String?>(null) }
    var appName by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<String?>(null) }
    var artwork by remember { mutableStateOf<ImageBitmap?>(null) }
    var positionSec by remember { mutableStateOf(0.0) }
    var durationSec by remember { mutableStateOf(0.0) }
    var positionAt by remember { mutableStateOf(0L) }
    var deviceStates by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var healthOpen by remember { mutableStateOf(false) }
    var watchEntries by remember { mutableStateOf(WatchLog.load(prefs)) }
    var searchOpen by remember { mutableStateOf(false) }
    var watchOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var inputOpen by remember { mutableStateOf(false) }
    var lightsOpen by remember { mutableStateOf(false) }
    var homeOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Updater.Found?>(null) }
    // Ambient header: clock and weather.
    var clock by remember { mutableStateOf(Date()) }
    var weather by remember { mutableStateOf<Pair<String, Int?>?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = Date()
            idle = System.currentTimeMillis() - lastActive > 120_000
            delay(10_000)
        }
    }
    LaunchedEffect(picture) {
        artwork = picture?.let { path ->
            ha.fetchBytes(path)?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            weather = ha.weather()
            delay(15 * 60_000)
        }
    }

    LaunchedEffect(Unit) {
        found = Updater.check(context)
        if (found?.newer == true) note = "Update available: open ⋮ and tap Update app"
        else if (!Settings.canDrawOverlays(context)) note = "For auto-open at startup: ⋮ → Turn on auto-open"
    }

    // Checks the TV every few seconds. If the tablet's Wi-Fi dozed, this reconnects by itself.
    LaunchedEffect(tv.player) {
        title = null; subtitle = null; volume = null; playing = false
        while (true) {
            val s = ha.state(tv.player)
            if (s != null) {
                val active = s.value !in inactive
                val name = s.attrs.str("media_title")
                val app = s.attrs.str("app_name")
                title = if (active) name ?: app else null
                appName = if (active) app else null
                subtitle = if (active) (s.attrs.str("media_series_title") ?: s.attrs.str("media_artist")
                    ?: if (name != null) app else null) else null
                playing = s.value == "playing"
                picture = s.attrs.str("entity_picture")
                positionSec = if (s.attrs.has("media_position") && !s.attrs.isNull("media_position")) {
                    s.attrs.getDouble("media_position")
                } else 0.0
                durationSec = if (s.attrs.has("media_duration") && !s.attrs.isNull("media_duration")) {
                    s.attrs.getDouble("media_duration")
                } else 0.0
                positionAt = System.currentTimeMillis()
                val source = if (room.speaker != null) ha.state(room.speaker) else s
                val level = source?.attrs?.let {
                    if (it.has("volume_level") && !it.isNull("volume_level")) it.getDouble("volume_level").toFloat() else null
                }
                if (!dragging) volume = if (source != null && source.value !in inactive) level else null
            }
            deviceStates = room.devices.associate { it.player to ha.state(it.player)?.value }
            delay(4000)
        }
    }

    // Continue Watching: track every media_player in the house. Something that
    // plays for at least 2 minutes earns a shortcut, kept only on this tablet.
    LaunchedEffect(Unit) {
        // Seed once from HA history so the row is not empty on day one.
        if (!prefs.getBoolean("watch_seeded", false)) {
            delay(6000)
            val entities = ha.mediaPlayers().keys.toList()
            val seeds = ha.historyPlaying(entities)
                .mapNotNull { (entity, attrs, whenMs) ->
                    watchEntryFrom(entity, attrs, whenMs)
                }
                .groupBy { it.key }
                .values.map { group -> group.maxByOrNull { it.lastWatched }!! }
                .sortedByDescending { it.lastWatched }
                .take(12)
            seeds.forEach { watchEntries = WatchLog.record(prefs, it) }
            prefs.edit().putBoolean("watch_seeded", true).apply()
        }
        val candidates = mutableMapOf<String, Pair<String, Long>>()
        val loggedAt = mutableMapOf<String, Long>()
        while (true) {
            val now = System.currentTimeMillis()
            for ((entity, state) in ha.mediaPlayers()) {
                if (state.value != "playing") {
                    candidates.remove(entity)
                    continue
                }
                val entry = watchEntryFrom(entity, state.attrs, now) ?: continue
                val seen = candidates[entity]
                if (seen == null || seen.first != entry.key) {
                    candidates[entity] = entry.key to now
                } else if (now - seen.second >= 120_000 &&
                    now - (loggedAt[entry.key] ?: 0L) >= 600_000
                ) {
                    loggedAt[entry.key] = now
                    watchEntries = WatchLog.record(prefs, entry)
                }
            }
            delay(15_000)
        }
    }

    fun openWatch(entry: WatchEntry) {
        val overrides = Assistant.parseChannels(prefs.getString("yt_channels", "") ?: "")
        val channelId = entry.channel?.let { Channels.idFor(it, overrides) }
        when {
            entry.app.equals("YouTube TV", true) && channelId != null -> {
                announce("Tuning ${entry.channel}…")
                enqueue { ha.tuneChannel(entry.channel, overrides) }
            }
            else -> {
                val app = StreamingApp.all.firstOrNull {
                    it.name.equals(entry.app, true) || it.appleSource.equals(entry.app, true)
                }
                announce("Opening ${entry.app}…")
                enqueue { if (app != null) ha.launch(app, tv) else ha.openApp(entry.app, null) }
            }
        }
    }

    if (lightsOpen) LightsDialog(ha) { lightsOpen = false }
    if (homeOpen) HomeDialog(ha) { homeOpen = false }
    if (searchOpen) SearchDialog(ha) { searchOpen = false }
    if (watchOpen) {
        ContinueWatchingDialog(
            entries = watchEntries.take(12),
            onRemove = { entry ->
                watchEntries = WatchLog.remove(prefs, entry)
                announce("Removed ${entry.title}")
            },
            onPick = { entry ->
                watchOpen = false
                openWatch(entry)
            },
            onClose = { watchOpen = false },
        )
    }
    if (healthOpen) {
        val down = mutableListOf<String>()
        if (!ha.online || !ha.wsUp) down.add("Home Assistant connection is down")
        for (d in room.devices) {
            val v = deviceStates[d.player]
            if (v == null || v in inactive) down.add("${d.label} is not answering")
        }
        AlertDialog(
            onDismissRequest = { healthOpen = false },
            title = { Text(if (down.isEmpty()) "Everything is answering" else "Something is down") },
            text = {
                Text(
                    if (down.isEmpty()) {
                        "Home Assistant, the Frame TV and the Apple TV are all reachable. " +
                            "Commands are going over the ${ha.pathLabel.lowercase()} path."
                    } else down.joinToString("\n")
                )
            },
            confirmButton = {
                if (down.isNotEmpty()) {
                    TextButton(onClick = {
                        ha.reconnectNow()
                        enqueue { room.devices.forEach { ha.wakeDevice(it) } }
                        healthOpen = false
                        announce("Reconnecting and waking the TVs")
                    }) { Text("Try to fix it") }
                }
            },
            dismissButton = {
                TextButton(onClick = { healthOpen = false }) { Text("Close") }
            },
        )
    }
    opening?.let { message ->
        Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -90)) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF0E1B3D).copy(alpha = 0.94f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 30.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 3.dp)
                Text(message, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (assistOpen) AssistantDialog(ha, prefs, assistPreset, assistSpeak) { assistOpen = false; assistPreset = null; assistSpeak = false }

    val apps = StreamingApp.available(tv.kind)
    // First tile is Continue Watching (sentinel), then the apps, then RedZone.
    val tiles: List<StreamingApp?> = listOf(StreamingApp("Continue Watching", "", null, 0xFF2F6BFF, "")) +
        apps.filter { it.name != "Plex" } + (if (tv.kind == TVKind.APPLE_TV) listOf(null) else emptyList())
    val shownApp = StreamingApp.all.firstOrNull { it.appleSource == appName || it.name == appName }
        ?: StreamingApp.all.firstOrNull {
            it.appleSource == subtitle || it.appleSource == title || it.name == subtitle || it.name == title
        }

    Box(Modifier.fillMaxSize()) {
    // Like the iPhone app: a heavy blur of what's playing tints the whole screen.
    val backdropArt = artwork
    if (backdropArt != null && Build.VERSION.SDK_INT >= 31) {
        Image(backdropArt, null, Modifier.fillMaxSize().blur(80.dp), contentScale = ContentScale.Crop, alpha = 0.38f)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Top bar
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        SimpleDateFormat("h:mm", Locale.US).format(clock),
                        fontSize = 44.sp, fontWeight = FontWeight.Light,
                    )
                    Column(Modifier.padding(bottom = 6.dp)) {
                        Text(
                            SimpleDateFormat("EEEE, MMMM d", Locale.US).format(clock),
                            fontSize = 16.sp, color = Color.White.copy(alpha = 0.85f),
                        )
                        val w = weather
                        Text(
                            if (w != null) {
                                val temp = w.second?.let { "$it° · " } ?: ""
                                "$temp${w.first.replaceFirstChar { it.uppercase() }} · Living Room · ${ha.pathLabel}"
                            } else "Living Room · 30 Whig · ${ha.pathLabel}",
                            fontSize = 15.sp, color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                }
                val status = if (!ha.online) "Reconnecting to Home Assistant…" else ha.message ?: note
                if (status != null) {
                    Text(
                        status,
                        fontSize = 15.sp,
                        color = Color(0xFFFFD27A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            run {
                val anyAnswering = room.devices.any { val v = deviceStates[it.player]; v != null && v !in inactive }
                val healthy = ha.online && ha.wsUp && anyAnswering
                Box(
                    Modifier
                        .padding(end = 14.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (healthy) Color(0xFF3DDC84) else Color(0xFFFFB020))
                        .clickable { wake(); healthOpen = true },
                )
            }
            Segmented(
                options = room.devices.map { it.label },
                selected = room.devices.indexOf(tv),
            ) { i ->
                buzz()
                deviceId = room.devices[i].player
                prefs.edit().putString("device_living", room.devices[i].player).apply()
            }
            Row(Modifier.padding(start = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(Icons.Filled.Mic, "Ask", 96.dp, primary = true, tint = Color.White) { listen() }
                GlassButton(Icons.Filled.Keyboard, "Search", 50.dp) { wake(); searchOpen = true }
                GlassButton(Icons.Filled.Lightbulb, "Lights", 50.dp, tint = Color(0xFFFFD866)) { lightsOpen = true }
                GlassButton(Icons.Filled.Tune, "Home", 50.dp, tint = Color(0xFFFF9F6B)) { homeOpen = true }
                Box {
                    GlassButton(Icons.Filled.Input, "Input", 50.dp) { inputOpen = true }
                    DropdownMenu(expanded = inputOpen, onDismissRequest = { inputOpen = false }) {
                        DropdownMenuItem(text = { Text("TV: HDMI (Apple TV)") }, onClick = { inputOpen = false; enqueue { ha.selectSource("media_player.living_room_frame_tv", "HDMI") } })
                        DropdownMenuItem(text = { Text("TV: built-in apps") }, onClick = { inputOpen = false; enqueue { ha.selectSource("media_player.living_room_frame_tv", "TV") } })
                        DropdownMenuItem(text = { Text("Soundbar: TV audio") }, onClick = { inputOpen = false; enqueue { ha.selectSource("media_player.living_room", "TV") } })
                    }
                }
                GlassButton(Icons.Filled.PowerSettingsNew, "Power", 50.dp, tint = Color(0xFFFF8A8A)) { buzz(); enqueue { ha.power(tv) } }
                Box {
                    GlassButton(Icons.Filled.MoreVert, "More", 50.dp) { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Ask by typing") }, onClick = { menuOpen = false; assistSpeak = false; assistOpen = true })
                        DropdownMenuItem(text = { Text("Turn off all TVs") }, onClick = { menuOpen = false; enqueue { ha.allOff() } })
                        DropdownMenuItem(
                            text = { Text(if (found?.newer == true) "Update app (new build)" else "Update app") },
                            onClick = {
                                menuOpen = false
                                scope.launch {
                                    note = "Checking for updates…"
                                    val f = Updater.check(context)
                                    found = f
                                    note = when {
                                        f == null -> "Couldn't reach GitHub. Try again"
                                        !f.newer -> "You're on the latest build"
                                        else -> { note = "Downloading update…"; Updater.install(context, f) }
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (Settings.canDrawOverlays(context)) "Auto-open: on" else "Turn on auto-open at startup") },
                            onClick = {
                                menuOpen = false
                                if (!Settings.canDrawOverlays(context)) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                                    )
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Exit app") },
                            onClick = {
                                menuOpen = false
                                context.stopService(Intent(context, MotionService::class.java))
                                context.findActivity()?.finishAndRemoveTask()
                            },
                        )
                        DropdownMenuItem(text = { Text("Sign out") }, onClick = { menuOpen = false; ha.signOut() })
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth > maxHeight
            val left: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    NowPlaying(
                        title, subtitle, shownApp, playing, artwork,
                        positionSec, durationSec, positionAt,
                        onPlayPause = { press(Key.PLAY_PAUSE) },
                        onSkipBack = { press(Key.REWIND) },
                        onSkipForward = { press(Key.FORWARD) },
                        onSeek = { seconds ->
                            enqueue {
                                ha.call("media_player", "media_seek",
                                    mapOf("entity_id" to tv.player, "seek_position" to seconds))
                            }
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickChip("💡 Lights", Modifier.weight(1f)) {
                            announce("Lights on"); enqueue { ha.call("light", "turn_on", mapOf("entity_id" to "light.living_room_lights", "brightness_pct" to 100)) }
                        }
                        QuickChip("Dim", Modifier.weight(1f)) {
                            announce("Dimming lights"); enqueue { ha.call("light", "turn_on", mapOf("entity_id" to "light.living_room_lights", "brightness_pct" to 25)) }
                        }
                        QuickChip("Off", Modifier.weight(1f)) {
                            announce("Lights off"); enqueue { ha.call("light", "turn_off", mapOf("entity_id" to "light.living_room_lights")) }
                        }
                        QuickChip("HDMI", Modifier.weight(1f)) {
                            announce("Switching to HDMI"); enqueue { ha.selectSource("media_player.living_room_frame_tv", "HDMI") }
                        }
                        QuickChip("TV apps", Modifier.weight(1f)) {
                            announce("Switching to TV apps"); enqueue { ha.selectSource("media_player.living_room_frame_tv", "TV") }
                        }
                        QuickChip("Sound", Modifier.weight(1f)) {
                            announce("Soundbar to TV audio"); enqueue { ha.selectSource("media_player.living_room", "TV") }
                        }
                    }
                    TouchPad(Modifier.weight(1f).fillMaxWidth()) { press(it) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassButton(Icons.Filled.VolumeOff, "Mute", 58.dp) { press(Key.MUTE) }
                        GlassButton(Icons.Filled.VolumeDown, "Volume down", 58.dp) { press(Key.VOLUME_DOWN) }
                        Box(Modifier.weight(1f).height(64.dp), contentAlignment = Alignment.Center) {
                            volume?.let { level ->
                                val target = room.speaker ?: tv.player
                                Slider(
                                    value = level,
                                    thumb = { Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White)) },
                                    onValueChange = { dragging = true; volume = it },
                                    onValueChangeFinished = {
                                        dragging = false
                                        buzz()
                                        volume?.let { v -> enqueue { ha.setVolume(v.toDouble(), target) } }
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = blue,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                    ),
                                )
                            }
                        }
                        GlassButton(Icons.Filled.VolumeUp, "Volume up", 58.dp) { press(Key.VOLUME_UP) }
                    }
                }
            }
            val right: @Composable (Modifier) -> Unit = { m ->
                BoxWithConstraints(m) {
                    val gap = 10.dp
                    val extraRows = 1
                    var cols = 4
                    var best = 0.dp
                    for (c in listOf(3, 4, 5, 6)) {
                        val rows = (tiles.size + c - 1) / c
                        val fit = minOf((maxWidth - gap * (c - 1)) / c, (maxHeight - gap * (rows + extraRows)) / (rows + extraRows.toFloat()))
                        if (fit > best) { best = fit; cols = c }
                    }
                    val g = best.coerceIn(50.dp, 170.dp)
                    val s = g * 0.9f
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        tiles.chunked(cols).forEach { rowApps ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                rowApps.forEach { app ->
                                    if (app != null && app.name == "Continue Watching") {
                                        ContinueTile(g) { watchOpen = true }
                                    } else if (app != null) {
                                        AppTile(app, g) {
                                            announce("Opening ${app.name}…"); enqueue { ha.launch(app, tv) }
                                        }
                                    } else {
                                        RedZoneTile(g) {
                                            announce("Tuning RedZone…")
                                            val id = Channels.idFor("NFL REDZONE", Assistant.parseChannels(prefs.getString("yt_channels", "") ?: ""))
                                            enqueue { ha.watchRedZone(id) }
                                        }
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            val n = minOf(g * 0.62f, 64.dp)
                            GlassButton(Icons.Filled.ArrowBack, "Back", n) { press(Key.BACK) }
                            GlassButton(Icons.Filled.Menu, "Menu", n) { press(Key.MENU) }
                            GlassButton(Icons.Filled.Home, "Home", n) { press(Key.HOME) }
                            GlassButton(Icons.Filled.FastRewind, "Rewind", n) { press(Key.REWIND) }
                            GlassButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", n * 1.15f, primary = true) { press(Key.PLAY_PAUSE) }
                            GlassButton(Icons.Filled.FastForward, "Forward", n) { press(Key.FORWARD) }
                        }
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    right(Modifier.weight(1f).fillMaxHeight())
                    left(Modifier.weight(1.3f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    right(Modifier.weight(1.3f).fillMaxWidth())
                    left(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
    if (idle) {
        AmbientScreen(clock, weather, title, subtitle, artwork) { wake() }
    }
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.glassPanel(26.dp).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (on) Brush.linearGradient(listOf(blue, deepBlue)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onSelect(i) }
                    .padding(horizontal = 26.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else Color.White.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun NowPlaying(
    title: String?,
    subtitle: String?,
    app: StreamingApp?,
    playing: Boolean,
    artwork: ImageBitmap?,
    positionSec: Double,
    durationSec: Double,
    positionAt: Long,
    onPlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSeek: (Double) -> Unit,
) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(playing) {
        while (playing) {
            tick = System.currentTimeMillis()
            delay(1000)
        }
    }
    val nowMs = if (tick > 0) tick else System.currentTimeMillis()
    val livePosition = if (playing && positionAt > 0) {
        positionSec + (nowMs - positionAt) / 1000.0
    } else positionSec
    Row(
        Modifier.fillMaxWidth().glassPanel(28.dp).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            artwork != null -> Image(
                artwork, title,
                Modifier.size(78.dp).clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop,
            )
            app != null -> AppIcon(app, 78.dp)
            else -> Box(
                Modifier.size(78.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(32.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Long titles (a game's two team names) get a second line instead of being cut off.
            val longTitle = (title?.length ?: 0) > 22
            Text(title ?: "Nothing playing", fontSize = if (longTitle) 22.sp else 27.sp,
                lineHeight = if (longTitle) 26.sp else 32.sp, fontWeight = FontWeight.SemiBold,
                maxLines = if (longTitle) 2 else 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle ?: if (title != null) (if (playing) "Playing" else "Paused") else "Pick something below",
                fontSize = 19.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (title != null && durationSec > 4 * 3600) {
                LiveBadge()
            } else if (durationSec > 0 && title != null) {
                val fraction = (scrub ?: (livePosition / durationSec).toFloat()).coerceIn(0f, 1f)
                Slider(
                    value = fraction,
                    onValueChange = { scrub = it },
                    onValueChangeFinished = {
                        scrub?.let { onSeek(it * durationSec) }
                        scrub = null
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = blue,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(fraction * durationSec), fontSize = 15.sp, color = Color.White.copy(alpha = 0.75f))
                    Text(formatTime(durationSec), fontSize = 15.sp, color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
        if (title != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(Icons.Filled.FastRewind, "Skip back", 64.dp) { onSkipBack() }
                GlassButton(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    "Play or pause", 76.dp, primary = true,
                ) { onPlayPause() }
                GlassButton(Icons.Filled.FastForward, "Skip forward", 64.dp) { onSkipForward() }
            }
        }
    }
}

private fun formatTime(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun GlassButton(
    icon: ImageVector,
    description: String,
    size: Dp,
    primary: Boolean = false,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "press")
    val fill = if (primary) {
        Brush.linearGradient(listOf(blue, deepBlue))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.09f)))
    }
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (primary) Modifier.shadow(18.dp, CircleShape, ambientColor = deepBlue, spotColor = deepBlue) else Modifier)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.06f))), CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(size * 0.44f))
    }
}

@Composable
private fun AppIcon(app: StreamingApp, size: Dp) {
    val context = LocalContext.current
    var bitmap by remember(app.storeId) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app.storeId) { bitmap = AppIcons.load(context, app) }
    val shape = RoundedCornerShape(size * 0.225f)
    Box(Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b, app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (app.name == "FOX Sports") {
            // FOX navy tile, bold stacked wordmark filling the tile like the real app icon.
            Box(Modifier.fillMaxSize().background(Color(0xFF003DA5)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "FOX",
                        color = Color.White,
                        fontSize = (size.value * 0.34f).sp,
                        lineHeight = (size.value * 0.36f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (size.value * 0.02f).sp,
                    )
                    Text(
                        "SPORTS",
                        color = Color.White,
                        fontSize = (size.value * 0.17f).sp,
                        lineHeight = (size.value * 0.19f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (size.value * 0.06f).sp,
                    )
                }
            }
        } else if (app.name == "Gotham Sports") {
            // Dark Gotham tile, clean stacked name with a blue accent bar.
            Box(Modifier.fillMaxSize().background(Color(0xFF0B1F4A)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "GOTHAM",
                        color = Color.White,
                        fontSize = (size.value * 0.17f).sp,
                        lineHeight = (size.value * 0.20f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (size.value * 0.015f).sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(size * 0.05f))
                    Box(Modifier.width(size * 0.42f).height(size * 0.035f).background(Color(0xFF2E7CF6), RoundedCornerShape(50)))
                    Spacer(Modifier.height(size * 0.05f))
                    Text(
                        "SPORTS",
                        color = Color(0xFFBFD6FF),
                        fontSize = (size.value * 0.12f).sp,
                        lineHeight = (size.value * 0.15f).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (size.value * 0.05f).sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(Color(app.color)).padding(horizontal = size * 0.08f), contentAlignment = Alignment.Center) {
                Text(
                    app.name,
                    fontSize = (size.value * if (app.name.length > 10) 0.16f else 0.20f).sp,
                    lineHeight = (size.value * 0.22f).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: StreamingApp, size: Dp, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "tile")
    val haptic = LocalHapticFeedback.current
    Column(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onLongClick = onLongClick,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.shadow(10.dp, RoundedCornerShape(size * 0.225f))) {
            AppIcon(app, size)
        }
    }
}

/** Swipe to move (keep dragging to move further). Tap to select. */
@Composable
private fun TouchPad(modifier: Modifier, onKey: (Key) -> Unit) {
    val send by rememberUpdatedState(onKey)
    val density = LocalDensity.current
    val step = with(density) { 46.dp.toPx() }
    val slop = with(density) { 14.dp.toPx() }
    var finger by remember { mutableStateOf<Offset?>(null) }
    // A ring spreads out from each tap, so OK feels acknowledged.
    var rippleAt by remember { mutableStateOf<Offset?>(null) }
    val ripple = remember { androidx.compose.animation.core.Animatable(1f) }
    val rippleScope = rememberCoroutineScope()
    Box(
        modifier
            .glassPanel(40.dp)
            .pointerInput(step) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    finger = down.position
                    var last = down.position
                    var total = 0f
                    var ax = 0f
                    var ay = 0f
                    var lastSent = 0L
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        finger = change.position
                        if (change.changedToUp()) {
                            if (total < slop) {
                                send(Key.OK)
                                rippleAt = change.position
                                rippleScope.launch {
                                    ripple.snapTo(0f)
                                    ripple.animateTo(1f, androidx.compose.animation.core.tween(450))
                                }
                            }
                            break
                        }
                        if (!change.pressed) break
                        val dx = change.position.x - last.x
                        val dy = change.position.y - last.y
                        last = change.position
                        total += kotlin.math.abs(dx) + kotlin.math.abs(dy)
                        ax = (ax + dx).coerceIn(-step * 1.5f, step * 1.5f)
                        ay = (ay + dy).coerceIn(-step * 1.5f, step * 1.5f)
                        val now = change.uptimeMillis
                        if (now - lastSent >= 130 && (kotlin.math.abs(ax) >= step || kotlin.math.abs(ay) >= step)) {
                            lastSent = now
                            if (kotlin.math.abs(ax) >= kotlin.math.abs(ay)) {
                                if (ax > 0) { send(Key.RIGHT); ax -= step } else { send(Key.LEFT); ax += step }
                            } else {
                                if (ay > 0) { send(Key.DOWN); ay -= step } else { send(Key.UP); ay += step }
                            }
                        }
                        change.consume()
                    }
                    finger = null
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Dot grid texture
            val gap = 34.dp.toPx()
            var gx = gap / 2
            while (gx < size.width) {
                var gy = gap / 2
                while (gy < size.height) {
                    drawCircle(Color.White.copy(alpha = 0.10f), radius = 1.6.dp.toPx(), center = Offset(gx, gy))
                    gy += gap
                }
                gx += gap
            }
            // Center ring
            drawCircle(Color.White.copy(alpha = 0.16f), radius = 46.dp.toPx(), center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.08f), radius = 40.dp.toPx(), center = center)
            finger?.let {
                drawCircle(
                    Brush.radialGradient(listOf(blue.copy(alpha = 0.42f), blue.copy(alpha = 0.10f), Color.Transparent), center = it, radius = 150.dp.toPx()),
                    radius = 150.dp.toPx(), center = it,
                )
            }
            val spread = ripple.value
            val tapped = rippleAt
            if (tapped != null && spread < 1f) {
                drawCircle(
                    blue.copy(alpha = (1f - spread) * 0.85f),
                    radius = (24f + 120f * spread).dp.toPx(), center = tapped,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
                )
            }
        }
        Text("▲", color = Color.White.copy(alpha = 0.4f), fontSize = 22.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        Text("▼", color = Color.White.copy(alpha = 0.4f), fontSize = 22.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        Text("◀", color = Color.White.copy(alpha = 0.4f), fontSize = 22.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp))
        Text("▶", color = Color.White.copy(alpha = 0.4f), fontSize = 22.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
        Text("OK", color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}


private val livingLights = listOf(
    "Recessed" to "light.living_room_living_room_recessed",
    "Chandeliers" to "light.living_room_chandeliers",
)

@Composable
private fun LightsDialog(ha: Ha, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val on = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val level = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
    LaunchedEffect(Unit) {
        while (true) {
            for ((_, id) in livingLights) {
                ha.state(id)?.let { s ->
                    on[id] = s.value == "on"
                    if (s.attrs.has("brightness") && !s.attrs.isNull("brightness")) {
                        level[id] = s.attrs.getInt("brightness") / 255f
                    }
                }
            }
            delay(3000)
        }
    }
    fun turn(id: String, enable: Boolean, pct: Int? = null) {
        on[id] = enable
        scope.launch {
            if (!enable) ha.call("light", "turn_off", mapOf("entity_id" to id))
            else if (pct != null) ha.call("light", "turn_on", mapOf("entity_id" to id, "brightness_pct" to pct))
            else ha.call("light", "turn_on", mapOf("entity_id" to id))
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF223A73),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Living room lights", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { livingLights.forEach { turn(it.second, true) } }) { Text("All on") }
                    Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { livingLights.forEach { turn(it.second, false) } }) { Text("All off") }
                }
                livingLights.forEach { (name, id) ->
                    val isOn = on[id] == true
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, fontSize = 18.sp, modifier = Modifier.weight(1f))
                            Switch(checked = isOn, onCheckedChange = { turn(id, it) })
                        }
                        if (isOn) {
                            var value by remember(id) { mutableStateOf(level[id] ?: 1f) }
                            Slider(
                                value = value,
                                onValueChange = { value = it },
                                onValueChangeFinished = { turn(id, true, (value * 100).toInt().coerceAtLeast(1)) },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color(0xFFFFD866),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                ),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = onClose) { Text("Done", color = Color.White) } },
    )
}


private const val THERMOSTAT = "climate.downstairs_downstairs"

/** Sleep timer that outlives the dialog. */
private object SleepTimer {
    var endsAt by mutableStateOf(0L)
    private var job: kotlinx.coroutines.Job? = null
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
    fun start(ha: Ha, minutes: Int) {
        job?.cancel()
        endsAt = System.currentTimeMillis() + minutes * 60_000L
        job = scope.launch {
            delay(minutes * 60_000L)
            ha.allOff()
            ha.call("media_player", "turn_off", mapOf("entity_id" to "media_player.living_room"))
            endsAt = 0L
        }
    }
    fun cancel() { job?.cancel(); endsAt = 0L }
}

@Composable
private fun HomeDialog(ha: Ha, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<Int?>(null) }
    var target by remember { mutableStateOf<Int?>(null) }
    var action by remember { mutableStateOf("") }
    var vol by remember { mutableStateOf(0f) }
    var track by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            ha.state(THERMOSTAT)?.let { s ->
                if (!s.attrs.isNull("current_temperature")) current = s.attrs.optDouble("current_temperature").toInt()
                if (!s.attrs.isNull("temperature")) target = s.attrs.optDouble("temperature").toInt()
                action = s.attrs.optString("hvac_action", "")
            }
            ha.state("media_player.living_room")?.let { s ->
                if (!s.attrs.isNull("volume_level")) vol = s.attrs.optDouble("volume_level").toFloat()
                track = listOf(s.attrs.optString("media_artist", ""), s.attrs.optString("media_title", "")).filter { it.isNotBlank() }.joinToString(" – ")
            }
            now = System.currentTimeMillis()
            delay(3000)
        }
    }
    fun setTarget(t: Int) {
        target = t
        scope.launch { ha.call("climate", "set_temperature", mapOf("entity_id" to THERMOSTAT, "temperature" to t)) }
    }
    val btn = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White)
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF223A73),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Home", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Thermostat · Downstairs", fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(colors = btn, onClick = { target?.let { setTarget((it - 1).coerceAtLeast(50)) } }) { Text("−", fontSize = 24.sp) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(target?.let { "$it°" } ?: "--", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                        Text("Now ${current ?: "--"}° ${if (action == "heating") "· heating" else ""}", fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                    Button(colors = btn, onClick = { target?.let { setTarget((it + 1).coerceAtMost(90)) } }) { Text("+", fontSize = 24.sp) }
                }
                Text("Sonos", fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f))
                if (track.isNotBlank()) Text(track, fontSize = 17.sp, maxLines = 1)
                var v by remember(vol) { mutableStateOf(vol) }
                Slider(
                    value = v,
                    onValueChange = { v = it },
                    onValueChangeFinished = { scope.launch { ha.setVolume(v.toDouble(), "media_player.living_room") } },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF5CB0FF), inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
                )
                Text("Sleep timer", fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f))
                val left = ((SleepTimer.endsAt - now) / 60_000L).coerceAtLeast(0)
                if (SleepTimer.endsAt > 0) Text("TVs and Sonos turn off in about $left min", fontSize = 16.sp, color = Color(0xFFFFD866))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(30, 60, 90).forEach { m ->
                        Button(colors = btn, onClick = { SleepTimer.start(ha, m); now = System.currentTimeMillis() }) { Text("$m min") }
                    }
                    if (SleepTimer.endsAt > 0) Button(colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A3B3B), contentColor = Color.White), onClick = { SleepTimer.cancel() }) { Text("Cancel") }
                }
            }
        },
        confirmButton = { TextButton(colors = btn, onClick = onClose) { Text("Done", color = Color.White) } },
    )
}



/** Runs a voice house command: living room lights or the downstairs thermostat. */
private suspend fun executeHouse(ha: Ha, d: Assistant.Decision) {
    when (d.house) {
        "lights_on" -> ha.call("light", "turn_on",
            mapOf("entity_id" to "light.living_room_lights", "brightness_pct" to 100))
        "lights_off" -> ha.call("light", "turn_off",
            mapOf("entity_id" to "light.living_room_lights"))
        "lights_dim" -> ha.call("light", "turn_on",
            mapOf("entity_id" to "light.living_room_lights",
                "brightness_pct" to (d.houseValue?.toInt() ?: 25).coerceIn(1, 100)))
        "thermostat" -> d.houseValue?.let { t ->
            ha.call("climate", "set_temperature",
                mapOf("entity_id" to "climate.downstairs_downstairs", "temperature" to t))
        }
    }
}

@Composable
private fun AssistantDialog(ha: Ha, prefs: SharedPreferences, preset: String?, autoSpeak: Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(prefs.getString("claude_key", null)) }
    var keyInput by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var channelText by remember { mutableStateOf(prefs.getString("yt_channels", "FOX = \nCBS = \nNBC = \nABC = \nNFL RedZone = ") ?: "") }
    var editChannels by remember { mutableStateOf(false) }

    fun go(request: String) {
        val k = key ?: return
        if (request.isBlank() || busy) return
        busy = true
        status = "Thinking…"
        scope.launch {
            val apps = ha.installedApps()
            val games = Assistant.sports()
            val map = Assistant.parseChannels(channelText)
            val d = Assistant.decide(k, request, apps, games, Channels.knownNames(map))
            if (d.house != null) {
                status = d.say
                executeHouse(ha, d)
            } else if (d.app != null && d.channel != null) {
                val tuned = Channels.idFor(d.channel, map) != null
                status = if (tuned) d.say
                else "Opening YouTube TV. ${d.channel} needs one tap in the guide, or paste its link below once."
                ha.tuneChannel(d.channel, map)
            } else if (d.app != null) {
                status = d.say
                ha.openApp(d.app, d.url)
            } else {
                status = d.say
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        if (preset != null && key != null) { text = preset; go(preset) }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) { text = heard; go(heard) }
        else status = "Didn't hear anything. If voice doesn't work on this tablet, tap the text box and use the microphone key on the keyboard"
    }

    LaunchedEffect(Unit) {
        if (autoSpeak && key != null) {
            try {
                voice.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "What do you want to watch?"),
                )
            } catch (e: Exception) {
                status = "Voice isn't available on this tablet. Tap the box and use the keyboard's microphone"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF223A73),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("What do you want to watch?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (key == null) {
                    Text("Paste your Anthropic API key once. It stays on this tablet.", fontSize = 15.sp)
                    OutlinedTextField(
                        colors = fieldColors(),
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = {
                        val k = keyInput.trim()
                        if (k.isNotEmpty()) { prefs.edit().putString("claude_key", k).apply(); key = k; keyInput = "" }
                    }) { Text("Save key") }
                } else {
                    OutlinedTextField(
                        colors = fieldColors(),
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("e.g. a rom-com, or the Giants game") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { text = "NFL RedZone"; go("NFL RedZone") }, enabled = !busy) { Text("🏈 RedZone") }
                        Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { text = "the Giants game"; go("the Giants game") }, enabled = !busy) { Text("Giants game") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = {
                            try {
                                voice.launch(
                                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "What do you want to watch?"),
                                )
                            } catch (e: Exception) {
                                status = "Voice isn't available on this tablet. Type it instead"
                            }
                        }) { Text("🎤 Speak") }
                        Button(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { go(text) }, enabled = !busy) { Text("Go") }
                    }
                    Row {
                        TextButton(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { editChannels = !editChannels }) {
                            Text("Channel links", color = Color.White.copy(alpha = 0.7f))
                        }
                        TextButton(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = { prefs.edit().remove("claude_key").apply(); key = null }) {
                            Text("Change key", color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                    if (editChannels) {
                        Text("National channels are built in. Local ones (FOX, CBS, NBC, ABC) and RedZone differ by market: paste each link once, NAME = link copied from the YouTube TV app (Share, Copy link)", fontSize = 13.sp)
                        OutlinedTextField(
                        colors = fieldColors(),
                            value = channelText,
                            onValueChange = { channelText = it; prefs.edit().putString("yt_channels", it).apply() },
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                        )
                    }
                }
                status?.let { Text(it, fontSize = 16.sp, color = Color(0xFF9DFFC4)) }
            }
        },
        confirmButton = { TextButton(colors = ButtonDefaults.buttonColors(containerColor = deepBlue, contentColor = Color.White), onClick = onClose) { Text("Close", color = Color.White) } },
    )
}


@Composable
private fun QuickChip(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(46.dp)
            .glassPanel(27.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}


@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
    cursorColor = Color.White,
)


@Composable
private fun RedZoneTile(size: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(size * 0.225f)
    Box(
        Modifier
            .size(size)
            .shadow(10.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFE03048), Color(0xFF7A0F1F))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🏈", fontSize = (size.value * 0.34f).sp)
            Text("WATCH", fontSize = (size.value * 0.12f).sp, fontWeight = FontWeight.Bold)
            Text("REDZONE", fontSize = (size.value * 0.14f).sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** Furniture mode: big clock over blurred artwork. Tap anywhere to wake. */
@Composable
private fun AmbientScreen(
    clock: Date,
    weather: Pair<String, Int?>?,
    title: String?,
    subtitle: String?,
    artwork: ImageBitmap?,
    onWake: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B1226)).clickable { onWake() },
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            val artModifier = if (Build.VERSION.SDK_INT >= 31) {
                Modifier.fillMaxSize().blur(60.dp)
            } else Modifier.fillMaxSize()
            Image(artwork, null, artModifier, contentScale = ContentScale.Crop, alpha = 0.55f)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                SimpleDateFormat("h:mm", Locale.US).format(clock),
                fontSize = 150.sp, fontWeight = FontWeight.Light, color = Color.White,
            )
            Text(
                SimpleDateFormat("EEEE, MMMM d", Locale.US).format(clock),
                fontSize = 30.sp, color = Color.White.copy(alpha = 0.85f),
            )
            weather?.let { w ->
                val temp = w.second?.let { "$it° · " } ?: ""
                Text(
                    "$temp${w.first.replaceFirstChar { it.uppercase() }}",
                    fontSize = 24.sp, color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            if (title != null) {
                Text(
                    title, fontSize = 26.sp, fontWeight = FontWeight.Medium, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 36.dp, start = 48.dp, end = 48.dp),
                )
                subtitle?.let {
                    Text(it, fontSize = 20.sp, color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Types into the Apple TV search box, when Home Assistant supports it. */
@Composable
private fun SearchDialog(ha: Ha, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Search on Apple TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Open search on the TV first, then type here and send.",
                    color = Color.White.copy(alpha = 0.8f),
                )
                OutlinedTextField(
                    text, { text = it }, label = { Text("Search text") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                status?.let { Text(it, color = Color(0xFFFFD27A)) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && text.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        val ok = ha.sendText(text.trim())
                        busy = false
                        status = if (ok) "Sent to the TV."
                        else "The Apple TV did not accept typed text. Use the touch pad and the on-screen keyboard."
                        if (ok) onClose()
                    }
                },
            ) { Text(if (busy) "Sending…" else "Send") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Close") }
        },
    )
}

/** Builds a Continue Watching entry from a media_player's attributes, or null. */
private fun watchEntryFrom(entity: String, attrs: org.json.JSONObject, whenMs: Long): WatchEntry? {
    val app = attrs.str("app_name") ?: attrs.str("source") ?: return null
    val title = attrs.str("media_series_title") ?: attrs.str("media_title") ?: return null
    if (title.isBlank() || title.equals(app, true)) return null
    // Skip music and generic screens; this row is for shows and channels.
    if (attrs.str("media_content_type") == "music") return null
    val channel = attrs.str("media_channel") ?: attrs.str("channel_name")
        ?: if (app.equals("YouTube TV", true)) attrs.str("source") else null
    // Live TV is left out: a channel, a live-only app, or something with no real end.
    if (WatchLog.isLive(normalizeAppName(app), channel)) return null
    if (attrs.optDouble("media_duration", 0.0) > 4 * 3600) return null
    val friendly = attrs.str("friendly_name")
    val room = friendly?.takeUnless {
        it.contains("Living Room", true) || it.equals("Apple TV", true)
    }
    return WatchEntry(
        title = title,
        app = normalizeAppName(app),
        channel = channel?.takeUnless { it.equals(app, true) },
        room = room,
        lastWatched = whenMs,
        count = 1,
    )
}

/** Maps the names Apple TV reports onto the app names the grid uses. */
private fun normalizeAppName(app: String): String = when (app.lowercase()) {
    "amazon prime video", "prime video" -> "Prime Video"
    "max", "hbo max" -> "HBO Max"
    "tv", "apple tv", "apple tv+" -> "Apple TV"
    "paramount+" -> "Paramount+"
    "disney+" -> "Disney+"
    else -> app
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueTile(size: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "tile")
    val haptic = LocalHapticFeedback.current
    Column(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .shadow(10.dp, RoundedCornerShape(size * 0.225f))
                .size(size)
                .clip(RoundedCornerShape(size * 0.225f))
                .background(Brush.linearGradient(listOf(blue, deepBlue)))
                .padding(horizontal = size * 0.06f),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.History, "Continue Watching", tint = Color.White, modifier = Modifier.size(size * 0.34f))
                Text(
                    "Continue Watching",
                    fontSize = (size.value * 0.15f).sp,
                    lineHeight = (size.value * 0.18f).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2,
                )
            }
        }
    }
}

/** Popup listing tracked shows. Tap to watch, long-press to remove. */
@Composable
private fun ContinueWatchingDialog(
    entries: List<WatchEntry>,
    onRemove: (WatchEntry) -> Unit,
    onPick: (WatchEntry) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Continue Watching", fontWeight = FontWeight.Bold) },
        text = {
            if (entries.isEmpty()) {
                Text(
                    "Nothing here yet. Shows you watch for a few minutes will appear here.",
                    color = Color.White.copy(alpha = 0.8f),
                )
            } else {
                Column(
                    Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entries.forEach { entry ->
                        WatchRow(entry, onRemove = { onRemove(entry) }) { onPick(entry) }
                    }
                    Text(
                        "Long-press a show to remove it.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onClose) { Text("Close") }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WatchRow(entry: WatchEntry, onRemove: () -> Unit, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val label = listOfNotNull(
        entry.channel ?: entry.app,
        entry.room,
        WatchLog.relativeLabel(entry.lastWatched),
    ).joinToString(" · ")
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRemove()
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            entry.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            label,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/** LIVE pill with a pulsing dot, matching the iPhone app. */
@Composable
private fun LiveBadge() {
    var dim by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(900)
            dim = !dim
        }
    }
    val dot by animateFloatAsState(if (dim) 0.25f else 1f, label = "live")
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE5282F))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = dot)))
        Text("LIVE", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color.White)
    }
}
