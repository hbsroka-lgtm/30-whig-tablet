package com.sroka.whigtablet

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Checks the newest GitHub build and hands it to Android's installer. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/hbsroka-lgtm/30-whig-tablet/releases/latest"

    class Found(val build: Int, val url: String, val newer: Boolean)

    fun installed(context: Context): Int =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()

    private fun open(address: String): HttpURLConnection {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 20000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        return c
    }

    suspend fun check(context: Context): Found? = withContext(Dispatchers.IO) {
        try {
            val c = open(LATEST)
            val json = JSONObject(c.inputStream.use { String(it.readBytes()) })
            c.disconnect()
            val build = json.getString("tag_name").removePrefix("build-").toInt()
            val assets = json.getJSONArray("assets")
            var url: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
            }
            url?.let { Found(build, it, build > installed(context)) }
        } catch (e: Exception) {
            null
        }
    }

    /** Downloads and opens the installer. Returns a short message for the screen. */
    suspend fun install(context: Context, found: Found): String {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return "Allow installs for this app, then tap Update again"
        }
        val file = withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "update").also { it.mkdirs() }
                val out = File(dir, "WhigTablet.apk")
                val c = open(found.url)
                c.instanceFollowRedirects = true
                c.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
                c.disconnect()
                out
            } catch (e: Exception) {
                null
            }
        } ?: return "Download failed. Check Wi-Fi and try again"
        val uri = FileProvider.getUriForFile(context, "com.sroka.whigtablet.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return "Tap Install on the next screen"
    }
}
