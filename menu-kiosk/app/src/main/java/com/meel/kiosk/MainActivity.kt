package com.meel.kiosk

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import java.net.HttpURLConnection
import java.net.URL
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

/**
 * Full-screen menu kiosk. Keeps the screen on, hides the system bars, stays on
 * the menu site, refreshes the menu when idle, shows the OBSCORN badge with a QR
 * code, and exits after five quick taps in the top-left corner plus the PIN.
 */
class MainActivity : Activity() {

    private val menuUrl = "https://stay-mail.com/"
    private val obscornUrl = "https://obscorn.com/"
    private val retryMs = 15_000L
    private val refreshMs = 5 * 60_000L
    private val idleBeforeRefreshMs = 30_000L
    private val checkMs = 30_000L
    private val idleBeforeCheckReloadMs = 10_000L
    private var knownStamp: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("kiosk", Context.MODE_PRIVATE) }
    private lateinit var web: WebView
    private lateinit var offline: TextView

    private var taps = 0
    private var firstTapAt = 0L
    private var lastTouchAt = 0L

    private val retry = Runnable { loadMenu() }

    /** Every 30 seconds: read the live page and reload the menu only when its data version changed. */
    private val checker = object : Runnable {
        override fun run() {
            Thread {
                val stamp = fetchLiveStamp()
                runOnUiThread {
                    if (stamp != null) {
                        val idle = SystemClock.elapsedRealtime() - lastTouchAt > idleBeforeCheckReloadMs
                        if (knownStamp == null) {
                            knownStamp = stamp
                        } else if (stamp != knownStamp && idle) {
                            knownStamp = stamp
                            loadMenu()
                        }
                    }
                }
            }.start()
            handler.postDelayed(this, checkMs)
        }
    }

    private val periodicRefresh = object : Runnable {
        override fun run() {
            // Reload only when nobody is touching the screen, so a customer is not interrupted.
            if (SystemClock.elapsedRealtime() - lastTouchAt > idleBeforeRefreshMs) loadMenu()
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

        web = object : WebView(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) lastTouchAt = SystemClock.elapsedRealtime()
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#F7F1E6"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val host = request.url.host.orEmpty()
                    if (host == "obscorn.com" || host.endsWith(".obscorn.com")) {
                        showObscornQr()
                        return true
                    }
                    // Only the menu site may load; any other link is blocked.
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

        val badge = ImageView(this).apply {
            setImageResource(R.drawable.obscorn_badge)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "OBSCORN"
            setOnClickListener { showObscornQr() }
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply {
                setMargins(dp(12), dp(12), dp(12), dp(12))
            }
        }

        val corner = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.TOP or Gravity.START)
            setOnClickListener { onCornerTap() }
        }

        setContentView(
            FrameLayout(this).apply {
                addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                addView(offline, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                addView(badge)
                addView(corner)
            },
        )

        loadMenu()
        handler.postDelayed(periodicRefresh, refreshMs)
        handler.postDelayed(checker, checkMs)

        // Pins the app so Home and Recents do not leave it. Android asks once to confirm.
        try {
            startLockTask()
        } catch (_: Exception) {
        }

        // First open: set the exit PIN once, then ask Android to keep the app running in the background.
        if (prefs.getString("pin", null) == null) {
            askPin { requestBatteryExemption() }
        } else {
            requestBatteryExemption()
        }
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.destroy()
        super.onDestroy()
    }

    /** Loads the menu with a time stamp so the browser does not serve an old index page. */
    private fun loadMenu() {
        web.loadUrl("$menuUrl?t=${System.currentTimeMillis()}")
    }

    /** Reads the live page and returns its data-pub.js version stamp, or null if it cannot be read. */
    private fun fetchLiveStamp(): String? {
        return try {
            val conn = URL("$menuUrl?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val html = reader.readText()
                Regex("""data-pub\.js\?v=([0-9A-Za-z]+)""").find(html)?.groupValues?.get(1)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showOffline() {
        offline.visibility = View.VISIBLE
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, retryMs)
    }

    private fun requestBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
            )
        } catch (_: Exception) {
        }
    }

    private fun showObscornQr() {
        val qr = ImageView(this).apply {
            setImageBitmap(qrBitmap(obscornUrl, 640))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        AlertDialog.Builder(this)
            .setTitle("OBSCORN")
            .setMessage("امسح الكود لزيارة الموقع")
            .setView(qr)
            .setPositiveButton("إغلاق", null)
            .show()
    }

    private fun qrBitmap(text: String, size: Int): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { i ->
            if (matrix.get(i % size, i / size)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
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
            if (prefs.getString("pin", null) == null) askPin() else askExitPin()
        }
    }

    /** First-time setup: choose the exit PIN. Runs once, then [onSaved]. */
    private fun askPin(onSaved: () -> Unit = {}) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "رمز من 4 أرقام أو أكثر"
        }
        AlertDialog.Builder(this)
            .setTitle("حدد رمز الخروج")
            .setMessage("هذا الرمز يُطلب فقط عند الخروج من المنيو")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("حفظ") { _, _ ->
                val value = input.text.toString()
                if (value.length >= 4) {
                    prefs.edit().putString("pin", value).apply()
                    Toast.makeText(this, "تم حفظ الرمز", Toast.LENGTH_SHORT).show()
                    onSaved()
                } else {
                    askPin(onSaved)
                }
            }
            .show()
    }

    private fun askExitPin() {
        val saved = prefs.getString("pin", null)
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "رمز الخروج"
        }
        AlertDialog.Builder(this)
            .setTitle("الخروج من المنيو")
            .setView(input)
            .setPositiveButton("تأكيد") { _, _ ->
                if (input.text.toString() == saved) exitKiosk()
                else Toast.makeText(this, "الرمز غلط", Toast.LENGTH_SHORT).show()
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
