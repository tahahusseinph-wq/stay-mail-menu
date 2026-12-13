package com.meel.kiosk

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Full-screen menu kiosk. Keeps the screen on, hides the system bars,
 * stays on the menu site only, and exits after five quick taps in the
 * top-left corner followed by the exit PIN.
 */
class MainActivity : Activity() {

    private val menuUrl = "https://stay-mail.com/"
    private val retryMs = 15_000L
    private val refreshMs = 30 * 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("kiosk", Context.MODE_PRIVATE) }
    private lateinit var web: WebView
    private lateinit var offline: TextView

    private var taps = 0
    private var firstTapAt = 0L

    private val retry = Runnable { web.loadUrl(menuUrl) }
    private val periodicRefresh = object : Runnable {
        override fun run() {
            web.reload()
            handler.postDelayed(this, refreshMs)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#F7F1E6"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            webViewClient = object : WebViewClient() {
                // Only the menu site may load; any other link is blocked.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val host = request.url.host.orEmpty()
                    return !(host == "stay-mail.com" || host.endsWith(".stay-mail.com"))
                }

                override fun onPageFinished(view: WebView, url: String) {
                    offline.visibility = View.GONE
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showOffline()
                }
            }
        }

        offline = TextView(this).apply {
            text = "ما في اتصال بالإنترنت. نحاول مرة ثانية..."
            setTextColor(Color.parseColor("#2B2118"))
            setBackgroundColor(Color.parseColor("#EFE5D3"))
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
        }

        val corner = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.TOP or Gravity.START)
            setOnClickListener { onCornerTap() }
        }

        setContentView(
            FrameLayout(this).apply {
                addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                addView(offline, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                addView(corner)
            },
        )

        web.loadUrl(menuUrl)
        handler.postDelayed(periodicRefresh, refreshMs)
        // Pins the app so Home and Recents do not leave it. Android asks once to confirm.
        try {
            startLockTask()
        } catch (_: Exception) {
        }
        if (prefs.getString("pin", null) == null) askPin()
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.destroy()
        super.onDestroy()
    }

    private fun showOffline() {
        offline.visibility = View.VISIBLE
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, retryMs)
    }

    private fun onCornerTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - firstTapAt > 3_000L) {
            firstTapAt = now
            taps = 0
        }
        taps++
        if (taps >= 5) {
            taps = 0
            askPin()
        }
    }

    private fun askPin() {
        val saved = prefs.getString("pin", null)
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = if (saved == null) "حدد رمز من 4 أرقام أو أكثر" else "رمز الخروج"
        }
        AlertDialog.Builder(this)
            .setTitle(if (saved == null) "رمز الخروج (أول مرة)" else "الخروج من المنيو")
            .setView(input)
            .setCancelable(saved != null)
            .setPositiveButton("تأكيد") { _, _ ->
                val value = input.text.toString()
                when {
                    saved == null && value.length >= 4 -> {
                        prefs.edit().putString("pin", value).apply()
                        Toast.makeText(this, "تم حفظ الرمز", Toast.LENGTH_SHORT).show()
                    }
                    saved == null -> askPin()
                    value == saved -> exitKiosk()
                    else -> Toast.makeText(this, "الرمز غلط", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun exitKiosk() {
        try {
            stopLockTask()
        } catch (_: Exception) {
        }
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
