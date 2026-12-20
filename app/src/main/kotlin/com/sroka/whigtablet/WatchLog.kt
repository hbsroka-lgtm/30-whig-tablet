package com.sroka.whigtablet

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** One show or channel the house actually watched, kept only on this tablet. */
data class WatchEntry(
    val title: String,
    val app: String,
    val channel: String?,
    val room: String?,
    val lastWatched: Long,
    val count: Int,
) {
    val key: String get() = title.lowercase() + "|" + app.lowercase()
}

/** Continue Watching log: local only, deduped by title plus app, newest first. */
object WatchLog {
    private const val PREF = "watch_log"
    private const val MAX = 50

    /** Apps that only show live TV. Nothing from them is worth "continuing". */
    private val liveApps = setOf("youtube tv", "espn", "fox sports", "gotham sports")

    /** Live TV (a channel, or an app that is all live) never goes in Continue Watching. */
    fun isLive(app: String, channel: String?): Boolean =
        channel != null || app.trim().lowercase() in liveApps

    fun load(prefs: SharedPreferences): List<WatchEntry> = try {
        val arr = JSONArray(prefs.getString(PREF, "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            WatchEntry(
                title = o.optString("title"),
                app = o.optString("app"),
                channel = o.optString("channel").ifBlank { null },
                room = o.optString("room").ifBlank { null },
                lastWatched = o.optLong("last"),
                count = o.optInt("count", 1),
            ).takeIf { it.title.isNotBlank() && it.app.isNotBlank() && !isLive(it.app, it.channel) }
        }.sortedByDescending { it.lastWatched }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(prefs: SharedPreferences, entries: List<WatchEntry>) {
        val arr = JSONArray()
        entries.take(MAX).forEach { e ->
            arr.put(
                JSONObject()
                    .put("title", e.title)
                    .put("app", e.app)
                    .put("channel", e.channel ?: "")
                    .put("room", e.room ?: "")
                    .put("last", e.lastWatched)
                    .put("count", e.count)
            )
        }
        prefs.edit().putString(PREF, arr.toString()).apply()
    }

    /** Records a viewing, merging with any existing entry for the same title and app. */
    fun record(prefs: SharedPreferences, entry: WatchEntry): List<WatchEntry> {
        val existing = load(prefs)
        val prior = existing.firstOrNull { it.key == entry.key }
        val merged = entry.copy(count = (prior?.count ?: 0) + 1)
        val next = (listOf(merged) + existing.filter { it.key != entry.key })
            .sortedByDescending { it.lastWatched }
            .take(MAX)
        save(prefs, next)
        return next
    }

    fun remove(prefs: SharedPreferences, entry: WatchEntry): List<WatchEntry> {
        val next = load(prefs).filter { it.key != entry.key }
        save(prefs, next)
        return next
    }

    fun relativeLabel(lastWatched: Long, now: Long = System.currentTimeMillis()): String {
        val mins = (now - lastWatched) / 60_000
        return when {
            mins < 2 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 60 * 6 -> "${mins / 60} hr ago"
            mins < 60 * 24 -> "today"
            mins < 60 * 48 -> "last night"
            else -> "${mins / (60 * 24)} days ago"
        }
    }
}
