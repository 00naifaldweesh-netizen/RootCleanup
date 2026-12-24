package org.questtools.rootcleanup

// Changing the terms requires incrementing this revision so an old choice never
// silently accepts new terms. Acceptance and a root prompt are separate actions.
const val TERMS_REVISION = 3
fun hasAgreement(revision: Int) = revision == TERMS_REVISION
fun canGuide(agreed: Boolean, r: ScanReport) =
    agreed && r.requested && r.root.result == Result.YES

val terms = listOf(
    "Your choice" to "Only scan a headset you own or may manage. Back up first. Scans read visible apps and system folders. Results can be wrong.",
    "Optional access" to "All files access allows broad reading and writing of shared files. Existing root can unlock protected checks. Only trust a manager you know. Revoke both grants after use.",
    "Before removing anything" to "You choose each change. Deleting an installer is permanent. Uninstalling can erase app data. Restarting can lose unsaved work. This app never deletes system files or installs root.",
    "Offline beta" to "No uploads or tracking. Agreement is saved locally. You can save a comparison and export logs. Neither includes your full app list or downloaded file names.",
    "Limits" to "No guarantee of full removal or game access. The app never hides root or changes games. Provided as is without warranty under the MIT license."
)

// Keep four independent sets of evidence. A download never enters the installed
// list, and a name hit in a folder never changes the result of the UID check.
enum class Next { GUIDE, APPS, PATHS, CLUES, DOWNLOADS, COMPARE, HELP }

class Overview(val scan: ScanReport, hasSaved: Boolean) {
    private val deep = scan.deep
    private val inventory = deep?.inventory
    val known = (scan.packages.filter { it.result == Result.YES }.map { it.detail } +
        inventory?.entries.orEmpty().map { it.id }).filter { it in apps }.distinct()
    val possible = inventory?.review.orEmpty().filter { it.id !in apps }
    val appUnknown = inventory?.partial == true || scan.packages.any { it.result == Result.UNKNOWN }
    val paths = (scan.files.filter { it.result == Result.YES }.map { it.detail } +
        deep?.areas.orEmpty().flatMap { it.hits }).distinct()
    val pathUnknown = scan.files.count { it.result == Result.UNKNOWN }
    val incompleteFolders = deep?.blocked ?: 0
    val storage = deep?.shared
    val downloads = storage?.files.orEmpty()
    val ids = downloads.filter { it.id in apps }.groupBy { it.id!! }
    val next = when {
        canGuide(true, scan) -> Next.GUIDE
        known.isNotEmpty() -> Next.APPS
        paths.isNotEmpty() -> Next.PATHS
        possible.isNotEmpty() -> Next.CLUES
        downloads.isNotEmpty() -> Next.DOWNLOADS
        hasSaved -> Next.COMPARE
        else -> Next.HELP
    }
    val title = when {
        scan.root.result == Result.YES -> "Root access confirmed"
        known.isNotEmpty() -> "Known root tool found"
        paths.isNotEmpty() -> "System file match"
        possible.isNotEmpty() -> "Check possible matches"
        ids.isNotEmpty() -> "Installer files found"
        downloads.isNotEmpty() -> "Shared files matched"
        scan.uncertain > 0 || appUnknown || incompleteFolders > 0 || storage?.partial == true -> "Some checks are unknown"
        else -> "No matches in this scan"
    }
    val note = when (next) {
        Next.GUIDE -> "This app had root during the scan. Start by turning off Root on Boot."
        Next.APPS -> "Turn off Root on Boot before removing an app. An installed app alone cannot confirm active root."
        Next.PATHS -> "These paths can remain after uninstalling. Follow the tool’s removal steps and fully restart."
        Next.CLUES -> "A similar name or a permission is only a clue. Keep apps you don’t recognize."
        Next.DOWNLOADS -> if (ids.isEmpty()) "A file name alone cannot confirm root. Review these files before acting."
            else "An APK is an installer. Deleting it won’t uninstall an app or turn off root."
        Next.COMPARE -> "Compare the fixed checks with your saved scan. Missing access leaves results unknown."
        Next.HELP -> "If you removed the tools, fully restart and scan again. Already restarted? Leave root uninstalled."
    }
    val rootNote = when {
        scan.root.result == Result.YES -> "Confirmed for this app during the scan"
        !scan.requested -> "Root test was off. Leave it off if you removed root."
        else -> scan.root.detail
    }
    val appNote = when {
        known.isNotEmpty() -> known.joinToString(", ") { apps.getValue(it) }
        possible.isNotEmpty() -> "Possible matches  ·  ${possible.size}"
        appUnknown -> "Android limited the app list or an app check"
        inventory == null || inventory.entries.isEmpty() -> "Checked ${scan.packages.size} known app IDs"
        else -> "${inventory.entries.size} apps listed in this profile"
    }
    val fileNote = buildList {
        if (paths.isNotEmpty()) add("${paths.size} matching " + if (paths.size == 1) "path" else "paths")
        if (pathUnknown > 0) add(if (pathUnknown == 1) "1 path unchecked" else "$pathUnknown paths unchecked")
        if (incompleteFolders > 0) add(if (incompleteFolders == 1) "1 incomplete folder" else "$incompleteFolders incomplete folders")
    }.joinToString("  ·  ").ifEmpty { "No matches in the paths checked" }
    val storageNote = when {
        storage == null -> "Off for this scan"
        downloads.isEmpty() && storage.partial -> "Some files were inaccessible or skipped"
        downloads.isEmpty() -> "No matches in ${storage.inspected} entries"
        else -> (ids.map { (id, rows) -> "${apps.getValue(id)} × ${rows.size}" } +
            listOfNotNull(downloads.count { it.id !in apps }.takeIf { it > 0 }?.let { "Other matches × $it" })).joinToString(", ")
    }
    val appStatus = status(known.size, appUnknown)
    val fileStatus = status(paths.size, pathUnknown + incompleteFolders > 0)
    val storageStatus = status(downloads.size, storage?.partial != false)
    private fun status(count: Int, unknown: Boolean) = when {
        count > 0 -> Result.YES
        unknown -> Result.UNKNOWN
        else -> Result.NO
    }
}


