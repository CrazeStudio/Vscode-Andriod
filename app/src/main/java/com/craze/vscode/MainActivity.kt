package com.craze.vscode

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val bg = Color.parseColor("#1e1e1e")
    private val card = Color.parseColor("#252526")
    private val blue = Color.parseColor("#007ACC")
    private val green = Color.parseColor("#89D185")
    private val red = Color.parseColor("#F48771")

    private lateinit var web: WebView
    private lateinit var holder: FrameLayout
    private lateinit var panel: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var stepText: TextView
    private lateinit var percentText: TextView
    private lateinit var bar: ProgressBar
    private lateinit var logScroll: ScrollView
    private lateinit var logView: TextView
    private lateinit var retry: Button
    private val pageUrl = "http://127.0.0.1:${Installer.PORT}/phone.html"
    private var cur = 0f
    private var stageMax = 0f
    private var logLines = 0
    private var bootStarted = false

    private fun prefs() = getSharedPreferences("s", Context.MODE_PRIVATE)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun chip(value: String, label: String, valueColor: Int = Color.WHITE): LinearLayout {
        val v = TextView(this).apply {
            text = value
            setTextColor(valueColor)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val l = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#888888"))
            textSize = 11f
            gravity = Gravity.CENTER
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card, 10)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            addView(v)
            addView(l)
        }
    }

    /** Exposed to phone.html as window.Android */
    inner class Bridge {
        @JavascriptInterface fun getDensity(): Float = resources.displayMetrics.density
        @JavascriptInterface fun getW(): Int = if (web.width > 0) web.width else resources.displayMetrics.widthPixels
        @JavascriptInterface fun getUi(): Float = prefs().getFloat("ui", 0.8f)
        @JavascriptInterface fun getQ(): Float = prefs().getFloat("q", 1.0f)
        @JavascriptInterface fun getScaleFactor(): Float = getUi() * getDensity() * getQ()
        @JavascriptInterface fun setUi(v: String) {
            prefs().edit().putFloat("ui", (v.toFloatOrNull() ?: 0.8f).coerceIn(0.4f, 2.0f)).apply()
            restart()
        }
        @JavascriptInterface fun setQ(v: String) {
            prefs().edit().putFloat("q", (v.toFloatOrNull() ?: 1.0f).coerceIn(0.4f, 1.0f)).apply()
            restart()
        }
        @JavascriptInterface fun getClipboard(): String {
            var s = ""
            val latch = CountDownLatch(1)
            runOnUiThread {
                try {
                    val cm = getSystemService(ClipboardManager::class.java)
                    s = cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString() ?: ""
                } catch (e: Exception) { }
                latch.countDown()
            }
            latch.await(1, TimeUnit.SECONDS)
            return s
        }
        @JavascriptInterface fun setClipboard(t: String) {
            runOnUiThread {
                try {
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("vscode", t))
                } catch (e: Exception) { }
            }
        }
        @JavascriptInterface fun restart() = this@MainActivity.restart()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }

        web = WebView(this).apply {
            visibility = View.INVISIBLE
            setBackgroundColor(bg)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = false
            settings.setSupportZoom(false)
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(), "Android")
        }

        // ---- setup screen ----
        val badge = TextView(this).apply {
            text = "</>"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(blue, 18)
        }
        val title = TextView(this).apply {
            text = "CrazeStudio Codium"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(badge, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        }
        stepText = TextView(this).apply {
            text = "Preparing..."
            setTextColor(Color.parseColor("#CCCCCC"))
            textSize = 15f
            gravity = Gravity.CENTER
        }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            progressTintList = ColorStateList.valueOf(blue)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#3C3C3C"))
        }
        percentText = TextView(this).apply {
            text = "0%"
            setTextColor(Color.parseColor("#888888"))
            textSize = 12f
            gravity = Gravity.END
        }

        // requirements: time, download size, storage needed, free space on this phone
        val freeGb = filesDir.usableSpace / 1_000_000_000.0
        val enough = freeGb >= 2.5
        val chips = listOf(
            chip("~15 min", "Time"),
            chip("~450 MB", "Download"),
            chip("~2 GB", "Storage"),
            chip(String.format(Locale.US, "%.1f GB", freeGb), "Free now", if (enough) green else red)
        )
        val infoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chips.forEachIndexed { i, c ->
            infoRow.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i < chips.size - 1) marginEnd = dp(6)
            })
        }

        logView = TextView(this).apply {
            setTextColor(Color.parseColor("#9DA5B4"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            if (!enough) {
                text = "Low storage: about 2.5 GB free is recommended, you have " +
                    String.format(Locale.US, "%.1f", freeGb) + " GB.\n"
            }
        }
        logScroll = ScrollView(this).apply {
            background = rounded(card, 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(logView)
        }
        retry = Button(this).apply {
            text = "Retry"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(blue, 10)
            visibility = View.GONE
            setOnClickListener {
                visibility = View.GONE
                logView.text = ""
                this@MainActivity.logLines = 0
                stepText.setTextColor(Color.parseColor("#CCCCCC"))
                Thread { boot() }.start()
            }
        }
        val footer = TextView(this).apply {
            text = "One-time setup. Use Wi-Fi and keep the app open. Figures are estimates."
            setTextColor(Color.parseColor("#777777"))
            textSize = 11f
            gravity = Gravity.CENTER
        }

        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(16))
            addView(header, LinearLayout.LayoutParams(match, wrap))
            addView(stepText, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })
            addView(bar, LinearLayout.LayoutParams(match, dp(8)).apply { topMargin = dp(14) })
            addView(percentText, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })
            addView(infoRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })
            addView(logScroll, LinearLayout.LayoutParams(match, 0, 1f).apply { topMargin = dp(12) })
            addView(retry, LinearLayout.LayoutParams(match, dp(46)).apply { topMargin = dp(12) })
            addView(footer, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(10) })
        }
        holder = FrameLayout(this)
        holder.addView(panel, FrameLayout.LayoutParams(match, match, Gravity.CENTER_HORIZONTAL))

        root.addView(web)
        root.addView(holder, FrameLayout.LayoutParams(match, match))
        setContentView(root)
        immersive()
        fit()
        hookKeyboard(root)

        val storagePermissions = arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        if (storagePermissions.any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            requestPermissions(storagePermissions, 1)
        } else {
            startBootOnce()
        }
    }

    private fun startBootOnce() {
        if (bootStarted) return
        bootStarted = true
        Thread { boot() }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 1) return
        val hasRead = checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasWrite = checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasRead || !hasWrite) {
            log("Storage permission denied; shared phone files may not be accessible at /sdcard. Enable storage access in Android app settings to open projects there.")
        }
        startBootOnce()
    }

    /** Lifts the editor above the soft keyboard while the app is immersive. */
    private fun hookKeyboard(root: FrameLayout) {
        val decor = window.decorView
        decor.viewTreeObserver.addOnGlobalLayoutListener {
            val r = Rect()
            decor.getWindowVisibleDisplayFrame(r)
            val h = decor.height
            val kb = (h - r.bottom).coerceAtLeast(0)
            val pad = if (web.visibility == View.VISIBLE && kb > h * 0.15) kb else 0
            if (root.paddingBottom != pad) root.setPadding(0, 0, 0, pad)
        }
    }

    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    /** Keeps the setup card readable on tablets and hides the logo block in landscape. */
    private fun fit() {
        val dm = resources.displayMetrics
        val lp = panel.layoutParams as FrameLayout.LayoutParams
        lp.width = minOf(dm.widthPixels, dp(560))
        lp.gravity = Gravity.CENTER_HORIZONTAL
        panel.layoutParams = lp
        header.visibility = if (dm.widthPixels > dm.heightPixels) View.GONE else View.VISIBLE
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        fit()
        // re-fit the pixel-perfect viewport after rotation
        web.postDelayed({ web.evaluateJavascript("window.applyViewport && window.applyViewport()", null) }, 400)
    }

    private fun setPct(p: Float) {
        bar.progress = (p * 10).toInt()
        percentText.text = "${p.toInt()}%"
    }

    private fun stage(text: String, from: Float, to: Float) {
        cur = from
        stageMax = to
        runOnUiThread { stepText.text = text; setPct(from) }
    }

    private fun log(s: String) {
        when {
            s.startsWith("Downloading Ubuntu") -> stage("Downloading Ubuntu system", 1f, 25f)
            s.startsWith("Extracting") -> stage("Unpacking system files", 26f, 32f)
            s.startsWith("First-time setup") -> stage("Preparing installer", 33f, 35f)
            s.startsWith("== apt update") -> stage("Updating package lists", 36f, 44f)
            s.startsWith("== base packages") -> stage("Installing desktop components", 45f, 74f)
            s.startsWith("== VSCodium") -> stage("Installing VSCodium", 75f, 94f)
            s.startsWith("== setup complete") -> stage("Starting VSCodium", 96f, 99f)
        }
        val t = s.trim()
        val dl = if (t.endsWith("%")) t.dropLast(1).toIntOrNull() else null
        val codiumDl = Regex("^VSCodium download: (\\d+)%$").matchEntire(t)?.groupValues?.get(1)?.toIntOrNull()
        runOnUiThread {
            if (codiumDl != null) {
                cur = 75f + codiumDl * 0.19f
                setPct(cur)
            } else if (dl != null) {
                setPct(1f + dl * 0.24f)
                return@runOnUiThread
            }
            if (cur < stageMax) { cur += 0.05f; setPct(cur) }
            logView.append(s + "\n")
            if (++logLines > 300) {
                logView.text = logView.text.toString().lines().takeLast(200).joinToString("\n")
                logLines = 200
            }
            logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun showError(msg: String) = runOnUiThread {
        stepText.text = "Setup stopped"
        stepText.setTextColor(red)
        logView.append(msg + "\n")
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
        retry.visibility = View.VISIBLE
    }

    private fun boot() {
        try {
            Installer.prepare(this) { log(it) }
            if (!Installer.ready(this)) runSetup()
            startServer()
            waitServer()
        } catch (e: Exception) {
            showError("ERROR: ${e.message}")
        }
    }

    private fun runSetup() {
        log("First-time setup: installing VSCodium (10-20 min, needs internet)...")
        val p = Proot.builder(this, "/opt/setup.sh").start()
        p.inputStream.bufferedReader().forEachLine { log(it) }
        val rc = p.waitFor()
        check(rc == 0 && Installer.ready(this)) {
            "Setup did not finish (exit $rc). Review the setup log above, then tap Retry."
        }
    }

    private fun startServer() {
        startForegroundService(Intent(this, VsCodeService::class.java))
    }

    private fun isUp(): Boolean = try {
        val c = URL(pageUrl).openConnection() as HttpURLConnection
        c.connectTimeout = 500
        c.readTimeout = 500
        c.responseCode == 200
    } catch (e: Exception) { false }

    private fun waitServer() {
        stage("Starting VSCodium", 96f, 99f)
        repeat(180) {
            if (isUp()) {
                runOnUiThread {
                    setPct(100f)
                    holder.visibility = View.GONE
                    web.visibility = View.VISIBLE
                    immersive()
                    web.loadUrl(pageUrl)
                }
                return
            }
            Thread.sleep(1000)
        }
        showError("Server did not start. See files/server.log")
    }

    fun restart() {
        Thread {
            stopService(Intent(this, VsCodeService::class.java))
            Thread.sleep(2000)
            startServer()
            waitServer()
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }
}
