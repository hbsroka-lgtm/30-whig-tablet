package com.sroka.whigtablet

/**
 * Built-in YouTube TV channel map: channel name to the id in a
 * youtubetv://watch/<id> deep link.
 *
 * National cable channels have one id everywhere. Local broadcast channels
 * (FOX, CBS, NBC) and regional sports networks (YES, SNY, MSG, News 12)
 * have a different id in every market, and NFL RedZone ids are not public,
 * so those are not baked in. Paste a link for them once in the assistant
 * dialog under Channel links and it is remembered as an override.
 *
 * Ids verified Dec 2026 from public ADBTuner channel lists shared on the
 * Channels DVR community forum and the Home Assistant community forum.
 * YouTube can rotate an id; a pasted override always wins over this map.
 */
object Channels {
    val builtIn: Map<String, String> = mapOf(
        "ABC" to "vQPizFnl33s",
        "ESPN" to "ferg3lVdMOg",
        "ESPN2" to "qHoTWZ9M9gw",
        "ESPNEWS" to "ReMgHDtmz_w",
        "ESPNU" to "6x-T96Q-5eY",
        "FS1" to "_2ONrjDR7S8",
        "FS2" to "Cf2Bf4xPJlc",
        "NFL NETWORK" to "mZX1lF9YFSU",
        "NBA TV" to "ykTstVbuNpg",
        "SEC NETWORK" to "LU-XElpC4Zo",
        "GOLF CHANNEL" to "ll39j_Jw-yM",
        "TBS" to "vv_r1X6N3sc",
        "TNT" to "lVQYDh9weHg",
        "TRUTV" to "x2IdxPvLNC0",
        "USA" to "ZgiS2N0QkbU",
        "CNN" to "TJSwwtXbvLw",
        "CNBC" to "cw87fKrpKUc",
        "MSNBC" to "q6bWEVqhP8o",
        "FOX NEWS" to "SBwjcDPe99c",
        "FOX BUSINESS" to "dfo8tRrx8Yc",
        "NEWSNATION" to "rSrSw8F49RM",
        "THE WEATHER CHANNEL" to "3vNRVCyUanU",
        "FX" to "rQHdCIn6MnA",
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
        "YES" to "YES NETWORK",
        "MSG NETWORK" to "MSG",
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
        val pasted = overrides.entries.firstOrNull { normalize(it.key) == key }?.value
        return pasted ?: builtIn[key]
    }

    fun deepLink(name: String?, overrides: Map<String, String>): String? =
        idFor(name, overrides)?.let { "youtubetv://watch/$it" }
}
