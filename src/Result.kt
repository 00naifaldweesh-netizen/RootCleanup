package org.questtools.rootcleanup

enum class Result(val label: String) {
    YES("Found"), NO("Not found"), UNKNOWN("Could not check")
}

enum class EntryKind(val label: String) {
    FILE("file"), LINK("symbolic link"), OTHER("entry")
}

data class Finding(
    val name: String,
    val detail: String,
    val result: Result,
    val advice: String = "",
    val kind: EntryKind? = null
)

data class ScanReport @JvmOverloads constructor(
    val root: Finding,
    val packages: List<Finding>,
    val ordinaryFiles: List<Finding>,
    val requested: Boolean = false,
    val elevated: Map<String, Finding> = emptyMap(),
    val deep: DeepReport? = null
) {
    // Different views of the same path are possible. Keep any positive observation.
    // A failed second check cannot turn an unknown into an absence.
    val files = ordinaryFiles.map { ordinary ->
        val extra = elevated[ordinary.detail]
        when {
            extra == null || ordinary.result == Result.YES -> ordinary
            extra.result == Result.YES || ordinary.result == Result.UNKNOWN -> extra
            extra.result == Result.UNKNOWN -> extra
            else -> ordinary
        }
    }
    private val all = listOf(root) + packages + files
    val found = all.count { it.result == Result.YES }
    val uncertain = all.count { it.result == Result.UNKNOWN }
    val headline = when {
        root.result == Result.YES -> "Root access confirmed for this app"
        found > 0 -> "Review the matches below"
        uncertain > 0 -> "Scan incomplete"
        else -> "No match in these checks"
    }
    val summary = when {
        root.result == Result.YES -> "Save this scan before removing apps. Uninstalling a manager can leave root active until a restart."
        found > 0 -> "A matching app or file alone cannot confirm active root."
        uncertain > 0 -> "Some checks are unknown. This result cannot rule out root."
        else -> "Only this profile and visible paths were checked. Other apps may see different results."
    }
}

// Keep exact package names in sync with AndroidManifest.xml. See tests/check.py.
val apps = linkedMapOf(
    "tir.am.isu" to "Tiramisu",
    "com.sukisu.nova" to "SukiSU Nova",
    "com.lumi.singularity" to "Singularity",
    "com.singularity.magisk" to "Singularity-Magisk",
    "com.topjohnwu.magisk" to "Magisk",
    "me.weishu.kernelsu" to "KernelSU",
    "me.bmax.apatch" to "APatch"
)

fun packageFinding(id: String, result: Result): Finding {
    val name = apps.getValue(id)
    val advice = when (id) {
        "tir.am.isu" -> "Turn off Root on Boot in Tiramisu. Undo changes using the instructions for your version before removing Tiramisu and its manager. Fully power off and start again."
        "com.sukisu.nova" -> "If you used Tiramisu, turn off Root on Boot there first. Follow your tool’s removal instructions before uninstalling SukiSU Nova. Removing a manager alone may leave changes behind."
        "com.lumi.singularity" -> "Turn off Root on Boot in Singularity. Undo tweaks using its instructions before uninstalling."
        "com.singularity.magisk" -> "Turn off Root on Boot in Singularity first. Follow the fork’s removal instructions, then remove this manager."
        "com.topjohnwu.magisk" -> "Use Magisk’s built-in uninstaller if your setup supports it. Just deleting the app can leave root installed."
        "me.weishu.kernelsu", "me.bmax.apatch" -> "Check the manager’s removal instructions for your exact installation. A phone boot image can damage a headset. Removing the manager alone may leave root active."
        else -> error("Missing removal guidance")
    }
    return Finding(name, id, result, when (result) {
        Result.YES -> advice
        Result.UNKNOWN -> "Android could not answer the app check. Review this profile’s installed apps."
        Result.NO -> ""
    })
}

fun markerPaths(path: String?): List<String> {
    val dirs = linkedSetOf("/system/bin", "/system/xbin", "/sbin", "/debug_ramdisk",
        "/vendor/bin", "/system_ext/bin", "/data/local/bin", "/data/local/xbin", "/data/adb/magisk")
    path.orEmpty().split(':').filter { it.startsWith("/") }.forEach { dirs.add(it.trimEnd('/')) }
    val entries = mutableListOf("/data/adb/ksud", "/data/adb/ksu/bin/ksud")
    for (tool in listOf("su", "magisk")) for (dir in dirs) entries.add("$dir/$tool")
    return entries.distinct()
}

fun fileFinding(path: String, result: Result, reason: String = "", kind: EntryKind? = null): Finding {
    val tool = path.substringAfterLast('/')
    val explanation = when (result) {
        Result.UNKNOWN -> reason.ifBlank { "Android could not inspect this path. The file may or may not exist." }
        Result.NO -> ""
        Result.YES -> pathGuide(path)
    }
    val presentKind = kind.takeIf { result == Result.YES }
    val label = presentKind?.label ?: "file or link"
    return Finding("$tool $label", path, result, explanation, presentKind)
}

fun uidResult(exit: Int, output: String): Result {
    val s = output.trim()
    if (exit != 0 || s.isEmpty() || s.any { it !in '0'..'9' }) return Result.UNKNOWN
    return when (s.toUIntOrNull()) {
        null -> Result.UNKNOWN
        0u -> Result.YES
        else -> Result.NO
    }
}

fun rootUnknown(why: String) = Finding("Root access now", why, Result.UNKNOWN)

fun rootResponse(exit: Int, output: String): Finding = when (uidResult(exit, output)) {
    Result.YES -> Finding("Root access now", "This app or its test ran as root (UID 0).", Result.YES,
        "Revoke any grant for NBD Root Cleanup Beta in the manager. Disable Root on Boot, follow the removal steps and fully restart.")
    Result.NO -> Finding("Root access now", "The test returned a non-root user ID. Other apps may still have root.", Result.NO)
    Result.UNKNOWN -> rootUnknown(if (exit != 0) "The su request failed or was denied. Root access is unconfirmed."
        else "The su reply was not a single user ID. Root access is unconfirmed.")
}
