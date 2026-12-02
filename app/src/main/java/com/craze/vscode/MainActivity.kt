package com.craze.vscode

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private val pageUrl = "http://127.0.0.1:${Installer.PORT}/phone.html"

    private fun prefs() = getSharedPreferences("s", Context.MODE_PRIVATE)

    /** Exposed to phone.html as window.Android */
    inner class Bridge {
        @JavascriptInterface fun getScale(): String = prefs().getFloat("scale", 1.0f).toString()
        @JavascriptInterface fun setScale(v: String) {
            prefs().edit().putFloat("scale", (v.toFloatOrNull() ?: 1.0f).coerceIn(0.6f, 3.0f)).apply()
            restart()
        }
        @JavascriptInterface fun restart() = this@MainActivity.restart()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#1e1e1e")) }
        logView = TextView(this).apply {
            setTextColor(Color.LTGRAY); textSize = 12f; setPadding(24, 48, 24, 24); text = "Starting VS Code...\n"
        }
        scroll = ScrollView(this).apply { addView(logView) }
        web = WebView(this).apply {
            visibility = View.INVISIBLE
            setBackgroundColor(Color.parseColor("#1e1e1e"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setSupportZoom(false)
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(), "Android")
        }
        root.addView(web)
        root.addView(scroll)
        setContentView(root)
        requestPermissions(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1
        )
        Thread { boot() }.start()
    }

    private fun log(s: String) = runOnUiThread {
        logView.append(s + "\n")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun boot() {
        try {
            Installer.prepare(this, ::log)
            if (!Installer.ready(this)) runSetup()
            startServer()
            waitServer()
        } catch (e: Exception) {
            log("ERROR: ${e.message}")
        }
    }

    private fun runSetup() {
        log("First-time setup: installing VS Code (10-20 min, needs internet)...")
        val p = Proot.builder(this, "/opt/setup.sh").start()
        p.inputStream.bufferedReader().forEachLine { log(it) }
        val rc = p.waitFor()
        check(Installer.ready(this)) { "Setup did not finish (exit $rc). Check your connection and reopen the app." }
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
        repeat(180) {
            if (isUp()) {
                runOnUiThread {
                    scroll.visibility = View.GONE
                    web.visibility = View.VISIBLE
                    web.loadUrl(pageUrl)
                }
                return
            }
            Thread.sleep(1000)
        }
        log("Server did not start. See files/server.log")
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
