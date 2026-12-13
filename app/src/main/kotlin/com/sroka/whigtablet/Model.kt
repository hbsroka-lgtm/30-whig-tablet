package com.sroka.whigtablet

// Edit this file to add or rename TVs. Entity IDs come from Home Assistant.

enum class TVKind { SAMSUNG, APPLE_TV, LG, ANDROID_TV }

enum class Key {
    UP, DOWN, LEFT, RIGHT, OK, BACK, HOME, MENU,
    VOLUME_UP, VOLUME_DOWN, MUTE, PLAY_PAUSE, REWIND, FORWARD
}

data class TVDevice(
    val label: String,
    val kind: TVKind,
    val player: String,
    val remote: String? = null,
    val macs: List<String> = emptyList(),
)

data class Room(val name: String, val devices: List<TVDevice>, val speaker: String? = null)

data class StreamingApp(
    val name: String,
    val appleSource: String,
    val samsungId: String?,
    val color: Long,
    val storeId: String,
) {
    companion object {
        val all = listOf(
            StreamingApp("Netflix", "Netflix", "3201907018807", 0xFFE50914, "com.netflix.Netflix"),
            StreamingApp("YouTube", "YouTube", "111299001912", 0xFFCC0000, "com.google.ios.youtube"),
            StreamingApp("YouTube TV", "YouTube TV", "3201707014489", 0xFF8E1B2E, "com.google.ios.youtubeunplugged"),
            StreamingApp("Prime Video", "Prime Video", "3201910019365", 0xFF1073B5, "com.amazon.aiv.AIVApp"),
            StreamingApp("Disney+", "Disney+", "3201901017640", 0xFF113CCF, "com.disney.disneyplus"),
            StreamingApp("Hulu", "Hulu", "3201601007625", 0xFF14804A, "com.hulu.plus"),
            StreamingApp("HBO Max", "HBO Max", "3202301029760", 0xFF4B1FA8, "com.wbd.stream"),
            StreamingApp("Peacock", "Peacock", "3202006020991", 0xFF3A3A3C, "com.peacocktv.peacock"),
            StreamingApp("Paramount+", "Paramount+", "3201710014981", 0xFF0052CC, "com.cbsvideo.app"),
            StreamingApp("Apple TV", "TV", "3201807016597", 0xFF2C2C2E, "com.apple.tv"),
            StreamingApp("ESPN", "ESPN", null, 0xFFA30D12, "com.espn.ScoreCenter"),
            StreamingApp("Gotham Sports", "Gotham Sports", null, 0xFF0B1F4A, "com.gothamsports.gotham"),
            StreamingApp("FOX Sports", "FOX Sports", "3201911019625", 0xFF003DA5, "com.foxsports.android"),
            StreamingApp("Spotify", "Spotify", "3201606009684", 0xFF1DB954, "com.spotify.client"),
            StreamingApp("Plex", "Plex", "3201512006963", 0xFF8A6100, "com.plexapp.plex"),
        )

        fun available(kind: TVKind): List<StreamingApp> = when (kind) {
            TVKind.APPLE_TV -> all
            TVKind.SAMSUNG -> all.filter { it.samsungId != null }
            else -> emptyList()
        }
    }
}

val rooms = listOf(
    Room(
        "Living Room",
        listOf(
            TVDevice(
                "Apple TV", TVKind.APPLE_TV,
                "media_player.living_room_2_living_room_2",
                remote = "remote.living_room_2_living_room_2",
            ),
            TVDevice(
                "Frame TV", TVKind.SAMSUNG,
                "media_player.living_room_frame_tv",
                remote = "remote.living_room_frame_tv",
                macs = listOf("68:72:c3:52:49:53", "64:e7:d8:6d:c7:e8"),
            ),
        ),
        speaker = "media_player.living_room",
    ),
)
