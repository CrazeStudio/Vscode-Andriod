package com.craze.vscode

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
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
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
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
    private val keyBg = Color.parseColor("#2B2B2D")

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
    private lateinit var keyBar: LinearLayout
    private val modBtn = HashMap<String, TextView>()
    private var sCtrl = false
    private var sAlt = false
    private var sShift = false
    private var keysVisible = true
    private var cur = 0f
    private var stageMax = 0f
    private var logLines = 0

    private fun prefs() = getSharedPreferences("s", Context.MODE_PRIVATE)
    private fun mode(): String = prefs().getString("mode", "web") ?: "web"
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private val pageUrl = "http://127.0.0.1:${Installer.PORT}/phone.html"
    private val webUrl = "http://127.0.0.1:${Installer.WEB_PORT}/"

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

    /** Exposed to phone.html (desktop mode) as window.Android */
    inner class Bridge {
        @JavascriptInterface fun getDensity(): Float = resources.displayMetrics.density
        @JavascriptInterface fun getW(): Int = if (web.width > 0) web.width else resources.displayMetrics.widthPixels
        @JavascriptInterface fun getUi(): Float = prefs().getFloat("ui", 0.8f)
        @JavascriptInterface fun getQ(): Float = prefs().getFloat("q", 0.75f)
        @JavascriptInterface fun getMode(): String = mode()
        @JavascriptInterface fun getScaleFactor(): Float = getUi() * getDensity() * getQ()
        @JavascriptInterface fun setUi(v: String) {
            prefs().edit().putFloat("ui", (v.toFloatOrNull() ?: 0.8f).coerceIn(0.4f, 2.0f)).apply()
            restart()
        }
        @JavascriptInterface fun setQ(v: String) {
            prefs().edit().putFloat("q", (v.toFloatOrNull() ?: 0.75f).coerceIn(0.4f, 1.0f)).apply()
            restart()
        }
        @JavascriptInterface fun setMode(v: String) {
            switchMode(v)
        }
        @JavascriptInterface fun showLog() {
            runOnUiThread { showServerLog() }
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
        @JavascriptInterface fun restart() {
            this@MainActivity.restart()
        }
    }

    // ---------- native key bar (fast web mode) ----------
    private fun kbtn(label: String, action: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#D8D8D8"))
        textSize = 13f
        gravity = Gravity.CENTER
        background = rounded(keyBg, 10)
        setPadding(dp(14), 0, dp(14), 0)
        minWidth = dp(44)
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.alpha = 0.6f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            false
        }
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
    }

    private fun modKey(name: String, label: String): TextView {
        val b = kbtn(label) {
            when (name) {
                "ctrl" -> sCtrl = !sCtrl
                "alt" -> sAlt = !sAlt
                else -> sShift = !sShift
            }
            refreshMods()
        }
        modBtn[name] = b
        return b
    }

    private fun refreshMods() {
        modBtn["ctrl"]?.background = rounded(if (sCtrl) blue else keyBg, 10)
        modBtn["alt"]?.background = rounded(if (sAlt) blue else keyBg, 10)
        modBtn["shift"]?.background = rounded(if (sShift) blue else keyBg, 10)
    }

    /** Sends a real key press (with optional modifiers) to the web page, like a hardware keyboard. */
    private fun sendKey(code: Int, ctrl: Boolean = sCtrl, alt: Boolean = sAlt, shift: Boolean = sShift) {
        web.requestFocus()
        var meta = 0
        val mods = ArrayList<Int>()
        if (ctrl) { meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON; mods.add(KeyEvent.KEYCODE_CTRL_LEFT) }
        if (alt) { meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON; mods.add(KeyEvent.KEYCODE_ALT_LEFT) }
        if (shift) { meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON; mods.add(KeyEvent.KEYCODE_SHIFT_LEFT) }
        val t = SystemClock.uptimeMillis()
        fun ev(action: Int, k: Int, m: Int) {
            web.dispatchKeyEvent(KeyEvent(t, SystemClock.uptimeMillis(), action, k, 0, m))
        }
        for (m in mods) ev(KeyEvent.ACTION_DOWN, m, meta)
        ev(KeyEvent.ACTION_DOWN, code, meta)
        ev(KeyEvent.ACTION_UP, code, meta)
        for (m in mods.reversed()) ev(KeyEvent.ACTION_UP, m, 0)
        sCtrl = false
        sAlt = false
        sShift = false
        refreshMods()
    }

    private fun buildKeyBar(): LinearLayout {
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        fun add(v: View) {
            strip.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(5) })
        }
        add(kbtn("Esc") { sendKey(KeyEvent.KEYCODE_ESCAPE) })
        add(kbtn("Tab") { sendKey(KeyEvent.KEYCODE_TAB) })
        add(modKey("ctrl", "Ctrl"))
        add(modKey("alt", "Alt"))
        add(modKey("shift", "Shift"))
        add(kbtn("\u2190") { sendKey(KeyEvent.KEYCODE_DPAD_LEFT) })
        add(kbtn("\u2191") { sendKey(KeyEvent.KEYCODE_DPAD_UP) })
        add(kbtn("\u2193") { sendKey(KeyEvent.KEYCODE_DPAD_DOWN) })
        add(kbtn("\u2192") { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) })
        add(kbtn("Home") { sendKey(KeyEvent.KEYCODE_MOVE_HOME) })
        add(kbtn("End") { sendKey(KeyEvent.KEYCODE_MOVE_END) })
        add(kbtn("PgUp") { sendKey(KeyEvent.KEYCODE_PAGE_UP) })
        add(kbtn("PgDn") { sendKey(KeyEvent.KEYCODE_PAGE_DOWN) })
        add(kbtn("Palette") { sendKey(KeyEvent.KEYCODE_P, true, false, true) })
        add(kbtn("Open") { sendKey(KeyEvent.KEYCODE_P, true, false, false) })
        add(kbtn("Save") { sendKey(KeyEvent.KEYCODE_S, true, false, false) })
        add(kbtn("Sidebar") { sendKey(KeyEvent.KEYCODE_B, true, false, false) })
        add(kbtn("Terminal") { sendKey(KeyEvent.KEYCODE_GRAVE, true, false, false) })
        add(kbtn("Find") { sendKey(KeyEvent.KEYCODE_F, true, false, false) })
        add(kbtn("Undo") { sendKey(KeyEvent.KEYCODE_Z, true, false, false) })
        add(kbtn("Comment") { sendKey(KeyEvent.KEYCODE_SLASH, true, false, false) })
        add(kbtn("Copy") { sendKey(KeyEvent.KEYCODE_C, true, false, false) })
        add(kbtn("Paste") { sendKey(KeyEvent.KEYCODE_V, true, false, false) })

        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip)
        }
        val menuBtn = kbtn("\u22EF") { showMenu() }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#1B1B1C"))
            visibility = View.GONE
            addView(scroller, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(menuBtn, LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                setMargins(dp(4), dp(5), dp(6), dp(5))
            })
        }
    }

    private fun updateKeyBar() {
        keyBar.visibility = if (web.visibility == View.VISIBLE && mode() == "web" && keysVisible) View.VISIBLE else View.GONE
    }

    /** Web text size only applies to Fast web mode; the desktop view draws its own pixels. */
    private fun applyTextZoom() {
        web.settings.textZoom = if (mode() == "web") prefs().getInt("tz", 100) else 100
    }

    private fun pickTextSize() {
        val opts = intArrayOf(80, 90, 100, 110, 125, 150, 175)
        val labels = Array(opts.size) { "${opts[it]}%" }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Text size")
            .setItems(labels) { _, i ->
                prefs().edit().putInt("tz", opts[i]).apply()
                applyTextZoom()
            }
            .show()
    }

    /** Shows the last lines of the server log so crashes can be diagnosed on the phone. */
    fun showServerLog() {
        val f = File(filesDir, "server.log")
        val text = if (f.exists()) f.readLines().takeLast(80).joinToString("\n") else ""
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Server log")
            .setMessage(if (text.isBlank()) "The log is empty." else text)
            .setPositiveButton("Close", null)
            .setNeutralButton("Copy") { _, _ ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("log", text))
            }
            .show()
    }

    private fun showMenu() {
        val isWeb = mode() == "web"
        val slow = prefs().getBoolean("noseccomp", true)
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        val items = arrayOf(
            if (isWeb) "Switch to Desktop mode (real VS Code app)" else "Switch to Fast web mode",
            "Restart VS Code",
            "Text size (${prefs().getInt("tz", 100)}%)",
            if (slow) "Try the faster engine (restarts)" else "Use compatible engine (if it crashes)",
            "Show / hide key bar",
            "View log"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("VS Code for Android v$ver")
            .setItems(items) { _, i ->
                when (i) {
                    0 -> switchMode(if (isWeb) "desktop" else "web")
                    1 -> restart()
                    2 -> pickTextSize()
                    3 -> {
                        prefs().edit().putBoolean("noseccomp", !slow).apply()
                        restart()
                    }
                    4 -> {
                        keysVisible = !keysVisible
                        updateKeyBar()
                    }
                    5 -> showServerLog()
                }
            }
            .show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val match = ViewGroup.LayoutParams.MATCH_PARENT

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
            settings.allowFileAccess = false
            // links to other sites open in the browser instead of replacing the editor
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val host = r.url.host
                    if (host == "127.0.0.1" || host == "localhost") return false
                    try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (e: Exception) { }
                    return true
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(), "Android")
        }
        keyBar = buildKeyBar()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(web, LinearLayout.LayoutParams(match, 0, 1f))
            addView(keyBar, LinearLayout.LayoutParams(match, dp(50)))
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
            text = "VS Code"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(badge, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(title, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(12) })
        }
        stepText = TextView(this).apply {
            text = "Starting..."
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

        // requirements for the first (Fast web mode) setup: time, download, storage, free space on this phone
        val freeGb = filesDir.usableSpace / 1_000_000_000.0
        val enough = freeGb >= 1.5
        val chips = listOf(
            chip("~8 min", "Time"),
            chip("~250 MB", "Download"),
            chip("~1.2 GB", "Storage"),
            chip(String.format(Locale.US, "%.1f GB", freeGb), "Free now", if (enough) green else red)
        )
        val infoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chips.forEachIndexed { i, c ->
            infoRow.addView(c, LinearLayout.LayoutParams(0, wrap, 1f).apply {
                if (i < chips.size - 1) marginEnd = dp(6)
            })
        }

        logView = TextView(this).apply {
            setTextColor(Color.parseColor("#9DA5B4"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            if (!enough) {
                text = "Low storage: about 1.5 GB free is recommended, you have " +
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
            text = "One-time setup. Use Wi-Fi and keep the app open. Desktop mode adds about 500 MB when you first switch to it. Figures are estimates."
            setTextColor(Color.parseColor("#777777"))
            textSize = 11f
            gravity = Gravity.CENTER
        }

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

        root.addView(content, FrameLayout.LayoutParams(match, match))
        root.addView(holder, FrameLayout.LayoutParams(match, match))
        setContentView(root)
        fit()
        hookKeyboard(root)

        requestPermissions(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1
        )
        Thread { boot() }.start()
    }

    /** If Android stopped the editor while the app was in the background, bring it back. */
    override fun onResume() {
        super.onResume()
        if (!::web.isInitialized || web.visibility != View.VISIBLE) return
        Thread {
            var up = false
            repeat(3) {
                if (!up) {
                    up = isUp()
                    if (!up) Thread.sleep(700)
                }
            }
            if (!up) runOnUiThread { restart() }
        }.start()
    }

    /** Lifts the editor above the soft keyboard (works with the hidden navigation bar). */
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
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && web.visibility == View.VISIBLE) immersive()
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
        // The desktop view renders at exact screen pixels, so reload it after rotation. The web mode re-flows by itself.
        if (mode() == "desktop" && web.visibility == View.VISIBLE) {
            web.postDelayed({ web.reload() }, 600)
        }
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
            s.startsWith("== base packages") -> stage("Installing tools", 45f, 70f)
            s.startsWith("== VS Code") -> stage("Installing VS Code desktop", 71f, 96f)
            s.startsWith("== code-server") -> stage("Installing fast web mode", 71f, 96f)
            s.startsWith("== setup complete") -> stage("Starting VS Code", 97f, 99f)
        }
        val t = s.trim()
        val dl = if (t.endsWith("%")) t.dropLast(1).toIntOrNull() else null
        runOnUiThread {
            if (dl != null) {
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
        holder.visibility = View.VISIBLE
        stepText.text = "Setup stopped"
        stepText.setTextColor(red)
        logView.append(msg + "\n")
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
        retry.visibility = View.VISIBLE
    }

    /** Tests whether proot's seccomp acceleration works on this phone; it is much faster when it does. */
    private fun probeSeccomp() {
        if (prefs().contains("noseccomp")) return
        log("Testing the faster engine...")
        var ok = false
        try {
            val p = Proot.builder(this, "/opt/probe.sh", forceNoSeccomp = false).start()
            if (p.waitFor(20, TimeUnit.SECONDS)) {
                if (p.exitValue() == 0) ok = p.inputStream.bufferedReader().readText().contains("ok")
            } else {
                p.destroyForcibly()
            }
        } catch (e: Exception) { }
        prefs().edit().putBoolean("noseccomp", !ok).apply()
        log(if (ok) "Faster engine enabled" else "Using the compatible engine")
    }

    /** Installs only what the chosen mode needs; Desktop pieces are fetched the first time you switch to it. */
    private fun ensureInstalled() {
        if (mode() == "web") {
            if (!Installer.hasWeb(this)) runSetup("web")
            if (!Installer.hasWeb(this)) {
                log("Fast web mode could not be installed, using Desktop mode.")
                prefs().edit().putString("mode", "desktop").apply()
            }
        }
        if (mode() == "desktop" && !Installer.hasDesktop(this)) runSetup("desktop")
    }

    private fun boot() {
        try {
            Installer.prepare(this) { log(it) }
            probeSeccomp()
            ensureInstalled()
            startServer()
            waitServer()
        } catch (e: Exception) {
            showError("ERROR: ${e.message}")
        }
    }

    private fun runSetup(part: String) {
        log("First-time setup: installing the $part components (needs internet)...")
        val p = Proot.builder(this, "/opt/setup.sh", mapOf("PART" to part), null).start()
        p.inputStream.bufferedReader().forEachLine { log(it) }
        val rc = p.waitFor()
        val ok = if (part == "web") Installer.hasWeb(this) else Installer.hasDesktop(this)
        if (!ok && part == "desktop") throw IllegalStateException("Setup did not finish (exit $rc). Check your connection, then tap Retry.")
    }

    private fun startServer() {
        startForegroundService(Intent(this, VsCodeService::class.java))
    }

    private fun healthUrl() = if (mode() == "web") "http://127.0.0.1:${Installer.WEB_PORT}/healthz" else pageUrl

    private fun isUp(): Boolean = try {
        val c = URL(healthUrl()).openConnection() as HttpURLConnection
        c.connectTimeout = 500
        c.readTimeout = 500
        c.responseCode == 200
    } catch (e: Exception) { false }

    private fun waitServer() {
        stage("Starting VS Code", 97f, 99f)
        repeat(600) {
            if (isUp()) {
                val target = if (mode() == "web") webUrl else pageUrl
                runOnUiThread {
                    setPct(100f)
                    holder.visibility = View.GONE
                    web.visibility = View.VISIBLE
                    applyTextZoom()
                    immersive()
                    web.loadUrl(target)
                    updateKeyBar()
                }
                return
            }
            Thread.sleep(300)
        }
        if (mode() == "web") {
            log("Fast web mode did not start, switching to Desktop mode.")
            prefs().edit().putString("mode", "desktop").apply()
            stopService(Intent(this, VsCodeService::class.java))
            Thread.sleep(2000)
            ensureInstalled()
            startServer()
            waitServer()
            return
        }
        showError("Server did not start. Open the menu and tap View log.")
    }

    fun switchMode(m: String) {
        prefs().edit().putString("mode", m).apply()
        runOnUiThread {
            web.visibility = View.INVISIBLE
            keyBar.visibility = View.GONE
            holder.visibility = View.VISIBLE
            retry.visibility = View.GONE
            stepText.setTextColor(Color.parseColor("#CCCCCC"))
            stepText.text = "Switching mode..."
            setPct(0f)
        }
        Thread {
            try {
                stopService(Intent(this, VsCodeService::class.java))
                Thread.sleep(1500)
                ensureInstalled()
                startServer()
                waitServer()
            } catch (e: Exception) {
                showError("ERROR: ${e.message}")
            }
        }.start()
    }

    fun restart() {
        runOnUiThread {
            web.visibility = View.INVISIBLE
            keyBar.visibility = View.GONE
            holder.visibility = View.VISIBLE
            stepText.text = "Restarting VS Code..."
            setPct(97f)
        }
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
