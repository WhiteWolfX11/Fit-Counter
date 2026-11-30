package com.fitcounter.data

import com.fitcounter.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Sprawdza, czy w GitHub Releases (publiczne repo) jest nowsza wersja APK. */
object UpdateChecker {
    private const val REPO = "WhiteWolfX11/Fit-Counter"

    data class Update(val versionCode: Int, val apkUrl: String, val pageUrl: String, val channel: String)

    suspend fun check(includePreview: Boolean): Update? = withContext(Dispatchers.IO) {
        val tags = if (includePreview) listOf("latest", "preview") else listOf("latest")
        tags.mapNotNull { tag -> runCatching { fetch(tag) }.getOrNull() }
            .filter { it.versionCode > BuildConfig.VERSION_CODE }
            .maxByOrNull { it.versionCode }
    }

    private fun fetch(tag: String): Update? {
        val conn = URL("https://api.github.com/repos/$REPO/releases/tags/$tag").openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (conn.responseCode != 200) return null
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val code = Regex("versionCode=(\\d+)").find(json.optString("body"))?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val assets = json.optJSONArray("assets") ?: return null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) apk = a.optString("browser_download_url")
            }
            return Update(code, apk ?: return null, json.optString("html_url"), tag)
        } finally {
            conn.disconnect()
        }
    }
}
