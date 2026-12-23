package org.questtools.rootcleanup

import android.content.pm.PackageManager
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.util.concurrent.TimeUnit

val apps = linkedMapOf(
    "com.lumi.singularity" to "Singularity",
    "com.singularity.magisk" to "Singularity-Magisk",
    "com.topjohnwu.magisk" to "Magisk"
)

data class Finding(val name: String, val detail: String, val result: Result, val advice: String)

@Suppress("DEPRECATION")
fun installed(pm: PackageManager, pkg: String): Result = try {
    pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
    Result.YES
} catch (_: PackageManager.NameNotFoundException) {
    // All three exact names have matching manifest queries. Current user only.
    Result.NO
} catch (_: Exception) {
    Result.UNKNOWN
}

fun fileResult(path: String): Result = try {
    Os.lstat(path) // Includes dangling symlinks. Never follow a link to delete it.
    Result.YES
} catch (e: ErrnoException) {
    if (e.errno == OsConstants.ENOENT) Result.NO else Result.UNKNOWN
} catch (_: Exception) {
    Result.UNKNOWN
}

private fun testSu(): Result = try {
    val p = ProcessBuilder("su", "-c", "/system/bin/id -u").redirectErrorStream(true).start()
    try {
        p.outputStream.close()
        if (!p.waitFor(15, TimeUnit.SECONDS)) Result.UNKNOWN
        else p.inputStream.bufferedReader().use {
            uidResult(p.exitValue(), it.readText())
        }
    } finally {
        if (p.isAlive) p.destroyForcibly()
        p.inputStream.close()
    }
} catch (_: Exception) {
    Result.UNKNOWN
}

fun scan(pm: PackageManager, request: Boolean): List<Finding> {
    val rows = mutableListOf<Finding>()
    val active = when {
        Os.getuid() == 0 -> Result.YES
        request -> testSu()
        else -> Result.UNKNOWN
    }
    rows += Finding("Root access now", when (active) {
        Result.YES -> "This app or its test command ran as root (UID 0)."
        Result.NO -> "The test returned a non-root user ID. Other apps may still have root."
        Result.UNKNOWN -> if (request) "su was unavailable, denied, timed out or gave no reliable answer."
            else "Optional test skipped. Choose Test root to request access."
    }, active, "Revoke this app’s grant in the manager. Turn off Root on Boot, remove the root tools and fully restart.")
    for ((id, name) in apps) {
        val advice = when (name) {
            "Singularity" -> "Turn off Root on Boot in Singularity first. Undo any tweaks using its instructions before uninstalling."
            "Magisk" -> "For standard Magisk, use its own uninstall option if supported by your setup. Removing just the app can leave root installed."
            else -> "Disable Root on Boot in Singularity first. Follow the fork’s removal instructions for your version, then remove this manager."
        }
        rows += Finding(name, id, installed(pm, id), advice)
    }
    for (tool in listOf("su", "magisk")) {
        val dirs = listOf("/system/bin", "/system/xbin", "/sbin", "/debug_ramdisk",
            "/vendor/bin", "/system_ext/bin", "/data/local/bin", "/data/local/xbin", "/data/adb/magisk")
        for (dir in dirs + (System.getenv("PATH") ?: "").split(':').filter { it.startsWith("/") }.minus(dirs).distinct()) {
            val path = "$dir/$tool"
            rows += Finding("$tool file or link", path, fileResult(path),
                "Use the root tool’s supported removal process, then fully restart. If this entry remains, ask for device-specific support. Do not delete it manually.")
        }
    }
    return rows
}
