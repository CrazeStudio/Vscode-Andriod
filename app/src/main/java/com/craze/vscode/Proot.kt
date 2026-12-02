package com.craze.vscode

import android.content.Context
import java.io.File

object Proot {
    private const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    /**
     * Builds a proot process that runs a bash script inside the Ubuntu rootfs.
     * Seccomp acceleration makes proot much faster; it is only disabled on phones where the probe showed it does not work.
     */
    fun builder(
        c: Context,
        script: String,
        env: Map<String, String> = emptyMap(),
        forceNoSeccomp: Boolean? = null
    ): ProcessBuilder {
        val lib = c.applicationInfo.nativeLibraryDir
        val home = File(c.filesDir, "home").apply { mkdirs() }
        val shm = File(c.cacheDir, "shm").apply { mkdirs() }
        val noSeccomp = forceNoSeccomp ?: c.getSharedPreferences("s", Context.MODE_PRIVATE).getBoolean("noseccomp", true)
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
            if (noSeccomp) put("PROOT_NO_SECCOMP", "1")
        }
        return pb
    }
}
