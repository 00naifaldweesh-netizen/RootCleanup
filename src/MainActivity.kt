package org.questtools.rootcleanup

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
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
            setPadding(dp(22), dp(22), dp(22), dp(36))
        }
        scroll.addView(body)
        setContentView(scroll)
        refresh(false)
    }

    private fun LinearLayout.line(s: String, size: Int = 17, color: String = muted) {
        addView(TextView(context).apply {
            text = s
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
        confirm("Uninstall ${row.name}?", "${row.detail}\n\nTurn off Root on Boot first. Uninstalling can erase this app’s data and leave root files behind. Review the system screen before confirming.") {
            val uri = Uri.fromParts("package", row.detail, null)
            try {
                startActivityForResult(Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri), 10)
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
    }

    private fun refresh(request: Boolean) {
        body.removeAllViews()
        body.line("Root Cleanup", 32, white)
        body.line(if (request) "Waiting for su • up to 15 seconds" else "Checking apps and files…")
        worker.execute {
            val results = scan(packageManager, request)
            runOnUiThread { if (!isDestroyed && !isFinishing) render(results) }
        }
    }

    private fun render(rows: List<Finding>) {
        body.removeAllViews()
        body.line("QUEST   /   LOCAL CHECK", 14, mint)
        body.line("Root Cleanup", 32, white)
        val found = rows.count { it.result == Result.YES }
        val unknown = rows.count { it.result == Result.UNKNOWN }
        body.line("$found found   •   $unknown could not check", 21, white)
        body.line("Only this profile and visible paths are checked. Renamed or repackaged Magisk apps may be missed. No scan can prove root is gone.")
        body.action("Check again • apps and files") { refresh(false) }
        body.action("Test root and check again", "#A9CCFF") {
            confirm("Request root access?", "This runs su -c '/system/bin/id -u' once. Only proceed if you trust the installed su. A manager may prompt or remember your choice. Choose one-time access if available. Denying is OK.") { refresh(true) }
        }
        card {
            line("Removal order", 22, white)
            line("1   Turn off Root on Boot in Singularity, if present.\n2   Follow your tool’s unroot instructions and uninstall the root apps.\n3   Power off completely, then turn the headset back on. Sleep won’t work.\n4   Open Root Cleanup and check again.")
            line("A normal app cannot delete system files without root. This app never deletes them.", 17, mint)
        }
        body.line("Root and apps", 23, white)
        rows.take(4).forEach { showRow(it) }
        card {
            line("Still finding root after restart?", 21, white)
            line("Ask Meta Support before resetting. An uncertain check alone is no reason to reset.")
            action("Read factory reset steps", "#FFD397") {
                AlertDialog.Builder(this@MainActivity).setTitle("Last resort • erases local data")
                    .setMessage("Back up and verify your saves and files first. Reset removes accounts from this headset, apps and local data. It may not repair modified firmware.\n\nPower off. Hold Power and Volume Down for 10–15 seconds until the boot menu appears. Use volume to highlight Factory Reset and Power to select. Confirm erase only if ready to lose local data.\n\nThis screen cannot reset your headset.")
                    .setPositiveButton("Close", null).show()
            }
        }
        body.line("File paths", 23, white)
        body.line("A name alone does not prove root. Protected paths can be unreadable.")
        rows.drop(4).sortedBy { when (it.result) {
            Result.YES -> 0
            Result.UNKNOWN -> 1
            Result.NO -> 2
        } }.forEach { showRow(it) }
        body.action("Back to top") { scroll.fullScroll(View.FOCUS_UP) }
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun showRow(row: Finding) = card {
        line(row.name, 20, white)
        line(row.detail)
        line(row.result.label, 19, when (row.result) {
            Result.YES -> "#FFAA94"
            Result.NO -> mint
            Result.UNKNOWN -> "#FFD397"
        })
        if (row.result == Result.YES) {
            line(row.advice)
            if (row.detail in apps) action("Uninstall ${row.name}…", "#FFC1AB") { remove(row) }
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
