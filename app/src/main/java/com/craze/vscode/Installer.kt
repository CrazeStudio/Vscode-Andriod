package com.craze.vscode

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Installer {
    const val PORT = 6080
    const val WEB_PORT = 8081

    /** Bump when setup.sh gains new packages so existing installs update themselves. */
    const val SETUP_VERSION = "3"

    fun rootfs(c: Context) = File(c.filesDir, "rootfs")

    fun ready(c: Context): Boolean {
        val f = File(rootfs(c), "opt/.vscode_ready")
        return f.exists() && f.readText().trim() == SETUP_VERSION
    }

    fun hasWeb(c: Context) = File(rootfs(c), "usr/bin/code-server").exists()

    private fun asset(c: Context, name: String) = c.assets.open(name).bufferedReader().use { it.readText() }

    /** Downloads + extracts the Ubuntu arm64 rootfs once, then refreshes the guest scripts. */
    fun prepare(c: Context, log: (String) -> Unit) {
        val root = rootfs(c)
        if (!File(root, "bin/bash").exists()) {
            val url = asset(c, "rootfs_url.txt").trim()
            log("Downloading Ubuntu rootfs...")
            log(url)
            val tmp = File(c.cacheDir, "rootfs.tar.gz")
            download(url, tmp, log)
            root.mkdirs()
            log("Extracting rootfs...")
            val p = ProcessBuilder("/system/bin/tar", "-xzf", tmp.path, "-C", root.path, "--exclude=./dev/*", "--exclude=dev/*")
                .redirectErrorStream(true).start()
            p.inputStream.bufferedReader().forEachLine { }
            p.waitFor()
            tmp.delete()
            check(File(root, "bin/bash").exists()) { "rootfs extraction failed" }
        }
        listOf("opt", "tmp", "sdcard", "root", "etc/apt/apt.conf.d").forEach { File(root, it).mkdirs() }
        File(root, "tmp").setWritable(true, false)
        for (n in listOf("setup.sh", "start.sh", "start-web.sh", "probe.sh", "settings.json", "phone.html", "rc.xml")) {
            File(root, "opt/$n").writeText(asset(c, "guest/$n"))
        }
        File(root, "etc/resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(root, "etc/hosts").writeText("127.0.0.1 localhost\n")
    }

    private fun download(url: String, out: File, log: (String) -> Unit) {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15000
        con.readTimeout = 30000
        val total = con.contentLengthLong
        var got = 0L
        var last = 0
        con.inputStream.use { input ->
            out.outputStream().use { o ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    got += n
                    val pct = if (total > 0) (got * 100 / total).toInt() else 0
                    if (pct >= last + 10) { last = pct; log("  $pct%") }
                }
            }
        }
    }
}
