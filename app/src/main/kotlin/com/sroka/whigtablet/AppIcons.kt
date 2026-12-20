package com.sroka.whigtablet

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Fetches the official app icons from Apple's public App Store listing, once, then keeps them. */
object AppIcons {
    private val memory = mutableMapOf<String, ImageBitmap>()

    private fun download(address: String): ByteArray {
        val conn = URL(address).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun load(context: Context, app: StreamingApp): ImageBitmap? {
        memory[app.storeId]?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "icon_${app.storeId}.png")
            var bytes: ByteArray? = if (file.exists()) file.readBytes() else null
            if (bytes == null) {
                bytes = try {
                    val listing = JSONObject(
                        String(download(
                            // A numeric id is an App Store id; anything else is a bundle id.
                            if (app.storeId.all { it.isDigit() })
                                "https://itunes.apple.com/lookup?id=${app.storeId}&country=us"
                            else "https://itunes.apple.com/lookup?bundleId=${app.storeId}&country=us",
                        )),
                    )
                    val art = listing.getJSONArray("results").getJSONObject(0).getString("artworkUrl512")
                    download(art).also { file.writeBytes(it) }
                } catch (e: Exception) {
                    null
                }
            }
            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                ?.also { memory[app.storeId] = it }
        }
    }
}
