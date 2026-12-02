package com.craze.vscode

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object Installer {
    const val PORT = 6080

    /** Bump for the VSCodium migration so existing installs run the updated setup script. */
    const val SETUP_VERSION = "3"

    fun rootfs(c: Context) = File(c.filesDir, "rootfs")

    fun ready(c: Context): Boolean {
        val f = File(rootfs(c), "opt/.codium_ready")
        return f.exists() && f.readText().trim() == SETUP_VERSION
    }

    private fun asset(c: Context, name: String) = c.assets.open(name).bufferedReader().use { it.readText() }

    /** Downloads + extracts the Ubuntu arm64 rootfs once, then refreshes the guest scripts. */
    fun prepare(c: Context, log: (String) -> Unit) {
        val root = rootfs(c)
        if (!File(root, "bin/bash").exists()) {
            val url = asset(c, "rootfs_url.txt").trim()
            val sha256 = asset(c, "rootfs_sha256.txt").trim().lowercase()
            check(sha256.matches(Regex("[a-f0-9]{64}"))) { "Invalid Ubuntu rootfs SHA-256 metadata" }
            log("Downloading Ubuntu rootfs...")
            log(url)
            val tmp = File(c.cacheDir, "rootfs.tar.gz")
            val stagedRoot = File(c.cacheDir, "rootfs-staging")
            stagedRoot.deleteRecursively()
            download(url, tmp, sha256, log)
            check(stagedRoot.mkdirs() || stagedRoot.isDirectory) { "Could not create temporary rootfs directory" }
            log("Extracting rootfs...")
            try {
                val p = ProcessBuilder("/system/bin/tar", "-xzf", tmp.path, "-C", stagedRoot.path, "--exclude=./dev/*", "--exclude=dev/*")
                    .redirectErrorStream(true).start()
                p.inputStream.bufferedReader().forEachLine { }
                val rc = p.waitFor()
                check(rc == 0) { "Ubuntu rootfs extraction failed (exit $rc)" }
                check(File(stagedRoot, "bin/bash").exists()) { "Ubuntu rootfs extraction did not produce /bin/bash" }
                if (root.exists()) check(root.deleteRecursively()) { "Could not remove incomplete rootfs" }
                if (!stagedRoot.renameTo(root)) {
                    stagedRoot.copyRecursively(root, overwrite = true)
                    stagedRoot.deleteRecursively()
                }
                check(File(root, "bin/bash").exists()) { "Ubuntu rootfs install did not complete" }
            } catch (e: Exception) {
                stagedRoot.deleteRecursively()
                throw e
            } finally {
                tmp.delete()
            }
        }
        listOf("opt", "tmp", "sdcard", "root", "etc/apt/apt.conf.d").forEach { File(root, it).mkdirs() }
        File(root, "tmp").setWritable(true, false)
        for (n in listOf("setup.sh", "start.sh", "phone.html", "rc.xml", "vscodium-install.py")) {
            File(root, "opt/$n").writeText(asset(c, "guest/$n"))
        }
        val prootNotice = File(root, "usr/share/doc/proot").apply { mkdirs() }
        File(prootNotice, "copyright").writeText(asset(c, "guest/PROOT-COPYING"))
        File(root, "etc/resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(root, "etc/hosts").writeText("127.0.0.1 localhost\n")
    }

    private fun download(url: String, out: File, expectedSha256: String, log: (String) -> Unit) {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15000
        con.readTimeout = 30000
        try {
            check(con.responseCode == HttpURLConnection.HTTP_OK) { "Rootfs download failed (HTTP ${con.responseCode})" }
            val total = con.contentLengthLong
            var got = 0L
            var last = 0
            val digest = MessageDigest.getInstance("SHA-256")
            con.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        got += n
                        val pct = if (total > 0) (got * 100 / total).toInt() else 0
                        if (pct >= last + 10) { last = pct; log("  $pct%") }
                    }
                }
            }
            val actual = digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
            check(actual == expectedSha256) { "Ubuntu rootfs SHA-256 mismatch; download rejected" }
        } catch (e: Exception) {
            out.delete()
            throw e
        } finally {
            con.disconnect()
        }
    }
}