enum class Restart(val label: String) {
    LATER("Restart detected"), SAME("Same boot"), UNKNOWN("Could not verify restart")
}

fun restartSince(before: Int?, now: Int?): Restart = when {
    before == null || now == null || before < 0 || now < before -> Restart.UNKNOWN
    before == now -> Restart.SAME
    else -> Restart.LATER
}

fun uptimeText(milliseconds: Long): String {
    val minutes = milliseconds.coerceAtLeast(0L) / 60000
    return if (minutes == 0L) "under a minute" else "${minutes / 60} h ${minutes % 60} min"
}

// This schema is stable across processes. Never persist device IDs, raw output,
// PATH directories, unrelated apps or arbitrary strings from other processes.
// Revision 1 contained exactly the five original IDs. Preserve their order when upgrading.
private val legacyKeys = listOf("Root access", "tir.am.isu", "com.sukisu.nova",
    "com.lumi.singularity", "com.singularity.magisk", "com.topjohnwu.magisk") + markerPaths(null)
private val keys = listOf("Root access") + apps.keys + markerPaths(null)
private val symbols = mapOf(Result.YES to 'Y', Result.NO to 'N', Result.UNKNOWN to '?')
data class Snapshot(val boot: Int?, val rows: Map<String, Result>) {
    fun encode() = "2|${boot ?: "-"}|" + keys.map { symbols.getValue(rows.getValue(it)) }.joinToString("")
    companion object {
        fun read(value: String?): Snapshot? {
            if (value == null || value.length > 256) return null
            val parts = value.split('|')
            if (parts.size != 3) return null
            val schema = when (parts[0]) {
                "1" -> legacyKeys
                "2" -> keys
                else -> return null
            }
            if (parts[2].length != schema.size) return null
            val boot = if (parts[1] == "-") null else
                parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val data = keys.associateWith { Result.UNKNOWN }.toMutableMap()
            schema.forEachIndexed { i, key ->
                data[key] = symbols.entries.firstOrNull { it.value == parts[2][i] }?.key ?: return null
            }
            return Snapshot(boot, data)
        }
        fun of(scan: ScanReport, boot: Int?): Snapshot {
            val observations = (scan.packages + scan.files).associate { it.detail to it.result }
            return Snapshot(boot?.takeIf { it >= 0 }, keys.associateWith {
                if (it == "Root access") scan.root.result else observations[it] ?: Result.UNKNOWN
            })
        }
    }
}

data class Change(val name: String, val before: Result, val now: Result) {
    val summary get() = "${before.label}  →  ${now.label}"
}

class Comparison(before: Snapshot, now: Snapshot) {
    val restart = restartSince(before.boot, now.boot)
    val rows = keys.map {
        Change(apps[it] ?: it, before.rows.getValue(it), now.rows.getValue(it))
    }
    val important = rows.filter { it.name == "Root access" || it.before != it.now ||
        it.before == Result.YES || it.now == Result.YES || it.now == Result.UNKNOWN }
    val seenAgain = rows.count { it.before == Result.YES && it.now == Result.YES }
    val hiddenNow = rows.count { it.before == Result.YES && it.now == Result.UNKNOWN }
    val noLongerSeen = rows.count { it.before == Result.YES && it.now == Result.NO }
    val detail get() = when (restart) {
        Restart.SAME -> "The headset has not restarted since you saved the scan. Removing a manager can leave root active until a restart."
        Restart.UNKNOWN -> "Android’s boot count is missing or inconsistent. The two scans alone cannot verify a restart."
        Restart.LATER -> "Android reports a later boot. A repeated match deserves review. A blocked check cannot confirm removal."
    }
    fun text() = buildString {
        appendLine("SAVED SCAN  →  CURRENT SCAN")
        appendLine(restart.label)
        appendLine(detail)
        for (row in important) appendLine("${row.name}  •  ${row.summary}")
    }.trimEnd()
}

fun pathGuide(path: String) = when (path) {
    "/system/bin/su" -> "This can be a temporary entry from Tiramisu. A path alone cannot identify its owner. Turn off Root on Boot, follow your tool’s removal steps and fully restart. Compare again before making more changes."
    "/data/adb/ksud", "/data/adb/ksu/bin/ksud" -> "SukiSU or KernelSU can put a program and its link here. Data under /data can remain after restart. These two paths may refer to one program. Ask the tool’s maintainer about remaining data. Never erase /data/adb."
    else -> if (path.endsWith("/magisk") || "/adb/magisk/" in path)
        "If you installed Magisk, follow its own uninstall guide for your setup and restart. A name alone cannot identify the file. Never flash a phone image on a Quest."
    else "Use the supported removal steps for the root tool you installed. Restart and check this path again. Never delete an entry by name alone."
}
