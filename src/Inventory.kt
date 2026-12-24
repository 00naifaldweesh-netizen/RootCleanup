package org.questtools.rootcleanup

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

fun Context.broadVisibility() = Build.VERSION.SDK_INT < 30 ||
    checkSelfPermission(android.Manifest.permission.QUERY_ALL_PACKAGES) == PackageManager.PERMISSION_GRANTED
fun storageGranted() = Build.VERSION.SDK_INT >= 30 &&
    runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
private const val flags = PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS

private fun PackageInfo.describe(pm: PackageManager): InstalledApp {
    val app = checkNotNull(applicationInfo)
    val label = readable(app.loadLabel(pm).toString().take(512))
    return InstalledApp(packageName, label.ifBlank { packageName },
        app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
        !app.enabled, requestedPermissions?.contains("android.permission.ACCESS_SUPERUSER") == true,
        app.uid, lastUpdateTime)
}

@Suppress("DEPRECATION")
fun Context.currentApp(id: String): InstalledApp? = runCatching {
    packageManager.getPackageInfo(id, flags).describe(packageManager)
}.getOrNull()

@Suppress("DEPRECATION")
internal fun Context.inventory(): AppList {
    val pm = packageManager
    var partial = !broadVisibility()
    val found = mutableListOf<InstalledApp>()
    val listed = runCatching { pm.getInstalledPackages(flags) }.getOrNull() ?: run {
        partial = true
        runCatching { pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            .mapNotNull { app -> runCatching { pm.getPackageInfo(app.packageName, flags) }.getOrNull() } }.getOrNull()
    }
    if (listed == null || listed.none { it.packageName == packageName }) partial = true
    for (item in listed.orEmpty()) {
        if (Thread.currentThread().isInterrupted) { partial = true; break }
        if (item.packageName == packageName) continue
        val entry = runCatching { item.describe(pm) }.getOrNull()
        if (entry != null) found.add(entry) else {
            partial = true
            val app = item.applicationInfo ?: continue
            // No trustworthy label or metadata. Keep it visible and read-only.
            found.add(InstalledApp(item.packageName, item.packageName, true, !app.enabled, false, -1, 0))
        }
    }
    return AppList(found.sortedBy { it.label.lowercase() }, partial)
}

@Suppress("DEPRECATION")
private fun sharedRoot() = Environment.getExternalStorageDirectory().canonicalFile
private const val MAX_APK = 128L * 1024 * 1024
private fun regular(file: File) = OsConstants.S_ISREG(Os.lstat(file.path).st_mode)
@Suppress("DEPRECATION")
private fun archiveId(pm: PackageManager, file: File): String? =
    pm.getPackageArchiveInfo(file.path, 0)?.packageName

// Removal is restricted to a direct child of Download on primary storage.
// Re-check path, file type, package ID and byte digest on confirmation. Never
// pass a shared filename into a privileged process or follow a selected link.
private fun validateInstaller(root: File, pm: PackageManager, relative: String): Download? {
    val file = File(root, relative)
    val size = file.length()
    if (size !in 1..MAX_APK || file.parentFile != File(root, "Download") ||
        file.canonicalFile != file || !regular(file)) return null
    val digest = MessageDigest.getInstance("SHA-256")
    var count = 0L
    file.inputStream().use { input ->
        val buf = ByteArray(65536)
        while (count <= size) {
            val n = input.read(buf)
            if (n < 0) break
            count += n
            digest.update(buf, 0, n)
        }
    }
    if (count != size || !regular(file)) return null
    val id = archiveId(pm, file) ?: return null
    if (id !in apps) return null
    val hash = android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP)
    return Download(relative, id, hash, file.lastModified(), count).takeIf { it.deletable }
}

internal fun deleteInstaller(pm: PackageManager, row: Download): Boolean = runCatching {
    if (!storageGranted() || !row.deletable) return false
    val root = sharedRoot()
    if (validateInstaller(root, pm, row.relative) != row) return false
    val file = File(root, row.relative)
    if (file.canonicalFile != file || !regular(file)) return false
    file.delete()
}.getOrDefault(false)

internal fun sharedScan(pm: PackageManager): Shared = runCatching {
    if (!storageGranted()) return Shared(emptyList(), 0, true)
    val root = sharedRoot()
    var incomplete = false
    val matches = mutableListOf<Download>()
    val dirs = ArrayDeque<File>()
    dirs.add(root)
    var inspected = 0
    var apkCount = 0
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25)
    outer@ while (dirs.isNotEmpty()) {
        val dir = dirs.removeFirst()
        val contents = runCatching { dir.listFiles() }.getOrNull()
        if (contents == null) { incomplete = true; continue }
        for (file in contents) {
            if (System.nanoTime() > deadline || inspected >= 100000 || matches.size >= 300 ||
                Thread.currentThread().isInterrupted) { incomplete = true; break@outer }
            inspected++
            runCatching fileCheck@{
                val rel = file.relativeTo(root).path
                if (rel == "Android/data" || rel == "Android/obb") return@fileCheck
                val mode = Os.lstat(file.path).st_mode
                if (OsConstants.S_ISDIR(mode)) {
                    if (file.canonicalFile != file) incomplete = true
                    else if (rel == "Download") dirs.addFirst(file) else dirs.addLast(file)
                } else if (OsConstants.S_ISREG(mode)) {
                    val apk = file.name.endsWith(".apk", true)
                    val clue = nameClue(file.name) != null || file.name.lowercase() in markers
                    var id: String? = null
                    if (apk) {
                        if (++apkCount <= 400 && file.length() in 1..MAX_APK && file.canonicalFile == file) {
                            id = archiveId(pm, file)
                            if (id == null) incomplete = true
                        } else incomplete = true
                    }
                    if (clue || id in apps || nameClue(id.orEmpty()) != null) {
                        val verified = if (id in apps) validateInstaller(root, pm, rel) else null
                        matches.add(verified ?: Download(rel, id))
                    }
                }
            }.onFailure { incomplete = true }
        }
    }
    Shared(matches.sortedByDescending { it.deletable }, inspected, incomplete)
}.getOrDefault(Shared(emptyList(), 0, true))

fun Context.expandedScan(root: Boolean, shared: Boolean, progress: (String) -> Unit): ScanReport {
    val base = scan(packageManager, false)
    val inventory = inventory()
    val packages = base.packages.map { row ->
        if (inventory.entries.any { it.id == row.detail }) packageFinding(row.detail, Result.YES)
        else row
    }
    progress(if (root) "Checking existing root and system folders…" else "Searching system folders without root…")
    val (check, folders) = deepSearch(root)
    val files = if (shared) {
        progress("Checking shared file names and APKs…")
        sharedScan(packageManager)
    } else null
    val effective = if (base.root.result == Result.YES) base.root else check.root
    val inconsistent = packages.any { row -> row.result == Result.YES && inventory.entries.none { it.id == row.detail } }
    return base.copy(root = effective, packages = packages, requested = root, elevated = check.paths,
        deep = DeepReport(inventory.copy(partial = inventory.partial || inconsistent), folders, files, root && check.root.result == Result.YES))
}
