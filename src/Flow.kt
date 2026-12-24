package org.questtools.rootcleanup

// Changing the terms requires incrementing this revision so an old choice never
// silently accepts new terms. Acceptance and a root prompt are separate actions.
const val TERMS_REVISION = 2
fun hasAgreement(revision: Int) = revision == TERMS_REVISION
fun canGuide(agreed: Boolean, r: ScanReport) =
    agreed && r.requested && r.root.result == Result.YES

val terms = listOf(
    "Your headset" to "Use this beta only on a headset you own or have permission to manage. Back up your files and saves first.",
    "Deep scan" to "Only start this if you agree to review installed apps in this profile, including system apps, and search system folders for root tools. Names can match by accident. Check each result before acting.",
    "Shared storage" to "Optional All files access allows broad reading and writing in shared storage. A separate choice lets the scan check file names and APK identities. Removing a downloaded APK permanently deletes that file. Turn off access in Android settings afterwards.",
    "Root access" to "The root guide and protected checks need existing root. A separate prompt lets you request it. Only trust a manager you recognize. It may remember your choice. Revoke access after use. This app cannot root the headset.",
    "What can change" to "Scans read app names, user ID and file details. You decide whether to open a manager, request an uninstall, delete one installer or restart. Uninstalls can erase app data. Restarting can lose unsaved work. This app never deletes system files.",
    "Privacy" to "Everything runs offline. This app remembers the terms revision locally. You can save one private scan for comparison and export a log yourself. The inventory and shared file names stay out of saved scans and logs. No analytics, accounts or uploads.",
    "Beta limits" to "Results can be incomplete or wrong. This app cannot guarantee full removal or game access. It never masks root or changes games. The software is provided as is, without warranty. The MIT license still applies."
)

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
