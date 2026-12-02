package com.craze.vscode

import android.content.Context
import java.io.File

object Proot {
    private const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    /** Builds a proot process that runs a bash script inside the Ubuntu rootfs. */
    fun builder(c: Context, script: String, env: Map<String, String> = emptyMap()): ProcessBuilder {
        val lib = c.applicationInfo.nativeLibraryDir
        val home = File(c.filesDir, "home").apply { mkdirs() }
        val shm = File(c.cacheDir, "shm").apply { mkdirs() }
        val cmd = mutableListOf(
            "$lib/libproot.so", "--kill-on-exit", "-0", "--link2symlink", "--sysvipc",
            "-r", Installer.rootfs(c).path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-b", "${home.path}:/root",
            "-b", "${shm.path}:/dev/shm",
            "-b", "/storage/emulated/0:/sdcard",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root", "USER=root", "LANG=C.UTF-8", "TMPDIR=/tmp", "DISPLAY=:1", "PATH=$GUEST_PATH"
        )
        env.forEach { (k, v) -> cmd.add("$k=$v") }
        cmd.addAll(listOf("/bin/bash", script))
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().apply {
            put("LD_LIBRARY_PATH", lib)
            put("PROOT_TMP_DIR", c.cacheDir.path)
            put("PROOT_LOADER", "$lib/libproot-loader.so")
            put("PROOT_NO_SECCOMP", "1")
        }
        return pb
    }
}
