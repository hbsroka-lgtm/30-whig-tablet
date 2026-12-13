package com.sroka.whigtablet

/**
 * Built-in YouTube TV channel map: channel name to the id in a
 * youtubetv://watch/<id> deep link.
 *
 * Most ids were verified Dec 13, 2026 by playing each channel on Heath's
 * own YouTube TV account. Local broadcast channels (CBS 2, NBC 4, FOX 5,
 * ABC 7, PIX 11, THIRTEEN, My9) are not baked in yet.
 * Paste a link for them once in the assistant dialog under Channel links
 * and it is remembered as an override. YES, SNY and MSG are not in his
 * lineup. YouTube can rotate an id; a pasted override always wins.
 */
object Channels {
    val builtIn: Map<String, String> = mapOf(
        // Verified Dec 13, 2026 from Heath's own YouTube TV account.
        "TBS" to "fafeZApji0Y",
        "TNT" to "kAmuQECdZWY",
        "ESPN" to "Ss3IZh2dQ2Y",
        "ESPN2" to "-4oogRppJZU",
        "ESPNU" to "p0TOraK6Img",
        "ESPNEWS" to "hbYvuCKXj0Y",
        "SEC NETWORK" to "iuDz6UdSjMo",
        "FS1" to "My8M2t67Dqw",
        "FS2" to "529aYXvUF_M",
        "NBC SPORTS NETWORK" to "oHFh9vgZlXY",
        "NBA TV" to "_KC2A5kGvLU",
        "NFL NETWORK" to "kxXL6iseurc",
        "NFL REDZONE" to "SAUc2Q05UkE",
        "BTN" to "RtbXAh7Ll8E",
        "CBS SPORTS NETWORK" to "fGRTFzKDNAc",
        "GOLF CHANNEL" to "H4XVDtG277M",
        "TENNIS CHANNEL" to "m3Ak6muLQmQ",
        "BEIN SPORTS" to "qww2rvQojCE",
        "CNN" to "AW9-z6zluec",
        "FOX NEWS" to "d0I6zx9zBg4",
        "MS NOW" to "VlWoYVR-sj0",
        "MSNBC" to "VlWoYVR-sj0",
        "FX" to "lIMxx5Tp6mc",
        "USA" to "Ki3e0YUTNyM",
        "BRAVO" to "pzPmMCZ5dHA",
        "TLC" to "VKILIRITCkw",
        "HGTV" to "LFH_EQBC3yY",
        "ID" to "X20fuHIwGTA",
        "HBO EAST" to "e0E52hqqSrU",
        "COMET TV" to "O9yDcudeY_g",
        // From public lists, not yet verified on his account.
        "ABC" to "vQPizFnl33s",
        "TRUTV" to "x2IdxPvLNC0",
        "CNBC" to "cw87fKrpKUc",
        "FOX BUSINESS" to "dfo8tRrx8Yc",
        "NEWSNATION" to "rSrSw8F49RM",
        "THE WEATHER CHANNEL" to "3vNRVCyUanU",
        "FXX" to "hvecVlnuToc",
        "PARAMOUNT NETWORK" to "szy2hZPK3b8",
        "FOOD NETWORK" to "yfmTgboH4Cw",
    )

    /** Other ways people say the channel name. */
    private val aliases: Map<String, String> = mapOf(
        "FOX SPORTS 1" to "FS1",
        "FOX SPORTS 2" to "FS2",
        "ESPN 2" to "ESPN2",
        "ESPN NEWS" to "ESPNEWS",
        "ESPN U" to "ESPNU",
        "NFL" to "NFL NETWORK",
        "REDZONE" to "NFL REDZONE",
        "NFL RED ZONE" to "NFL REDZONE",
        "GOLF" to "GOLF CHANNEL",
        "WEATHER CHANNEL" to "THE WEATHER CHANNEL",
        "FOX NEWS CHANNEL" to "FOX NEWS",
        "PARAMOUNT" to "PARAMOUNT NETWORK",
        "BIG TEN NETWORK" to "BTN",
        "CBS SPORTS" to "CBS SPORTS NETWORK",
        "NBC SPORTS" to "NBC SPORTS NETWORK",
        "BEIN" to "BEIN SPORTS",
        "HBO" to "HBO EAST",
        "COMET" to "COMET TV",
        "INVESTIGATION DISCOVERY" to "ID",
    )

    fun normalize(name: String): String {
        val clean = name.trim().uppercase().replace(Regex("\\s+"), " ")
        return aliases[clean] ?: clean
    }

    /** Every channel name the assistant may pick, built-in plus pasted overrides. */
    fun knownNames(overrides: Map<String, String>): List<String> =
        (builtIn.keys + overrides.keys.map { normalize(it) }).distinct().sorted()

    /** Deep link id for a channel, or null when it needs a pasted link first. */
    fun idFor(name: String?, overrides: Map<String, String>): String? {
        if (name == null) return null
        val key = normalize(name)
        // A blank or malformed pasted override must never shadow the
        // built-in id. Real watch ids are 11 characters.
        val pasted = overrides.entries.firstOrNull { normalize(it.key) == key }?.value
            ?.trim()?.takeIf { it.length >= 8 }
        return pasted ?: builtIn[key]
    }

    fun deepLink(name: String?, overrides: Map<String, String>): String? =
        idFor(name, overrides)?.let { "youtubetv://watch/$it" }
}
