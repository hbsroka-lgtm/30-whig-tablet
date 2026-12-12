package com.sroka.whigtablet

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val glass = Color.White.copy(alpha = 0.08f)
private val backdrop = androidx.compose.ui.graphics.Brush.verticalGradient(
    listOf(Color(0xFF0B1220), Color(0xFF111A2B), Color(0xFF0E1116)),
)

private val inactive = setOf("off", "standby", "unavailable", "unknown")

private fun org.json.JSONObject.str(key: String): String? =
    if (has(key) && !isNull(key)) getString(key).ifBlank { null } else null

@Composable
fun App(ha: Ha, prefs: SharedPreferences) {
    // Surface makes the background opaque and sets white as the default text color.
    androidx.compose.material3.Surface(
        Modifier.fillMaxSize(),
        color = Color(0xFF0E1116),
        contentColor = Color.White,
    ) {
        Box(Modifier.fillMaxSize().background(backdrop)) {
            if (ha.signedIn) RemoteScreen(ha, prefs) else SignIn(ha)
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
                url, { url = it }, label = { Text("Home Assistant address") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            OutlinedTextField(
                token, { token = it }, label = { Text("Long-lived access token") },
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

@Composable
private fun RemoteScreen(ha: Ha, prefs: SharedPreferences) {
    var roomName by remember { mutableStateOf(prefs.getString("room", "Living Room") ?: "Living Room") }
    val room = rooms.firstOrNull { it.name == roomName } ?: rooms[0]
    var deviceId by remember(room.name) { mutableStateOf(prefs.getString("device_${room.name}", null)) }
    val tv = room.devices.firstOrNull { it.player == deviceId } ?: room.devices[0]
    val haptic = LocalHapticFeedback.current

    // Commands go out one at a time, in order.
    val queue = remember { Channel<suspend () -> Unit>(Channel.UNLIMITED) }
    LaunchedEffect(Unit) {
        for (job in queue) {
            job()
            delay(120)
        }
    }
    fun enqueue(job: suspend () -> Unit) { queue.trySend(job) }
    fun buzz() { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun press(key: Key) { buzz(); enqueue { ha.press(key, tv, room) } }

    var title by remember { mutableStateOf<String?>(null) }
    var subtitle by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }

    // Checks the TV every few seconds. If the tablet's Wi-Fi dozed, this reconnects by itself.
    LaunchedEffect(tv.player, room.speaker) {
        title = null; subtitle = null; volume = null; playing = false
        while (true) {
            val s = ha.state(tv.player)
            if (s != null) {
                val active = s.value !in inactive
                val name = s.attrs.str("media_title")
                val app = s.attrs.str("app_name")
                title = if (active) name ?: app else null
                subtitle = if (active) (s.attrs.str("media_series_title") ?: s.attrs.str("media_artist")
                    ?: if (name != null) app else null) else null
                playing = s.value == "playing"
                val source = if (room.speaker != null) ha.state(room.speaker) else s
                val level = source?.attrs?.let { if (it.has("volume_level") && !it.isNull("volume_level")) it.getDouble("volume_level").toFloat() else null }
                if (!dragging) volume = if (source != null && source.value !in inactive) level else null
            }
            delay(4000)
        }
    }

    val apps = StreamingApp.available(tv.kind)
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        // Top bar
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rooms.forEach { r ->
                    FilterChip(
                        selected = r.name == room.name,
                        onClick = { roomName = r.name; prefs.edit().putString("room", r.name).apply(); buzz() },
                        label = { Text(r.name, fontSize = 16.sp) },
                    )
                }
                if (room.devices.size > 1) {
                    Text("|", color = Color.White.copy(alpha = 0.3f), modifier = Modifier.align(Alignment.CenterVertically))
                    room.devices.forEach { d ->
                        FilterChip(
                            selected = d.player == tv.player,
                            onClick = { deviceId = d.player; prefs.edit().putString("device_${room.name}", d.player).apply(); buzz() },
                            label = { Text(d.label, fontSize = 16.sp) },
                        )
                    }
                }
            }
            RoundButton(Icons.Filled.PowerSettingsNew, "Power", 48.dp, Color(0xFFFF6B6B)) { buzz(); enqueue { ha.power(tv) } }
            TextButton(onClick = { buzz(); enqueue { ha.allOff() } }) { Text("All off") }
            TextButton(onClick = { ha.signOut() }) { Text("Sign out") }
        }

        val status = if (!ha.online) "Reconnecting to Home Assistant…" else ha.message
        if (status != null) {
            Text(status, color = Color(0xFFFFA040), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
            val wide = maxWidth > maxHeight
            val pad: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    NowPlaying(title, subtitle)
                    TouchPad(Modifier.weight(1f).fillMaxWidth()) { press(it) }
                }
            }
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    ButtonRow {
                        RoundButton(Icons.Filled.ArrowBack, "Back") { press(Key.BACK) }
                        RoundButton(Icons.Filled.Menu, "Menu") { press(Key.MENU) }
                        RoundButton(Icons.Filled.Home, "Home") { press(Key.HOME) }
                    }
                    ButtonRow {
                        RoundButton(Icons.Filled.FastRewind, "Rewind") { press(Key.REWIND) }
                        RoundButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", tint = MaterialTheme.colorScheme.primary) { press(Key.PLAY_PAUSE) }
                        RoundButton(Icons.Filled.FastForward, "Forward") { press(Key.FORWARD) }
                    }
                    ButtonRow {
                        RoundButton(Icons.Filled.VolumeDown, "Volume down") { press(Key.VOLUME_DOWN) }
                        RoundButton(Icons.Filled.VolumeOff, "Mute") { press(Key.MUTE) }
                        RoundButton(Icons.Filled.VolumeUp, "Volume up") { press(Key.VOLUME_UP) }
                    }
                    volume?.let { level ->
                        val target = room.speaker ?: tv.player
                        Slider(
                            value = level,
                            onValueChange = { dragging = true; volume = it },
                            onValueChangeFinished = {
                                dragging = false
                                buzz()
                                volume?.let { v -> enqueue { ha.setVolume(v.toDouble(), target) } }
                            },
                        )
                    }
                    if (apps.isNotEmpty()) {
                        LazyVerticalGrid(
                            GridCells.Adaptive(110.dp), Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(apps) { app ->
                                Box(
                                    Modifier.height(72.dp).clip(RoundedCornerShape(18.dp))
                                        .background(Color(app.color))
                                        .clickable { buzz(); enqueue { ha.launch(app, tv) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(app.name, color = Color.White, fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 2)
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    pad(Modifier.weight(1.1f).fillMaxSize())
                    controls(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    pad(Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.weight(1.2f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun NowPlaying(title: String?, subtitle: String?) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(glass).padding(18.dp),
    ) {
        Text(title ?: "Nothing playing", fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle ?: " ", fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    description: String,
    size: androidx.compose.ui.unit.Dp = 84.dp,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(glass).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(size * 0.42f))
    }
}

/** Swipe to move (keep dragging to move further). Tap to select. */
@Composable
private fun TouchPad(modifier: Modifier, onKey: (Key) -> Unit) {
    val send by rememberUpdatedState(onKey)
    val step = with(LocalDensity.current) { 60.dp.toPx() }
    Box(
        modifier
            .clip(RoundedCornerShape(36.dp))
            .background(glass)
            .pointerInput(Unit) { detectTapGestures(onTap = { send(Key.OK) }) }
            .pointerInput(step) {
                var ax = 0f
                var ay = 0f
                detectDragGestures(
                    onDragStart = { ax = 0f; ay = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        ax += drag.x
                        ay += drag.y
                        while (kotlin.math.abs(ax) >= step || kotlin.math.abs(ay) >= step) {
                            if (kotlin.math.abs(ax) >= kotlin.math.abs(ay)) {
                                if (ax > 0) { send(Key.RIGHT); ax -= step } else { send(Key.LEFT); ax += step }
                            } else {
                                if (ay > 0) { send(Key.DOWN); ay -= step } else { send(Key.UP); ay += step }
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("Swipe to move  ·  tap to select", color = Color.White.copy(alpha = 0.3f), fontSize = 18.sp)
    }
}
