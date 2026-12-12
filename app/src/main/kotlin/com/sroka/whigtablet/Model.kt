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

data class StreamingApp(val name: String, val appleSource: String, val samsungId: String?, val color: Long) {
    companion object {
        val all = listOf(
            StreamingApp("Netflix", "Netflix", "3201907018807", 0xFFE50914),
            StreamingApp("YouTube", "YouTube", "111299001912", 0xFFCC0000),
            StreamingApp("YouTube TV", "YouTube TV", "3201707014489", 0xFF8E1B2E),
            StreamingApp("Prime Video", "Prime Video", "3201910019365", 0xFF1073B5),
            StreamingApp("Disney+", "Disney+", "3201901017640", 0xFF113CCF),
            StreamingApp("Hulu", "Hulu", "3201601007625", 0xFF14804A),
            StreamingApp("HBO Max", "HBO Max", "3202301029760", 0xFF4B1FA8),
            StreamingApp("Peacock", "Peacock", "3202006020991", 0xFF3A3A3C),
            StreamingApp("Paramount+", "Paramount+", "3201710014981", 0xFF0052CC),
            StreamingApp("Apple TV", "TV", "3201807016597", 0xFF2C2C2E),
            StreamingApp("ESPN", "ESPN", null, 0xFFA30D12),
            StreamingApp("Plex", "Plex", "3201512006963", 0xFF8A6100),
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
    Room(
        "Kitchen",
        listOf(
            TVDevice(
                "Frame TV", TVKind.SAMSUNG,
                "media_player.kitchen_frame_qn55ls03tafxza",
                remote = "remote.kitchen_frame_qn55ls03tafxza",
                macs = listOf("44:5c:e9:c9:15:30", "4c:c9:5e:b7:67:4c"),
            ),
        ),
    ),
    Room(
        "Master",
        listOf(
            TVDevice(
                "LG OLED", TVKind.LG,
                "media_player.lg_webos_tv_oled65c4pua_dusqljr",
                macs = listOf("f8:01:b4:99:e0:72", "14:7f:67:ac:1d:be"),
            ),
        ),
    ),
    Room(
        "Office",
        listOf(
            TVDevice(
                "Samsung", TVKind.SAMSUNG,
                "media_player.office_tv_un49nu8000",
                remote = "remote.office_tv_un49nu8000",
                macs = listOf("70:2a:d5:9d:61:1d"),
            ),
        ),
    ),
    Room(
        "Guest Room",
        listOf(
            TVDevice(
                "Samsung", TVKind.SAMSUNG,
                "media_player.guest_room_un55ku6300",
                remote = "remote.guest_room_un55ku6300",
                macs = listOf("40:16:3b:67:86:b1"),
            ),
        ),
    ),
    Room(
        "Master Bath",
        listOf(
            TVDevice(
                "Android TV", TVKind.ANDROID_TV,
                "media_player.master_bathroom_android_tv_192_168_0_43_master_bath",
            ),
        ),
    ),
)
