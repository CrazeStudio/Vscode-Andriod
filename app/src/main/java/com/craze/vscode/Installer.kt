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
        if (!hasUsableRootfs(root)) {
            val url = asset(c, "rootfs_url.txt").trim()
            val sha256 = asset(c, "rootfs_sha256.txt").trim().lowercase()
            check(sha256.matches(Regex("[a-f0-9]{64}"))) { "Invalid Ubuntu rootfs SHA-256 metadata" }
            val tmp = File(c.cacheDir, "rootfs.tar.gz")
            val stagedRoot = File(c.cacheDir, "rootfs-staging")
            stagedRoot.deleteRecursively()
            if (tmp.isFile && checksumSha256(tmp) == sha256) {
                log("Using checksum-verified Ubuntu rootfs archive from the previous attempt.")
            } else {
                tmp.delete()
                log("Downloading Ubuntu rootfs...")
                log(url)
                download(url, tmp, sha256, log)
            }
            check(stagedRoot.mkdirs() || stagedRoot.isDirectory) { "Could not create temporary rootfs directory" }
            log("Extracting rootfs...")
            try {
                val p = ProcessBuilder("/system/bin/tar", "-xzf", tmp.path, "-C", stagedRoot.path, "--exclude=./dev/*", "--exclude=dev/*")
                    .redirectErrorStream(true).start()
                var tarOutputLines = 0
                p.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        if (line.isNotBlank()) {
                            if (tarOutputLines < 30) log("tar: $line")
                            tarOutputLines++
                        }
                    }
                }
                val rc = p.waitFor()
                val missing = requiredRootfsPaths.filterNot { File(stagedRoot, it).exists() }
                check(missing.isEmpty()) {
                    "Ubuntu rootfs extraction failed (tar exit $rc); missing: ${missing.joinToString()}. The verified archive is kept for Retry."
                }
                if (rc != 0) {
                    if (tarOutputLines > 30) log("tar emitted ${tarOutputLines - 30} additional lines; omitted from the setup log.")
                    log("tar returned $rc after extracting the required Ubuntu files; continuing with the verified rootfs.")
                }
                if (root.exists()) check(root.deleteRecursively()) { "Could not remove incomplete rootfs" }
                if (!stagedRoot.renameTo(root)) {
                    stagedRoot.copyRecursively(root, overwrite = true)
                    stagedRoot.deleteRecursively()
                }
                check(hasUsableRootfs(root)) { "Ubuntu rootfs install did not complete; the verified archive is kept for Retry." }
                tmp.delete()
            } catch (e: Exception) {
                stagedRoot.deleteRecursively()
                throw e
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

    private val requiredRootfsPaths = listOf("bin/bash", "usr/bin/env", "usr/lib", "usr/share", "etc/apt")

    private fun hasUsableRootfs(root: File): Boolean = requiredRootfsPaths.all { File(root, it).exists() }

    private fun checksumSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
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
