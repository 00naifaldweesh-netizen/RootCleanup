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
    private val mint = "#68F2D4"
    private val white = "#F4F8FF"
    private val muted = "#BED0E5"
    private val amber = "#FFD490"
    private val blue = "#A9D2FF"
    private val warning = "#FFB49E"
    private val ink = "#0B1425"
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
        val secondary = tint == blue
        val b = Button(context).apply {
            text = s
            textSize = 18f
            isAllCaps = false
            minHeight = dp(60)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(color(if (secondary) "#CBE2FF" else ink))
            setTypeface(null, android.graphics.Typeface.BOLD)
            val shape = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(color(if (secondary) "#233C57" else tint))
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

    private fun card(accent: String = "#2C4662", content: LinearLayout.() -> Unit) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(19).toFloat()
                setColor(color("#14263B"))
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
            }, dp(34), dp(34))
            line("  NBD ROOT CLEANUP", 15, mint)
            (getChildAt(1) as TextView).apply {
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            line(" 2.0  /  BETA 6 ", 14, blue)
        }
        body.addView(band)
        body.line(title, 27, white)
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
        if (!reviewing) body.line("Read these terms before using NBD Root Cleanup Beta. No scan starts here.")
        card {
            for ((section, copy) in terms) { line(section, 20, white); line(copy) }
        }
        if (reviewing) {
            body.action("Done") { more() }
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

    // Compact section rows keep the entire surface tappable, including the status.
    private fun route(title: String, detail: String = "", status: Result? = null, open: () -> Unit) {
        val tile = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = listOfNotNull(title, status?.label, detail).joinToString(". ")
            filterTouchesWhenObscured = true
            minimumHeight = dp(59)
            setPadding(dp(14), dp(8), dp(13), dp(8))
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(color("#424AAAFF")),
                GradientDrawable().apply {
                    setColor(color("#16283E"))
                    cornerRadius = dp(16).toFloat()
                }, null)
            val copy = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                val label = if (status == null) title else "$title   ·   ${status.label}"
                line(label, 17, if (status == null) white else statusColor(status))
                (getChildAt(0) as TextView).setTypeface(null, android.graphics.Typeface.BOLD)
                if (detail.isNotBlank()) line(detail, 15)
            }
            addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
            line("  ›", 25, blue)
            setOnClickListener { if (accepted && !busy && isAttachedToWindow) open() }
        }
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
    }

    private fun home() {
        if (!accepted) return agreement()
        val before = saved
        header("home", if (before == null) "Check your headset" else "Check again")
        card {
            if (before != null) line(restartSince(before.boot, bootCount()).label, 20, blue)
            line("Check visible apps in this profile and search ${areas.size} system folders. Nothing is changed.", 18, white)
            line("No root or shared storage access requested.", 16)
            action(if (before == null) "Scan headset" else "Scan and compare") { refresh(false) }
        }
        if (before == null && prefs.contains("before")) body.line("Could not read the saved scan. You can replace it after a new scan.", 16, amber)
        report?.let { r -> route("Last scan results") { render(r) } }
        route("Scan options", "Include shared files or use existing root") { deepOptions() }
        route("Help & beta terms") { more() }
        body.line("Already removed root? Leave it uninstalled. A scan can miss renamed Magisk apps.", 16)
    }

    private fun more() {
        header("more", "Help & beta terms")
        route("Removal & reset help") { help() }
        route("Review beta terms") { agreement() }
        report?.let { r -> route("Permissions & log") { showLog(r) } }
        body.action("Home", blue) { home() }
    }

    private fun deepOptions(fromSettings: Boolean = false) {
        if (!accepted) return
        header("options", "Scan options")
        body.line("Apps and system folders are always checked. Add only what you need.", 17, white)
        val canRead = storageGranted()
        val storage = option("Check shared files & APKs", canRead)
        if (canRead) {
            body.line("Checks file names and APK IDs, including Downloads. All files access is on.", 16)
        } else {
            body.line(if (fromSettings) "Access is still off. You can continue without it." else "Optional. Android requires All files access.", 16)
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            body.action(if (canRead) "Manage files access…" else "Allow files access…", blue) {
                confirm("Open Android settings?", "All files access allows broad reading and writing of shared files. It cannot unlock protected system files. Turn it off after use.\n\nReturn here and select Check shared files & APKs to include them.", "Open") {
                    storageSettings()
                }
            }
        } else body.line("Shared scanning requires Android 11 or newer.", 16, amber)
        val root = option("Use existing root", true)
        body.line("Only if a trusted manager is still installed. Never reinstall root for this test.", 16)
        val run = body.action("Scan headset") {
            val useFiles = storage.isChecked
            val useRoot = root.isChecked
            val scope = if (useFiles) "Include shared file names and APK IDs." else "Skip shared files."
            val power = if (useRoot) "Ask your existing manager to check root and protected files. It may reuse a saved grant. Prefer one-time access." else "No root request. Protected files may be inaccessible."
            confirm(if (useRoot) "Request existing root?" else "Start scan?", "Check visible apps and system folders. $scope\n\n$power\n\nNothing will be removed.", if (useRoot) "Request root" else "Scan") {
                refresh(useRoot, shared = useFiles)
            }
        }
        root.setOnCheckedChangeListener { _, on -> run.text = if (on) "Review root request…" else "Scan headset" }
        body.action(if (report == null) "Home" else "Back to results", blue) { backToReport() }
    }


    private fun option(label: String, available: Boolean): CheckBox {
        val check = CheckBox(this).apply {
            text = label
            isChecked = false
            isEnabled = available
            setTextColor(color(if (available) white else muted))
            textSize = 18f
            minHeight = dp(64)
            filterTouchesWhenObscured = true
            buttonTintList = android.content.res.ColorStateList.valueOf(color(if (available) mint else muted))
        }
        body.addView(check, -1, -2)
        return check
    }

    @Suppress("DEPRECATION")
    private fun storageSettings() {
        try {
            startActivityForResult(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.fromParts("package", packageName, null)), 31)
        } catch (_: RuntimeException) {
            try {
                startActivityForResult(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 31)
            } catch (_: RuntimeException) {
                info("Settings unavailable", "This headset did not open the All files access screen. You can still scan apps and system folders. Check Downloads manually in Files.")
            }
        }
    }


    private fun listApps(r: ScanReport, group: Int = 0, query: String = "", start: Int = 0) {
        val inv = r.deep?.inventory ?: return render(r)
        val rows = inv.select(group, query).filter { group != 0 || it.id !in apps }
        val labels = listOf("Possible matches", "User apps", "System apps", "All apps")
        header("apps", labels[group])
        body.line("Current profile    •    ${rows.size} shown", 16, blue)
        body.action("Back to results", blue) { render(r) }
        if (group != 0) {
            val input = EditText(this).apply {
                hint = "App or package name"
                setText(query)
                isSingleLine = true
                isSaveEnabled = false
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                minHeight = dp(56)
                setTextColor(color(white))
                setHintTextColor(color(muted))
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            body.addView(input, -1, -2)
            body.action("Search all apps") { listApps(r, 3, input.text.toString().trim().take(128)) }
            body.action("Change list…", blue) {
                AlertDialog.Builder(this).setTitle("Show apps").setItems(labels.toTypedArray()) { _, choice ->
                    listApps(r, choice)
                }.setNegativeButton("Cancel", null).show()
            }
        } else route("Browse all apps") { listApps(r, 3) }
        body.line("Renamed Magisk apps may be missed.", 16, amber)
        if (inv.partial) body.line("Could not check every app.", 17, amber)
        if (rows.isEmpty()) body.line("No matches in this list. You can search all listed apps or change the list.")
        if (group == 0) body.line("A name or permission alone cannot confirm root. This list is read-only.")
        rows.drop(start).take(8).forEach { row ->
            card {
                line(row.label, 20, white)
                line(row.id, 16, blue)
                line((if (row.system) "System or protected" else "User app") + if (row.disabled) "    •    Disabled" else "", 16)
                row.reason?.let { line(it, 17, if (row.id in apps) warning else amber) }
                if (row.id in apps) line(packageFinding(row.id, Result.YES).advice)
                if (row.removable(packageName) && group == 0) {
                    line("This could be an ordinary app. If you know it is a root tool, use Browse all apps and search its ID.", 16, amber)
                } else if (row.removable(packageName)) {
                    action(if (row.id !in apps) "Review removal…" else if (canRequestRemoval()) "Uninstall app…" else "Review in settings…", if (row.id in apps) warning else blue) {
                        confirmApp(r, row)
                    }
                } else line("Read-only. Do not remove system components.", 16, amber)
            }
        }
        paginate(start, rows.size) { listApps(r, group, query, it) }
        body.action("Back to results", blue) { render(r) }
    }

    private fun paginate(start: Int, size: Int, open: (Int) -> Unit) {
        if (size <= 8) return
        body.line("${start + 1}–${minOf(start + 8, size)} of $size")
        if (start + 8 < size) body.action("Next 8") { open(start + 8) }
        if (start > 0) body.action("Previous 8", blue) { open(start - 8) }
    }

    @Suppress("DEPRECATION")
    private fun confirmApp(r: ScanReport, item: InstalledApp) {
        if (r !== report || r.deep?.inventory?.entries?.contains(item) != true || !item.removable(packageName)) return
        confirm("Review this uninstall", "${item.id}\n${item.label}\n\nOnly continue if you recognize this app. Matches can be wrong. First turn off Root on Boot where available and follow your tool’s removal instructions. Uninstalling can erase app data and leave root active. Returning starts a new scan without root or shared storage.", "Continue") {
            val current = currentApp(item.id)
            if (report !== r || current != item || !current.removable(packageName)) {
                info("App changed", "Could not verify the same user app. Run a new scan.")
                return@confirm
            }
            val uri = Uri.fromParts("package", item.id, null)
            val intent = if (canRequestRemoval()) Intent.ACTION_UNINSTALL_PACKAGE else Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            try {
                startActivityForResult(Intent(intent, uri), 32)
                sessionLog.note(Event.APP_REQUEST)
            } catch (_: RuntimeException) {
                try { startActivityForResult(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri), 32) }
                catch (_: RuntimeException) { info("Request unavailable", "Use Android settings or the app menu in Unknown Sources. Then scan again.") }
            }
        }
    }

    private fun folders(r: ScanReport, start: Int = 0) {
        val d = r.deep ?: return details(r)
        header("folders", "System folders")
        body.action("Back to results", blue) { render(r) }
        val o = Overview(r, false)
        val hits = o.paths
        body.line(o.fileNote, 17, white)
        body.line("A normal app cannot delete system files without root. These results are read-only even with root.", 16, amber)
        if (o.pathUnknown > 0 || o.incompleteFolders > 0) body.line("Could not check everything. Access may be blocked, a folder missing or the search interrupted.", 16)
        hits.drop(start).take(8).forEach { path -> card {
            line("Found", 19, warning)
            line(path, 17, white)
            line(pathGuide(path))
        } }
        paginate(start, hits.size) { folders(r, it) }
        route("View all checks", "See each fixed path, including blocked checks") { details(r) }
        card {
            line("Folder coverage", 21, white)
            d.areas.forEach {
                line(it.path, 18, white)
                line(it.status.label + (if (it.hits.isNotEmpty()) "    •    ${it.hits.size} paths" else ""), 17, statusColor(it.status))
                if (!it.complete && it.hits.isNotEmpty()) line("Could not check everything.", 16, amber)
            }
            line("Names searched", 20, white)
            line(markers.joinToString(", "), 16)
        }
        body.action("Removal & reset help", blue) { help() }
        body.action("Back to results") { render(r) }
    }

    private fun sharedFiles(r: ScanReport, start: Int = 0) {
        val s = r.deep?.shared ?: return render(r)
        header("shared", "Shared files")
        body.action("Back to results", blue) { render(r) }
        body.line("Deleting an installer won’t uninstall an app or turn off root.", 17, white)
        val groups = Overview(r, false).ids
        groups.forEach { (id, rows) ->
            body.line("${apps.getValue(id)}   ·   ${rows.size} " + if (rows.size == 1) "installer" else "installers", 17, blue)
        }
        if (s.partial) body.line("Could not check everything. Access may be blocked, an APK unreadable or a size or time limit reached.", 17, amber)
        if (s.files.isEmpty()) body.line("No matches in the files checked.")
        s.files.sortedBy { it.id ?: "~" }.drop(start).take(8).forEach { row -> card {
            line(if (row.id in apps) apps.getValue(row.id!!) else "Possible name match", 20, white)
            line(readable(row.relative), 17, blue)
            row.id?.let { line(readable(it), 16) }
            if (row.deletable) {
                line(android.text.format.Formatter.formatFileSize(this@MainActivity, row.size), 16)
                action("Delete installer…", warning) { askDelete(r, row) }
            } else line("Review in Files. A name alone cannot identify a root tool. Keep anything you do not recognize.")
        } }
        paginate(start, s.files.size) { sharedFiles(r, it) }
        body.line("Primary shared storage only. Skips private app data, Android/data, Android/obb and links.", 16)
        body.action("Scan options & permissions", blue) { deepOptions() }
        body.action("Back to results") { render(r) }
    }

    private fun askDelete(r: ScanReport, row: Download) {
        if (!row.deletable || report !== r || r.deep?.shared?.files?.contains(row) != true) return
        confirm("Delete this APK permanently?", "${row.relative}\n${row.id}\n${row.size} bytes\n\nOnly this installer will be deleted. This cannot be undone. No app will be uninstalled.", "Delete") {
            if (report !== r) return@confirm
            busy = true
            header("busy", "Verifying installer")
            worker.execute {
                val ok = deleteInstaller(packageManager, row)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    if (ok) {
                        sessionLog.note(Event.INSTALLER)
                        val shared = r.deep.shared
                        val updated = r.copy(deep = r.deep.copy(shared = shared.copy(files = shared.files - row)))
                        report = updated
                        if (updated.deep!!.shared!!.files.isEmpty()) render(updated) else sharedFiles(updated)
                        info("Installer deleted", "Only the selected download was removed. Installed apps and root access are unchanged.")
                    } else {
                        sharedFiles(r)
                        info("Could not delete", "The installer changed, access was blocked or verification failed. Check in Files and run a new scan.")
                    }
                }
            }
        }
    }


    private fun refresh(request: Boolean, resumeGuide: Boolean = false, shared: Boolean = false) {
        if (!accepted || busy) return
        if (!resumeGuide) { guideStarted = false; prepared = false }
        busy = true
        report = null
        header("busy", "Scanning headset")
        body.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
        }, -1, dp(18))
        body.line("Reading installed apps…")
        val stage = body.getChildAt(body.childCount - 1) as TextView
        body.line("This may take a minute. Nothing will be changed.")
        worker.execute {
            val started = SystemClock.elapsedRealtime()
            val result = runCatching {
                expandedScan(request, shared) { message ->
                    runOnUiThread { if (!isDestroyed && busy) stage.text = message }
                }
            }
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
            "Keep the results for root, seven app IDs, fixed file paths and Android’s boot count in private app storage. This stays until you clear or replace it. A new scan never overwrites it automatically.",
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

    private fun backToReport() {
        report?.let { render(it) } ?: home()
    }

    private fun render(r: ScanReport) {
        val o = Overview(r, saved != null)
        val d = r.deep
        header("results", "Scan results")
        val tint = when {
            r.root.result == Result.YES || o.known.isNotEmpty() -> warning
            o.paths.isNotEmpty() || o.possible.isNotEmpty() || o.downloads.isNotEmpty() -> blue
            else -> amber
        }
        card(tint) {
            line(o.title, 21, white)
            line(o.note)
            when (o.next) {
                Next.GUIDE -> action("Start guided cleanup") {
                    if (canGuide(accepted, r) && r === report) {
                        guideStarted = true
                        prepared = false
                        guideStep = 1
                        sessionLog.note(Event.GUIDE)
                        guide()
                    }
                }
                Next.APPS -> action("Review installed tools") { reviewTools(r) }
                Next.PATHS -> action("Review file matches") { folders(r) }
                Next.CLUES -> action("Review possible matches") { listApps(r) }
                Next.DOWNLOADS -> action("Review shared files") { sharedFiles(r) }
                Next.COMPARE -> action("Compare scans") { compareScreen(r) }
                Next.HELP -> action("What should I do?") { help() }
            }
        }
        route("Root access", o.rootNote, r.root.result) { rootInfo(r) }
        route("Known apps", o.appNote + if (o.known.isNotEmpty() && o.possible.isNotEmpty())
            "  ·  ${o.possible.size} other clues" else "", o.appStatus) {
            if (o.known.isNotEmpty()) reviewTools(r)
            else if (d != null) listApps(r, if (o.possible.isEmpty()) 3 else 0) else details(r)
        }
        route("System files", o.fileNote, o.fileStatus) { folders(r) }
        route("Shared files", o.storageNote + if (o.storage?.partial == true && o.downloads.isNotEmpty()) "  ·  Partial scan" else "",
            o.storageStatus) { if (o.storage == null) deepOptions() else sharedFiles(r) }
        if (o.appUnknown && (o.known.isNotEmpty() || o.possible.isNotEmpty())) body.line("Could not check every app.", 16, amber)
        if (saved != null && o.next != Next.COMPARE) route("Compare scans", comparison(r)!!.restart.label) { compareScreen(r) }
        route("Details & log", "All checks, comparison and help") { tools(r) }
        body.action("Home", blue) { home() }
    }

    private fun tools(r: ScanReport) {
        header("tools", "Details & log")
        body.line("Time since boot at scan    ${uptimeText(timeAtScan)}", 16, blue)
        route("View all checks", "Root, known apps and individual paths") { details(r) }
        r.deep?.let { d ->
            route("Browse all apps", "${d.inventory.entries.size} listed  ·  ${d.inventory.entries.count { it.system }} system") { listApps(r, 3) }
        }
        route("Permissions & log") { showLog(r) }
        route(if (saved == null) "Save for comparison…" else "Replace saved scan…") { saveBefore(r) { compareScreen(r) } }
        route("Scan options") { deepOptions() }
        route("Removal & reset help") { help() }
        body.action("Back to results", blue) { render(r) }
    }

    private fun rootInfo(r: ScanReport) {
        header("root", "Root access")
        card {
            line(r.root.result.label, 21, statusColor(r.root.result))
            line(r.root.detail)
            if (r.requested) {
                val checked = r.elevated.values.count { it.result != Result.UNKNOWN }
                line("Protected paths checked with root    $checked of ${protectedPaths.size}", 16, blue)
            }
        }
        body.line("A skipped or blocked test leaves root access unknown. Other apps may have different access.")
        body.line("Already removed root? Leave it uninstalled. Do not root again just to check.", 17, amber)
        body.action("Back to results") { render(r) }
        body.action("Scan options", blue) { deepOptions() }
    }

    private fun reviewTools(r: ScanReport) {
        val o = Overview(r, false)
        header("known", "Installed tools")
        body.line("Turn off Root on Boot first. Remove only tools you installed and recognize.", 17, white)
        o.known.forEach { id ->
            val row = packageFinding(id, Result.YES)
            val entry = r.deep?.inventory?.entries?.find { it.id == id }
            card {
                line(row.name, 21, white)
                line(row.detail, 16, blue)
                line(row.advice)
                when {
                    entry == null -> action("Review app details", blue) { details(r) }
                    entry.removable(packageName) -> action(if (canRequestRemoval()) "Uninstall ${row.name}…" else "Settings for ${row.name}…", warning) {
                        confirmApp(r, entry)
                    }
                    else -> line("Read-only. Android marks this app as protected.", 17, amber)
                }
            }
        }
        if (o.possible.isNotEmpty()) route("Review possible matches", "A permission or name alone cannot identify a manager.") { listApps(r) }
        body.line("After removal, fully restart and scan again. Renamed Magisk apps can be missed.")
        body.action("Back to results", blue) { render(r) }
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
        confirm("Open ${row.name}?", "Only continue if this is the manager you installed and trust. Check its settings and return here. NBD Root Cleanup Beta cannot verify a publisher by package name or see your changes.", "Open") {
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

    private var guideStep = 1

    private fun guide() {
        val r = report ?: return home()
        if (!guideStarted || !accepted) return home()
        val matches = r.packages.filter { it.result == Result.YES }
        if (!prepared) guideStep = 1
        header("guide", when (guideStep) {
            1 -> "Turn off Root on Boot"
            2 -> "Review root apps"
            else -> "Restart and recheck"
        })
        body.line("STEP $guideStep OF 3", 15, mint)
        val steps = LinearLayout(this)
        for (i in 1..3) steps.addView(View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(color(if (i <= guideStep) mint else "#344861"))
            }
        }, LinearLayout.LayoutParams(0, dp(5), 1f).apply { marginEnd = dp(5) })
        body.addView(steps)
        when (guideStep) {
            1 -> {
                card {
                    line("Open your trusted tool and disable Root on Boot if available. Follow its removal instructions and undo your tweaks.", 17, white)
                    matches.forEach { row -> action("Open ${row.name}…", blue) { openManager(row) } }
                    line("Revoke saved grants for NBD Root Cleanup Beta before removing a manager. Leave missing tools uninstalled.")
                }
                val check = option("I reviewed these steps and turned off Root on Boot where available.", true)
                val next = body.action("Next – review apps") {
                    if (check.isChecked) {
                        prepared = true
                        sessionLog.note(Event.READY)
                        guideStep = 2
                        guide()
                    }
                }
                next.isEnabled = false
                next.alpha = .45f
                check.setOnCheckedChangeListener { _, on ->
                    next.isEnabled = on
                    next.alpha = if (on) 1f else .45f
                }
                if (saved == null) route("Save for comparison…", "Optional. Compare fixed checks after restarting.") { saveBefore(r) { guide() } }
                else body.line("A comparison is saved.", 16, blue)
            }
            2 -> {
                if (!r.requested) body.line("Rechecked without root. Active root is unknown.", 16, amber)
                if (matches.isEmpty()) body.line("No known root apps are visible. Renamed apps may be missed. Root can remain active until you fully restart.", 18, white)
                else body.line("Only uninstall tools you recognize. Android may erase their data. After each request, apps are checked again without root.")
                matches.forEach { row ->
                    val item = r.deep?.inventory?.entries?.find { it.id == row.detail }
                    card {
                        line(row.name, 21, white)
                        line(row.detail, 16, blue)
                        line(row.advice)
                        if (item != null && !item.removable(packageName)) line("Read-only. Protected app.", 17, amber)
                        else action(if (canRequestRemoval()) "Uninstall ${row.name}…" else "Settings for ${row.name}…", warning) { remove(row) }
                    }
                }
                body.action("Next – restart instructions") { guideStep = 3; guide() }
                body.action("Recheck visible apps", blue) { refresh(false, true) }
            }
            else -> {
                card {
                    line("Save your work. Hold Power and choose Restart, or turn the headset fully off and back on. Sleep won’t do this.", 18, white)
                    line("After startup, open NBD Root Cleanup Beta. Scan without root and compare any saved results.")
                    if (matches.isNotEmpty()) line("Known apps were still visible at your last scan.", 16, amber)
                }
                body.line("If matches persist, ask the tool’s maintainer before resetting or deleting anything.")
                if (canGuide(accepted, r)) body.action("Request restart with root…", amber) { confirmRestart() }
            }
        }
        if (guideStep > 1) body.action("Previous step", blue) {
            guideStep--
            if (guideStep == 1) prepared = false
            guide()
        }
        body.action("End guide", blue) { endGuide(r) }
    }

    private fun endGuide(r: ScanReport) {
        guideStarted = false
        prepared = false
        guideStep = 1
        render(r)
    }


    private fun confirmRestart() {
        if (!guideStarted || !prepared || !accepted || busy || guideStep != 3 || report?.let { canGuide(accepted, it) } != true) return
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
        if (!accepted || !prepared || !guideStarted || busy || guideStep != 2 || report?.packages?.contains(row) != true) return
        val scanned = report?.deep?.inventory?.entries?.find { it.id == row.detail }
        confirm("Uninstall ${row.name}?", "${row.detail}\n\nOnly continue if you recognize this app. Turn off Root on Boot if present and follow your tool’s removal steps first. Android may erase this app’s data. Removing the app can leave root files behind.") {
            if (row.detail !in apps || row.result != Result.YES) return@confirm
            val current = currentApp(row.detail)
            if (current?.removable(packageName) != true || (scanned != null && current != scanned)) {
                info("Could not verify app", "The app is protected or no longer visible. Please scan again.")
                return@confirm
            }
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
        if (code == 31) deepOptions(true)
        if (code == 32) {
            sessionLog.note(Event.RETURN)
            // Recheck apps and folders. Never reuse root or storage consent.
            refresh(false)
        }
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
            line("A trusted manager must grant root. Android app permissions cannot turn it on. Scanning makes no changes.")
            line("Scan permissions", 20, white)
            line(if (broadVisibility()) "Android allows broad app queries for this profile." else "Android may filter the app list.")
            line(if (storageGranted()) "All files access is on. Turn it off in scan options after use." else "All files access is off or unavailable.")
            line("Only counts and fixed checks are logged. Other app IDs and shared file names stay out of logs.")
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
        if (report != null) body.action("Back to results", blue) { backToReport() }
        card {
            line("Removing root", 21, white)
            line("1   Turn off Root on Boot where available. Follow the removal instructions for your exact root tool and headset.")
            line("2   Revoke saved grants. Use guided cleanup or Android settings to uninstall only the root apps you recognize.")
            line("3   Turn the headset fully off and on. Open NBD Root Cleanup Beta again and scan without root. Compare with your saved scan.")
            line("A normal app cannot delete system files without root. Even with permission, this app never deletes system files or flashes a boot image.", 17, mint)
            line("If you used All files access, open Scan options and turn off access in Android settings afterwards.")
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
            page == "guide" -> report?.let { endGuide(it) } ?: home()
            page == "terms" -> more()
            page in setOf("tools", "help", "options", "root", "known", "details", "compare", "apps", "shared", "folders") -> backToReport()
            else -> home()
        }
    }
    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
