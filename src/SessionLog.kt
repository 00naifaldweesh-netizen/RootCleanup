package org.questtools.rootcleanup

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val logTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
private val fixedPaths = markerPaths(null).toSet()

// Local, bounded, and owned by the current Activity. Do not log raw process
// output, user-specific PATH values, unrelated package names, or device IDs.
class SessionLog {
    private val entries = ArrayDeque<String>()
    val empty get() = entries.isEmpty()
    fun clear() = entries.clear()

    private fun appendEntry(message: String) {
        if (entries.size >= 8) entries.removeLast()
        entries.addFirst("${LocalDateTime.now().format(logTime)}  $message")
    }

    fun recordScan(report: ScanReport, durationMs: Long, canRequestRemoval: Boolean, comparison: Comparison? = null, uptime: Long? = null) {
        appendEntry(buildString {
            appendLine(if (report.requested) "Root scan requested" else "Standard scan")
            appendLine("Fixed checks only • ${report.found} found • ${report.uncertain} could not check • $durationMs ms")
            appendLine("Android uninstall request • " + if (canRequestRemoval) "Permission granted" else "Unavailable")
            appendLine("Root access • ${report.root.result.label}")
            appendLine(report.root.detail)
            report.deep?.let { d ->
                appendLine("Deep scan • ${d.inventory.entries.size} apps • ${d.inventory.review.size} to review")
                if (d.inventory.partial) appendLine("App list • Could not check everything")
                appendLine("Folder search • ${d.names} names found • ${d.blocked} incomplete folders")
                for (area in d.areas) appendLine("${area.path} • ${area.hits.size} found • " +
                    if (area.complete) "Search finished" else "Could not check everything")
                d.shared?.let { appendLine("Shared storage • ${it.inspected} entries • ${it.files.size} matches • " +
                    if (it.partial) "Could not check everything" else "Search finished") }
            }
            if (uptime != null) appendLine("Time since boot • " + uptimeText(uptime))
            if (comparison != null) appendLine("\n" + comparison.text())
            if (report.requested) {
                appendLine("Protected paths checked with root • ${report.elevated.values.count { it.result != Result.UNKNOWN }} of ${protectedPaths.size}")
            }
            appendLine()
            appendLine("APPS IN THIS PROFILE")
            for (app in report.packages) {
                val knownName = apps[app.detail] ?: continue
                appendLine("$knownName • ${app.result.label}")
            }
            appendLine()
            appendLine("FILES AND LINKS")
            val ordinary = report.ordinaryFiles.associateBy { it.detail }
            for (row in report.files) {
                if (row.detail !in fixedPaths) continue
                appendLine("${row.result.label} • ${row.detail}" + (row.kind?.let { " • " + it.label } ?: ""))
                val extra = report.elevated[row.detail]
                if (extra != null) {
                    appendLine("   Standard • ${ordinary.getValue(row.detail).result.label}")
                    appendLine("   With root • ${extra.result.label}")
                }
                if (row.result == Result.UNKNOWN) appendLine("   ${row.advice}")
            }
            val other = report.files.filter { it.detail !in fixedPaths }
            if (other.isNotEmpty()) {
                appendLine()
                appendLine("Additional PATH checks (names omitted)")
                for (result in Result.values()) appendLine("${result.label} • ${other.count { it.result == result }}")
            }
        }.trimEnd())
    }

    fun note(event: Event) = appendEntry(event.description)

    fun recordUninstallRequest(id: String) {
        val name = apps[id] ?: return
        appendEntry("Uninstall requested for $name. Only a new scan can check whether it is still visible.")
    }

    fun snapshot(): String = if (empty) "" else "NBD Root Cleanup Beta • 2.0 Beta 6\nLatest events first • local headset time\n\n" +
        entries.joinToString("\n\n--------------------\n\n")
}

enum class Event(val description: String) {
    APP_REQUEST("Requested Android review for a user app. Check again after returning."),
    INSTALLER("Removed one selected installer from Download. Installed apps are unchanged."),
    GUIDE("Started guided cleanup after a root scan"),
    READY("User confirmed preparatory steps"),
    SAVE("Saved a private scan for comparison"),
    RESTART("Requested a normal restart. Verify with a new scan."),
    RETURN("Returned from Android. Checking which apps are visible again."),
    MANAGER("Requested opening a manager. No changes verified."),
    RESTART_UNKNOWN("Restart not verified. Use the headset power menu if necessary.")
}
