package com.clipsaver.app

import android.content.Context
import android.webkit.CookieManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** جلسة تسجيل الدخول (كوكيز) لإنستا وفيسبوك، تُستخدم للقصص والمقاطع التي تطلب حساباً. */
object SocialAuth {

    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    // noBackupFilesDir حتى لا تنرفع الجلسة مع النسخ الاحتياطي
    private fun file(app: Context, domain: String) = File(app.noBackupFilesDir, "cookies_$domain.txt")

    private fun domainOf(url: String): String? {
        val host = runCatching { URL(url).host.lowercase() }.getOrNull() ?: return null
        return listOf("instagram.com", "facebook.com", "fb.watch")
            .firstOrNull { host == it || host.endsWith(".$it") }
            ?.let { if (it == "fb.watch") "facebook.com" else it }
    }

    /** يحفظ كوكيز المتصفح الداخلي بصيغة Netscape التي يفهمها yt-dlp. */
    fun save(app: Context, domain: String): Boolean {
        val raw = CookieManager.getInstance().getCookie("https://www.$domain") ?: return false
        val marker = if (domain == "instagram.com") "sessionid=" else "c_user="
        if (marker !in raw) return false

        val lines = raw.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) return@mapNotNull null
            val name = part.substring(0, i).trim()
            val value = part.substring(i + 1).trim()
            ".$domain\tTRUE\t/\tTRUE\t2147483647\t$name\t$value"
        }
        file(app, domain).writeText("# Netscape HTTP Cookie File\n" + lines.joinToString("\n") + "\n")
        return true
    }

    fun cookieFile(app: Context, url: String): File? =
        domainOf(url)?.let { file(app, it) }?.takeIf { it.exists() }

    /**
     * yt-dlp ما يدعم قصص فيسبوك، فنستخرج رابط الفيديو المباشر من صفحة القصة (تجريبي).
     * أي رابط آخر يرجع كما هو.
     */
    fun resolve(app: Context, url: String): String {
        if (domainOf(url) != "facebook.com" || "/stories/" !in url) return url
        if (cookieFile(app, url) == null) error("login required: سجّل دخول فيسبوك أولاً")
        val cookies = CookieManager.getInstance().getCookie("https://www.facebook.com").orEmpty()

        val conn = URL(url).openConnection() as HttpURLConnection
        val html = try {
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Cookie", cookies)
            conn.setRequestProperty("Accept", "text/html")
            conn.setRequestProperty("Sec-Fetch-Mode", "navigate")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }

        val keys = listOf("browser_native_hd_url", "playable_url_quality_hd", "browser_native_sd_url", "playable_url")
        for (key in keys) {
            val found = Regex("\"$key\":\"(https:[^\"]+)\"").find(html)?.groupValues?.get(1)
            if (found != null) return found.replace("\\/", "/").replace("\\u0025", "%")
        }
        error("ما لكيت فيديو بهاي القصة (ممكن تكون صورة أو منتهية)")
    }
}
