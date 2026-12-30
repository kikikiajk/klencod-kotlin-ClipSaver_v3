package com.clipsaver.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity

/** متصفح داخلي لتسجيل الدخول. كلمة السر تنكتب بصفحة الموقع نفسه والتطبيق يحفظ الكوكيز فقط. */
class LoginActivity : ComponentActivity() {

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val domain = if (intent.getStringExtra(EXTRA_DOMAIN) == "facebook.com") "facebook.com" else "instagram.com"

        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            webViewClient = WebViewClient()
        }
        CookieManager.getInstance().setAcceptCookie(true)

        val done = Button(this).apply {
            text = "تم تسجيل الدخول — حفظ"
            setOnClickListener {
                val ok = SocialAuth.save(this@LoginActivity, domain)
                Toast.makeText(
                    this@LoginActivity,
                    if (ok) "انحفظت الجلسة" else "بعدك ما مسجل دخول",
                    Toast.LENGTH_SHORT
                ).show()
                if (ok) finish()
            }
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(done)
            addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        web.loadUrl("https://www.$domain/")
    }

    companion object {
        const val EXTRA_DOMAIN = "domain"
    }
}
