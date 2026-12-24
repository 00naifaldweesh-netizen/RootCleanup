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
    val mode = Os.lstat(path).st_mode
    val kind = when {
        OsConstants.S_ISLNK(mode) -> EntryKind.LINK
        OsConstants.S_ISREG(mode) -> EntryKind.FILE
        else -> EntryKind.OTHER
    }
    fileFinding(path, Result.YES, kind = kind)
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
        android.os.Process.myUid() == 0 -> RootCheck(rootResponse(0, "0"))
        request -> testSu()
        else -> RootCheck(rootUnknown("No root request was made. Use a trusted existing manager for a root scan. Do not root again to check."))
    }
    return ScanReport(check.root, packages, paths, request, check.paths)
}
