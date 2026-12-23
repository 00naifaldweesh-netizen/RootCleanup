package org.questtools.rootcleanup

import android.content.pm.PackageManager
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants

@Suppress("DEPRECATION")
fun installed(pm: PackageManager, pkg: String): Result = try {
    pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
    Result.YES
} catch (_: PackageManager.NameNotFoundException) {
    // Only the current profile and the specific packages in <queries>.
    Result.NO
} catch (_: Exception) {
    Result.UNKNOWN
}

fun inspectFile(path: String): Finding = try {
    Os.lstat(path) // Includes dangling symlinks. Never follow a link to delete it.
    fileFinding(path, Result.YES)
} catch (e: ErrnoException) {
    when (e.errno) {
        OsConstants.ENOENT -> fileFinding(path, Result.NO)
        OsConstants.EACCES, OsConstants.EPERM -> fileFinding(path, Result.UNKNOWN,
            "Android blocked access. This does not tell us whether the file exists.")
        else -> fileFinding(path, Result.UNKNOWN)
    }
} catch (_: Exception) {
    fileFinding(path, Result.UNKNOWN)
}

fun scan(pm: PackageManager, request: Boolean): ScanReport {
    val packages = apps.keys.map { packageFinding(it, installed(pm, it)) }
    val paths = markerPaths(System.getenv("PATH")).map { inspectFile(it) }
    val check = when {
        Os.getuid() == 0 -> RootCheck(rootResponse(0, "0"))
        request -> testSu()
        else -> RootCheck(rootUnknown("No request made. The optional root scan needs an existing root manager."))
    }
    return ScanReport(check.root, packages, paths, request, check.paths)
}
