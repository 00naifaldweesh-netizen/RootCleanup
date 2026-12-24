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
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private val mint = "#69ECD2"
    private val white = "#F4F8FF"
    private val muted = "#C0D2E6"
    private val amber = "#FFD490"
    private val blue = "#A9D2FF"
    private val warning = "#FFB49E"
    private val ink = "#081421"
    private val prefs by lazy { getSharedPreferences("beta", MODE_PRIVATE) }
    private val accepted get() = hasAgreement(prefs.getInt("terms", 0))
    private val saved get() = Snapshot.read(prefs.getString("before", null))
    private var report: ScanReport? = null
    private var timeAtScan = 0L
    private var boot: Int? = null
    private var busy = false
    private var guideStarted = false
    private var prepared = false
    private var page = "start"
    private val sessionLog = SessionLog()
    private var exportPending: String? = null
    private var exporting = false

    private fun dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
    private fun color(s: String) = Color.parseColor(s)
    private fun bootCount() = runCatching {
        Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrNull()?.takeIf { it >= 0 }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(color(ink))
            setOnApplyWindowInsetsListener { v, i ->
                @Suppress("DEPRECATION")
                v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop,
                    i.systemWindowInsetRight, i.systemWindowInsetBottom)
                i
            }
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(36))
        }
        scroll.addView(body)
        setContentView(scroll)
        if (accepted) home() else agreement()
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

    private fun LinearLayout.action(s: String, tint: String = mint, run: () -> Unit): Button {
        val b = Button(context).apply {
            text = s
            textSize = 18f
            isAllCaps = false
            minHeight = dp(60)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(color(ink))
            val shape = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(color(tint))
            }
            backgroundTintList = null
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(color("#44375B7A")), shape, null)
            filterTouchesWhenObscured = true
            setOnClickListener { if (isEnabled && isAttachedToWindow && !busy) run() }
        }
        addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        return b
    }

    private fun card(accent: String = "#29435A", content: LinearLayout.() -> Unit) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(19).toFloat()
                setColor(color("#122638"))
                setStroke(dp(1), color(accent))
            }
            content()
        }
        body.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun header(key: String, title: String) {
        page = key
        body.removeAllViews()
        val band = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply {
                setImageResource(applicationInfo.icon)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, dp(42), dp(42))
            line("   ROOT CLEANUP    /    BETA 4", 15, mint)
        }
        body.addView(band)
        body.line(title, 29, white)
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun confirm(title: String, message: String, label: String = "Continue", yes: () -> Unit) {
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton(label) { _, _ ->
                if (accepted && !busy && !isFinishing && !isDestroyed) yes()
            }.show()
        for (id in listOf(-1, -2)) d.getButton(id).apply {
            minHeight = dp(60)
            textSize = 17f
            filterTouchesWhenObscured = true
        }
    }

    private fun info(title: String, message: String) {
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Close", null).show()
        d.getButton(-1).apply { minHeight = dp(60); textSize = 18f }
    }

    private fun agreement() {
        val reviewing = accepted
        header("terms", "Beta Terms of Service")
        body.line("Version $TERMS_REVISION    •    Offline    •    Meta Quest", 15, blue)
        if (!reviewing) body.line("Read these terms before using Root Cleanup. No scan starts here.")
        card {
            for ((section, copy) in terms) { line(section, 20, white); line(copy) }
        }
        if (reviewing) {
            body.action("Done") { home() }
            body.action("Withdraw agreement…", warning) {
                confirm("Withdraw and exit?", "Erase your saved comparison, local agreement and this session log. Exported files and any root manager permission remain. Revoke grants separately in your manager.", "Withdraw") {
                    prefs.edit().clear().apply()
                    sessionLog.clear()
                    finishAndRemoveTask()
                }
            }
        } else {
            val check = CheckBox(this).apply {
                text = "I have read and agree to the beta terms."
                textSize = 18f
                minHeight = dp(68)
                setTextColor(color(white))
                buttonTintList = android.content.res.ColorStateList.valueOf(color(mint))
                filterTouchesWhenObscured = true
            }
            body.addView(check, -1, -2)
            val accept = body.action("Agree and continue") {
                if (check.isChecked) {
                    prefs.edit().putInt("terms", TERMS_REVISION).apply()
                    home()
                }
            }
            accept.isEnabled = false
            accept.alpha = .45f
            check.setOnCheckedChangeListener { _, yes ->
                accept.isEnabled = yes
                accept.alpha = if (yes) 1f else .45f
            }
            body.action("Decline and exit", blue) { finishAndRemoveTask() }
        }
    }

    private fun home() {
        if (!accepted) return agreement()
        header("home", "Root Cleanup")
        val before = saved
        if (before != null) {
            val state = restartSince(before.boot, bootCount())
            card(if (state == Restart.LATER) mint else amber) {
                line(state.label, 21, white)
                line("Your saved scan is ready. Check again without granting root or installing anything.")
                action("Scan and compare") { refresh(false) }
            }
        } else if (prefs.contains("before")) {
            body.line("Could not read the saved scan. You can replace it after a new scan.", 17, amber)
        }
        card(if (before == null) mint else blue) {
            line("GUIDED CLEANUP    /    ROOT REQUIRED", 14, mint)
            line("Check root access", 23, white)
            line("Use an existing root manager to inspect protected paths and start guided removal. This app cannot root your headset.")
            action("Request root scan…") { askRoot() }
        }
        if (before == null) card {
            line("Already removed root?", 21, white)
            line("Leave root tools uninstalled. Check visible apps and files. Some results may stay unknown.")
            action("Scan without root", blue) { refresh(false) }
        }
        report?.let { r ->
            body.action(if (guideStarted) "Resume guided cleanup" else "Last scan results", blue) {
                if (guideStarted) guide() else render(r)
            }
            body.action("Permissions & log", blue) { showLog(r) }
        }
        body.action("Removal & reset help", blue) { help() }
        body.action("Review beta terms", blue) { agreement() }
    }

    private fun askRoot() {
        confirm("Request existing root?", "Only continue if you already have a trusted root manager. Prefer one-time access. A saved grant may be used without another prompt.\n\nThe scan checks the user ID and four protected paths. It cannot install root or change files. Restart and uninstall actions require separate confirmation.\n\nIf you removed root, cancel and use the limited scan.", "Request") {
            refresh(true)
        }
    }

    private fun refresh(request: Boolean, resumeGuide: Boolean = false) {
        if (!accepted || busy) return
        if (!resumeGuide) { guideStarted = false; prepared = false }
        busy = true
        report = null
        header("busy", if (request) "Checking root access" else "Checking apps and files")
        body.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
        }, -1, dp(18))
        body.line(if (request) "Waiting up to 15 seconds for your manager…" else "No root permission requested.")
        worker.execute {
            val started = SystemClock.elapsedRealtime()
            val result = runCatching { scan(packageManager, request) }
            val at = SystemClock.elapsedRealtime()
            val count = bootCount()
            runOnUiThread {
                if (isDestroyed || isFinishing || !accepted) return@runOnUiThread
                busy = false
                val r = result.getOrNull()
                if (r == null) {
                    guideStarted = false
                    home()
                    info("Could not check", "The scan stopped unexpectedly. No new results were saved.")
                    return@runOnUiThread
                }
                report = r
                timeAtScan = at
                boot = count
                sessionLog.recordScan(r, at - started, canRequestRemoval(), comparison(r), timeAtScan)
                if (guideStarted) guide() else render(r)
            }
        }
    }

    private fun comparison(r: ScanReport) = saved?.let { Comparison(it, Snapshot.of(r, boot)) }

    private fun saveBefore(r: ScanReport, done: () -> Unit) {
        val replacing = prefs.contains("before")
        confirm(if (replacing) "Replace the saved scan?" else "Save this scan?",
            "Keep the results for root, five app IDs, fixed file paths and Android’s boot count in private app storage. This stays until you clear or replace it. A new scan never overwrites it automatically.",
            if (replacing) "Replace" else "Save") {
            val data = Snapshot.of(r, boot).encode()
            busy = true
            worker.execute {
                val success = prefs.edit().putString("before", data).commit()
                runOnUiThread {
                    busy = false
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    if (success) { sessionLog.note(Event.SAVE); done() }
                    else info("Save failed", "Storage did not confirm the write. Do not rely on this comparison after a restart.")
                }
            }
        }
    }

    private fun compareScreen(r: ScanReport) {
        val c = comparison(r) ?: return render(r)
        header("compare", "Before and after")
        card {
            line(c.restart.label, 22, white)
            line(c.detail)
            line("Of the earlier matches", 20, white)
            line("${c.seenAgain} found again    •    ${c.noLongerSeen} not found now    •    ${c.hiddenNow} could not check now")
        }
        body.line("Saved scan  →  Current scan", 21, white)
        body.line("A change in permissions may change what is visible. Only fixed checks are compared.")
        for (row in c.important) card {
            line(row.name, 18, white)
            line(row.summary, 17, statusColor(row.now))
            if (row.before == Result.YES && row.now == Result.UNKNOWN)
                line("Previously found. Removal is unverified.")
            if (c.restart == Restart.LATER && row.before == Result.YES && row.now == Result.YES)
                line("Seen on both boots. It could have stayed or come back.")
        }
        body.line("${c.rows.size - c.important.size} other checks were not found both times.")
        body.action("Back to results") { render(r) }
        body.action("Clear saved scan…", warning) {
            confirm("Clear comparison?", "Remove the private saved scan. Existing session logs and exported files are separate.", "Clear") {
                prefs.edit().remove("before").apply()
                render(r)
            }
        }
    }

    private fun statusColor(result: Result) = when (result) {
        Result.YES -> warning
        Result.NO -> mint
        Result.UNKNOWN -> amber
    }

    private fun render(r: ScanReport) {
        header("results", "Scan results")
        val c = comparison(r)
        val tint = if (r.found > 0) warning else if (r.uncertain > 0) amber else blue
        card(tint) {
            line(if (r.requested) "ROOT SCAN" else "LIMITED SCAN", 14, blue)
            line(r.headline, 22, tint)
            line("${r.found} found    •    ${r.uncertain} could not check", 18, white)
            line(r.summary)
            if (r.requested) {
                val resolved = r.elevated.values.count { it.result != Result.UNKNOWN }
                line("Protected paths verified with root    $resolved of ${protectedPaths.size}", 16, blue)
            }
            line("Time since boot at scan    ${uptimeText(timeAtScan)}", 15, blue)
        }
        if (canGuide(accepted, r)) {
            body.action("Start guided cleanup") {
                if (canGuide(accepted, r)) {
                    guideStarted = true
                    prepared = false
                    sessionLog.note(Event.GUIDE)
                    guide()
                }
            }
        } else {
            body.line(if (r.requested) r.root.detail else "Guided cleanup needs a successful root scan. Keep root tools uninstalled if you already removed them.", 17, amber)
        }
        if (c != null) {
            card {
                line(c.restart.label, 21, white)
                line(c.detail)
                action("Compare scans", mint) { compareScreen(r) }
            }
        }
        if (!canGuide(accepted, r)) body.action("Request root scan…", blue) { askRoot() }
        body.action("View all checks", blue) { details(r) }
        body.action("Permissions & log", blue) { showLog(r) }
        val found = (r.packages + r.files).filter { it.result == Result.YES }
        if (found.isNotEmpty()) {
            body.line("What was found", 22, white)
            found.forEach { row -> card {
                line(row.name, 20, white)
                line(row.detail, 17, warning)
                if (row.detail !in apps) action("Removal guidance", blue) { info(row.detail, row.advice) }
                else line(row.advice)
            } }
        }
        body.action(if (c == null) "Save for comparison…" else "Replace saved scan…", blue) {
            saveBefore(r) { compareScreen(r) }
        }
        body.action("Removal & reset help", blue) { help() }
        body.action("Scan without root", blue) { refresh(false) }
        body.action("Home") { home() }
    }

    private fun details(r: ScanReport) {
        header("details", "All checks")
        body.action("Back to results") { render(r) }
        showRow(r.root)
        body.line("Root apps", 23, white)
        body.line("This profile only. Renamed or repackaged Magisk apps may be missed.")
        r.packages.sortedBy { priority(it) }.forEach { showRow(it) }
        body.line("Files and links", 23, white)
        body.line("A symbolic link points to another location. The scan does not follow it. A path alone cannot confirm root. Android may protect paths even on an unmodified headset.")
        r.files.filter { it.result == Result.YES }.forEach { showRow(it) }
        r.files.filter { it.result == Result.UNKNOWN }.groupBy { it.advice }.forEach { (reason, rows) ->
            card {
                line("Could not check  •  ${rows.size}", 20, amber)
                line(reason)
                rows.forEach { line(it.detail, 16, white) }
            }
        }
        val absent = r.files.filter { it.result == Result.NO }
        if (absent.isNotEmpty()) card {
            line("Not found  •  ${absent.size}", 20, mint)
            absent.forEach { line(it.detail, 16, white) }
        }
        body.action("Back to results") { render(r) }
    }

    private fun priority(row: Finding) = when (row.result) {
        Result.YES -> 0
        Result.UNKNOWN -> 1
        Result.NO -> 2
    }

    private fun showRow(row: Finding) = card {
        line(row.name, 20, white)
        line(row.result.label, 19, statusColor(row.result))
        line(row.detail)
        if (row.advice.isNotEmpty()) line(row.advice)
        if (row.result == Result.YES && row.detail in apps) {
            action("Android app settings…", blue) {
                confirm("Review ${row.name}?", "This opens Android settings. If you choose to uninstall, follow your tool’s instructions first. Uninstalling may erase app data and leave root active. You can go back without making changes.", "Open") {
                    try {
                        val uri = Uri.fromParts("package", row.detail, null)
                        @Suppress("DEPRECATION")
                        startActivityForResult(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri), 11)
                    } catch (_: RuntimeException) {
                        info("App settings unavailable", "Try the app’s menu in Unknown Sources.")
                    }
                }
            }
        }
    }

    private fun openManager(row: Finding) {
        if (!guideStarted || row.result != Result.YES || row.detail !in apps) return
        confirm("Open ${row.name}?", "Only continue if this is the manager you installed and trust. Check its settings and return here. Root Cleanup cannot verify a publisher by package name or see your changes.", "Open") {
            try {
                val intent = checkNotNull(packageManager.getLaunchIntentForPackage(row.detail))
                check(intent.component?.packageName == row.detail)
                startActivity(intent)
                sessionLog.note(Event.MANAGER)
            } catch (_: RuntimeException) {
                info("Could not open", "Try its icon in Unknown Sources. No changes have been made here.")
            }
        }
    }

    private fun guide() {
        val r = report ?: return home()
        if (!guideStarted || !accepted) return home()
        val matches = r.packages.filter { it.result == Result.YES }
        header("guide", "Guided cleanup")
        body.line(if (r.requested) "Root was verified at the start of this guide. Each change needs your approval."
            else "Limited rescan after an app check. Current root access is unknown. Check the visible apps below.")
        if (saved == null) {
            card(blue) {
                line("Save a starting point", 21, white)
                line("Save a private copy of the scan so you can see what changes after restarting.")
                action("Save for comparison…", blue) { saveBefore(r) { guide() } }
            }
        } else card {
            line("Comparison saved", 20, mint)
            line("The next scan will be compared with your saved results.")
            line(restartSince(saved?.boot, boot).label, 16, blue)
            action("Replace with this scan…", blue) { saveBefore(r) { guide() } }
        }
        card(if (!prepared) mint else "#29435A") {
            line("01    Prepare", 22, white)
            line("Turn off Root on Boot in Tiramisu or Singularity if present. Undo tweaks using your tool’s instructions. Revoke any saved grant for Root Cleanup before removing a manager.")
            line("If your tools are already gone, leave them uninstalled. Use the power menu if root is unavailable.")
            matches.forEach { row ->
                line(row.advice)
                action("Open ${row.name}…", blue) { openManager(row) }
            }
            val check = CheckBox(context).apply {
                text = "I reviewed these steps and turned off Root on Boot where available."
                setTextColor(color(white))
                minHeight = dp(66)
                textSize = 17f
                isChecked = prepared
                buttonTintList = android.content.res.ColorStateList.valueOf(color(mint))
                filterTouchesWhenObscured = true
            }
            addView(check, -1, -2)
            check.setOnCheckedChangeListener { _, yes ->
                prepared = yes
                if (yes) sessionLog.note(Event.READY)
                guide()
            }
        }
        if (prepared) {
            card(mint) {
                line("02    Remove recognized apps", 21, white)
                if (matches.isEmpty()) {
                    line("No recognized root apps are currently visible. This does not verify their files or active root.")
                } else {
                    line("Check the app name and package. Android asks before uninstalling. A limited scan follows each request.")
                    matches.forEach { row ->
                        line(row.detail, 16, blue)
                        val label = if (canRequestRemoval()) "Uninstall ${row.name}…" else "Settings for ${row.name}…"
                        action(label, warning) { remove(row) }
                    }
                }
                action("Recheck visible apps", blue) { refresh(false, true) }
            }
            val markers = r.files.filter { it.result == Result.YES }
            if (markers.isNotEmpty()) card {
                line("Files to review", 20, white)
                markers.groupBy { it.advice }.forEach { (advice, rows) ->
                    rows.forEach { line(it.detail, 16, blue) }
                    line(advice)
                }
            }
            card {
                line("03    Fully restart", 21, white)
                line("Save your work first. Hold Power and choose Restart, or power off and back on. Sleep won’t do this. A normal restart can end a temporary root session.")
                line("If root is still available, you can request a normal Android restart. This may ask your manager for a new grant.")
                action("Request restart with root…", amber) { confirmRestart() }
            }
            card {
                line("04    Check again", 21, white)
                line("After boot, open Root Cleanup and scan without root. Compare with your saved scan. Anything that could not be checked is still unknown.")
            }
        } else body.line("Confirm the preparation steps to see uninstall and restart options.", 17, amber)
        body.action("Permissions & log", blue) { showLog(r) }
        body.action("End guide", blue) { guideStarted = false; prepared = false; render(r) }
        if (prepared) {
            val removeCard = body.getChildAt(5)
            scroll.post { if (page == "guide" && removeCard != null) scroll.scrollTo(0, removeCard.top) }
        }
    }

    private fun confirmRestart() {
        if (!guideStarted || !prepared || !accepted || busy) return
        if (exporting || exportPending != null) {
            info("Save in progress", "Finish saving the log before restarting.")
            return
        }
        confirm("Restart this headset now?", "All apps will close. You may lose unsaved work and the in-memory log. Save a comparison first if needed.\n\nThis will ask for root again and request one normal reboot. It cannot confirm removal. Use the power menu instead if you already revoked access.", "Restart") {
            if (!guideStarted || !prepared || busy || exporting) return@confirm
            busy = true
            header("busy", "Restart requested")
            body.line("Waiting for Android. If it does not restart, use the headset power menu.")
            sessionLog.note(Event.RESTART)
            worker.execute {
                requestRestart()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    sessionLog.note(Event.RESTART_UNKNOWN)
                    guide()
                    info("Restart unverified", "If the headset stays on, use Power and choose Restart. No second request will be made automatically.")
                }
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun remove(row: Finding) {
        if (!accepted || !prepared || !guideStarted || busy) return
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
        if (!accepted) return
        if (code == 11) refresh(false)
        if (code == 10 && guideStarted) {
            sessionLog.note(Event.RETURN)
            refresh(false, true)
        }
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
            line("Up to 8 events stay in memory. Saving a comparison stores results separately on this headset. Saving a log exports a file. No internet, device identifiers or system logs.")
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

    private fun help() {
        header("help", "Removal and help")
        card {
            line("Removing root", 21, white)
            line("1   Turn off Root on Boot where available. Follow the removal instructions for your exact root tool and headset.")
            line("2   Revoke saved grants. Use guided cleanup or Android settings to uninstall only the root apps you recognize.")
            line("3   Turn the headset fully off and on. Open Root Cleanup again and scan without root. Compare with your saved scan.")
            line("A normal app cannot delete system files without root. Even with permission, this app never deletes system files or flashes a boot image.", 17, mint)
        }
        card {
            line("Game still blocking you?", 21, white)
            line("A warning cannot identify which check failed. Send the game’s support team the code, build, headset model, what you removed and whether you restarted. Avoid sharing pairing codes or private details.")
            line("Do not reinstall root to check. This app cannot inspect or bypass game checks.")
        }
        card {
            line("If root is still found", 21, white)
            line("Ask the tool’s maintainer or Meta Support first. A blocked check alone is no reason to reset.")
            action("Read factory reset steps", amber) {
                info("Last resort • erases local data", "Back up and verify files and saves first. A factory reset erases accounts from this headset, apps and local data. It may leave modified firmware unchanged. Charge to at least 50%.\n\nPower off. Hold Power and Volume Down until the boot menu appears. Highlight Factory Reset with the volume buttons and use Power to select it. Confirm only if ready to erase the data.\n\nThis screen cannot reset your headset.")
            }
        }
        body.action("Home") { home() }
    }

    @Deprecated("Platform navigation for legacy builds")
    override fun onBackPressed() {
        if (busy) return
        when {
            !accepted || page == "home" -> finish()
            page == "details" || page == "compare" -> report?.let { render(it) } ?: home()
            else -> home()
        }
    }
    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
