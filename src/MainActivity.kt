package org.questtools.rootcleanup

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private val mint = "#72E6CD"
    private val white = "#F3F8FF"
    private val muted = "#B9CBDE"
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#091622"))
            setOnApplyWindowInsetsListener { v, i ->
                @Suppress("DEPRECATION")
                v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop,
                    i.systemWindowInsetRight, i.systemWindowInsetBottom)
                i
            }
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(36))
        }
        scroll.addView(body)
        setContentView(scroll)
        refresh(false)
    }

    private fun LinearLayout.line(s: String, size: Int = 17, color: String = muted) {
        addView(TextView(context).apply {
            text = s
            if (size >= 20) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setLineSpacing(0f, 1.07f)
            textSize = size.toFloat()
            setTextColor(Color.parseColor(color))
            setPadding(0, dp(4), 0, dp(4))
        })
    }

    private fun LinearLayout.action(s: String, color: String = mint, run: () -> Unit) {
        addView(Button(context).apply {
            text = s
            textSize = 19f
            isAllCaps = false
            minHeight = dp(60)
            setTextColor(Color.parseColor("#091622"))
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(color))
            setOnClickListener { run() }
        }, -1, -2)
    }

    private fun card(content: LinearLayout.() -> Unit) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#14283C"))
            }
            content()
        }
        body.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun confirm(title: String, message: String, yes: () -> Unit) {
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ -> yes() }.show()
        for (id in listOf(-1, -2)) d.getButton(id).apply {
            minHeight = dp(60)
            textSize = 18f
        }
    }

    @Suppress("DEPRECATION")
    private fun remove(row: Finding) {
        confirm("Uninstall ${row.name}?", "${row.detail}\n\nOnly continue if you recognize this app. Turn off Root on Boot if present and follow your tool’s removal steps first. Android may erase this app’s data. Removing the app can leave root files behind.") {
            if (row.detail !in apps || row.result != Result.YES) return@confirm
            sessionLog.recordUninstallRequest(row.detail)
            val uri = Uri.fromParts("package", row.detail, null)
            try {
                val action = if (canRequestRemoval()) Intent.ACTION_UNINSTALL_PACKAGE else Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                startActivityForResult(Intent(action, uri), 10)
            } catch (_: RuntimeException) {
                try {
                    startActivityForResult(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri), 10)
                } catch (_: RuntimeException) {
                    AlertDialog.Builder(this).setMessage("This headset blocked the request. Try Uninstall from the app’s menu in Unknown Sources, then check again.")
                        .setPositiveButton("OK", null).show()
                }
            }
        }
    }

    @Deprecated("Platform activity callback")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (code == 10) refresh(false)
        if (code == 20) {
            val contents = exportPending
            exportPending = null
            if (result == RESULT_OK) {
                val uri = data?.data
                if (contents == null || uri == null) {
                    info("Could not save", "The file picker closed without a usable file or the session ended.")
                } else {
                    exportLog(contents, uri)
                }
            }
        }
    }

    private fun refresh(request: Boolean) {
        body.removeAllViews()
        scroll.scrollTo(0, 0)
        body.line("Root Cleanup", 32, white)
        body.line(if (request) "Waiting for su • up to 15 seconds" else "Checking apps and files…")
        worker.execute {
            val started = SystemClock.elapsedRealtime()
            val results = scan(packageManager, request)
            val duration = SystemClock.elapsedRealtime() - started
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    sessionLog.recordScan(results, duration, canRequestRemoval())
                    render(results)
                }
            }
        }
    }

    private val amber = "#FFD397"
    private val blue = "#A9CCFF"

    private fun info(title: String, message: String) {
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Close", null).show()
        d.getButton(-1).apply { minHeight = dp(60); textSize = 18f }
    }

    private val sessionLog = SessionLog()
    private var exportPending: String? = null
    private var exporting = false

    private fun canRequestRemoval() =
        checkSelfPermission(android.Manifest.permission.REQUEST_DELETE_PACKAGES) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun showLog(report: ScanReport) {
        val preview = sessionLog.snapshot()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(20))
            setBackgroundColor(Color.parseColor("#091622"))
        }
        val viewer = ScrollView(this).apply { addView(panel) }
        val dialog = AlertDialog.Builder(this).setTitle("Permissions & log").setView(viewer)
            .setPositiveButton("Close", null).create()
        with(panel) {
            line("Root access • ${report.root.result.label}", 20, white)
            line(report.root.detail)
            line("A trusted manager must grant root. Android app permissions cannot turn it on. This scan only reads file metadata.")
            line("App removal", 20, white)
            line(if (canRequestRemoval()) "Android allows uninstall requests. The headset still controls removal."
                else "Uninstall requests are unavailable. You can try Android app settings.")
            line("Log privacy", 20, white)
            line("Up to 8 events stay in memory. Only Save writes a file. No internet, device identifiers or system logs.")
            if (preview.isNotEmpty()) {
                action("Save log…") {
                    if (exporting || exportPending != null) {
                        info("Save in progress", "Wait for the current save to finish.")
                    } else {
                        val location = if (android.os.Build.VERSION.SDK_INT >= 29) "in Downloads" else "in a location you choose"
                        confirm("Save a text file?", "This saves the events below $location. The file includes scan times, root results, app matches and known paths. Other people with access to the file can read it. Clear log does not remove saved copies.") {
                            if (android.os.Build.VERSION.SDK_INT >= 29) exportLog(preview, null)
                            else pickLogFile(preview)
                        }
                    }
                }
                action("Clear log…", blue) {
                    confirm("Clear this session log?", "This clears the in-memory log. Current results and saved files will remain.") {
                        sessionLog.clear()
                        dialog.dismiss()
                        showLog(report)
                    }
                }
                line("Log preview", 21, mint)
                line(preview, 16, white)
                (getChildAt(childCount - 1) as TextView).setTextIsSelectable(true)
            } else {
                line("No log entries. Run a scan to start a new log.", 18, mint)
            }
        }
        dialog.show()
        dialog.getButton(-1).apply { minHeight = dp(60); textSize = 18f }
    }

    @Suppress("DEPRECATION")
    private fun pickLogFile(contents: String) {
        exportPending = contents
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, logFileName())
        }
        try {
            startActivityForResult(intent, 20)
        } catch (_: RuntimeException) {
            exportPending = null
            info("No document picker", "Use the on-screen preview. You can select its text or take a screenshot.")
        }
    }

    private fun exportLog(contents: String, uri: Uri?) {
        if (exporting) return
        exporting = true
        worker.execute {
            val saved = runCatching {
                if (uri != null) {
                    writeLog(contentResolver, uri, contents)
                    "Saved the log to your selected file."
                } else {
                    check(android.os.Build.VERSION.SDK_INT >= 29)
                    "Look in Downloads for " + saveToDownloads(contentResolver, contents)
                }
            }
            runOnUiThread {
                exporting = false
                if (!isDestroyed && !isFinishing) {
                    saved.onSuccess { info("Log saved", it) }.onFailure {
                        if (uri == null) {
                            confirm("Downloads unavailable", "Try the Android file picker instead? Choose a local folder to keep the log on this headset.") {
                                pickLogFile(contents)
                            }
                        } else {
                            info("Could not save", "Check free space and access to that folder. Your log is still available in the preview.")
                        }
                    }
                }
            }
        }
    }

    private fun render(report: ScanReport) {
        body.removeAllViews()
        body.line("QUEST    /    BETA 3    /    OFFLINE", 14, mint)
        body.line("Root Cleanup", 30, white)
        card {
            val color = when {
                report.found > 0 -> "#FFAA94"
                report.uncertain > 0 -> amber
                else -> white
            }
            line(report.headline, 23, color)
            line("${report.found} found   •   ${report.uncertain} could not check", 18, white)
            line(report.summary)
            if (report.requested) {
                val resolved = report.elevated.values.count { it.result != Result.UNKNOWN }
                line("Protected paths verified with root • $resolved of ${protectedPaths.size}", 16, blue)
            }
            val minutes = SystemClock.elapsedRealtime() / 60000
            val uptime = if (minutes == 0L) "less than a minute" else "${minutes / 60} h ${minutes % 60} min"
            line("Time since boot at scan • $uptime", 15, blue)
        }
        body.action("Scan without root") { refresh(false) }
        body.action("Request root scan…", blue) {
            confirm("Use existing root access?",
                "A trusted su manager may ask for permission. Prefer one-time access. The manager may remember your decision.\n\n" +
                "This checks the user ID and, only if root is granted, four file paths under /data/adb. No file contents are read or changed. This cannot root your headset.\n\n" +
                "If you already removed your root tools, leave them uninstalled. You can cancel here or deny access.") {
                refresh(true)
            }
        }
        body.action("Permissions & log", "#C3D5E9") { showLog(report) }
        body.action("Game still blocking you?", "#C3D5E9") {
            info("After a full restart",
                "A game’s message alone cannot identify what remains. This app cannot inspect a game’s checks or bypass them.\n\n" +
                "Used Tiramisu? It uses SukiSU Nova. Review both app results below. If already removed, leave them uninstalled. Do not root again to run a test.\n\n" +
                "An inaccessible file can be present or absent. If nothing is found, send the game’s support team the error code, game build and what you removed. Ask them to review it before considering a reset.")
        }
        showRow(report.root)
        body.line("Root apps", 23, white)
        body.line("This profile only. Renamed or repackaged Magisk apps may be missed.")
        report.packages.sortedBy { priority(it) }.forEach { showRow(it) }
        val matches = report.files.filter { it.result == Result.YES }
        val unknowns = report.files.filter { it.result == Result.UNKNOWN }
        val absent = report.files.filter { it.result == Result.NO }
        body.line("File paths", 23, white)
        body.line("A file name alone cannot confirm root. Protected paths may be unreadable on any device.")
        matches.forEach { showRow(it) }
        unknowns.groupBy { it.advice }.forEach { (reason, entries) ->
            card {
                line("Could not check  •  ${entries.size}", 20, amber)
                line(reason)
                entries.forEach { line(it.detail, 16, white) }
            }
        }
        if (absent.isNotEmpty()) {
            card {
                line("Not found  •  ${absent.size}", 20, mint)
                val paths = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = View.GONE
                    absent.forEach { line(it.detail, 16, white) }
                }
                lateinit var toggle: Button
                action("Show these paths", blue) {
                    val show = paths.visibility != View.VISIBLE
                    paths.visibility = if (show) View.VISIBLE else View.GONE
                    toggle.text = if (show) "Hide these paths" else "Show these paths"
                }
                toggle = getChildAt(childCount - 1) as Button
                addView(paths)
            }
        }
        card {
            line("Removal steps", 22, white)
            line("1   Turn off Root on Boot in Tiramisu or Singularity if installed.\n2   Undo changes using your tool’s instructions. Uninstall the root apps you recognize.\n3   Power off completely, then turn the headset back on. Sleep won’t restart it.\n4   Open Root Cleanup and check again.")
            line("A normal app cannot delete system files without root. This app never deletes them.", 17, mint)
        }
        card {
            line("Still finding root?", 21, white)
            line("Ask Meta Support before resetting. An uncertain result alone is no reason to reset.")
            action("Read factory reset steps", amber) {
                info("Last resort • erases local data",
                    "Back up and verify your saves and files first. A reset removes accounts from this headset, apps and local data. It may not repair modified firmware.\n\nPower off. Hold Power and Volume Down until the boot menu appears. Use volume to highlight Factory Reset and Power to select. Confirm erase only if ready to lose local data.\n\nThis screen cannot reset your headset.")
            }
        }
        body.action("Back to top") { scroll.fullScroll(View.FOCUS_UP) }
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun priority(row: Finding) = when (row.result) {
        Result.YES -> 0
        Result.UNKNOWN -> 1
        Result.NO -> 2
    }

    private fun showRow(row: Finding) = card {
        line(row.name, 20, white)
        line(row.result.label, 19, when (row.result) {
            Result.YES -> "#FFAA94"
            Result.NO -> mint
            Result.UNKNOWN -> amber
        })
        line(row.detail)
        if (row.advice.isNotEmpty()) line(row.advice)
        if (row.result == Result.YES && row.detail in apps) {
            val label = if (canRequestRemoval()) "Uninstall ${row.name}…" else "App settings for ${row.name}…"
            action(label, "#FFC1AB") { remove(row) }
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
