package org.questtools.rootcleanup

import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// Only exact IDs are used as known managers. A label or permission is a reason
// for a person to review an app, never evidence of an active root grant.
private val hints = listOf("magisk", "singularity", "kernelsu", "sukisu", "tiramisu",
    "apatch", "superuser", "supersu", "lsposed", "zygisk", "sherroot", "kingroot")
private val invisible = Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]")
fun readable(value: String) = value.replace(invisible, "�").take(180)
fun nameClue(value: String): String? {
    val key = value.lowercase().filter { it in 'a'..'z' || it.isDigit() }
    return hints.firstOrNull { it in key }
}

data class InstalledApp(val id: String, val label: String, val system: Boolean,
    val disabled: Boolean, val superuser: Boolean, val uid: Int, val updated: Long) {
    val reason: String? = when {
        id in apps -> "Known package ID • " + apps.getValue(id)
        nameClue(id) != null -> "Package name contains “${nameClue(id)}”"
        nameClue(label) != null -> "App name contains “${nameClue(label)}”"
        superuser -> "Declares ACCESS_SUPERUSER. This can also be a client app."
        else -> null
    }
    fun removable(self: String) = !system && uid >= 0 && id != self &&
        id.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))
}
data class AppList(val entries: List<InstalledApp>, val partial: Boolean) {
    val review = entries.filter { it.reason != null }
    fun select(group: Int, query: String): List<InstalledApp> {
        val pool = when (group) {
            0 -> review
            1 -> entries.filterNot { it.system }
            2 -> entries.filter { it.system }
            else -> entries
        }
        return pool.filter { it.id.contains(query, true) || it.label.contains(query, true) }
    }
}

data class Download(val relative: String, val id: String?, val fingerprint: String? = null,
                    val modified: Long = 0L, val size: Long = 0L) {
    val deletable get() = id in apps && fingerprint != null && size > 0 &&
        relative.matches(Regex("Download/[^/\\p{Cc}\\p{Cf}]+[.]apk", RegexOption.IGNORE_CASE)) &&
        relative.startsWith("Download/") && relative.length <= 170 && readable(relative) == relative
}
data class Shared(val files: List<Download>, val inspected: Int, val partial: Boolean)
data class Folder(val path: String, val hits: List<String>, val complete: Boolean) {
    val status = when {
        hits.isNotEmpty() -> Result.YES
        !complete -> Result.UNKNOWN
        else -> Result.NO
    }
}
data class DeepReport(val inventory: AppList, val areas: List<Folder>, val shared: Shared?,
                      val usedRoot: Boolean) {
    val blocked = areas.count { !it.complete }
    val names = areas.sumOf { it.hits.size }
}

internal val areas = listOf("/system", "/system_ext", "/vendor", "/product", "/odm", "/sbin",
    "/debug_ramdisk", "/apex", "/data/adb", "/data/local", "/data/app", "/vendor_dlkm", "/odm_dlkm")
internal val markers = listOf("su", "magisk", "magisk32", "magisk64", "magiskinit", "magiskpolicy",
    "magiskboot", "magisk.db", ".magisk", "ksud", "ksu", "apd", "supersu", "zygisk", "sukisu")
// The only shell words are constants in this source. No files are opened by
// find. Default physical traversal, no following links. NUL frames prevent a
// filename containing a newline from creating fake folder status records.
internal val searchCommand = """
    export LC_ALL=C
    printf 'RC5\000'
    for base in ${areas.joinToString(" ")}; do
      if [ -d "${'$'}base" ] && [ ! -L "${'$'}base" ] && /system/bin/find "${'$'}base" -xdev \( ${markers.joinToString(" -o ") { "-name $it" }} \) -print0 2>/dev/null; then
        printf 'OK\000'
      else
        printf 'UNKNOWN\000'
      fi
    done
""".trimIndent()
internal fun parseAreas(raw: String): List<Folder> {
    val tokens = raw.split('\u0000')
    var cursor = 0
    var broken = tokens.firstOrNull() != "RC5" || tokens.lastOrNull() != ""
    cursor++
    val rows = areas.map { base ->
        val hits = mutableListOf<String>()
        var complete = false
        while (!broken) {
            val item = tokens.getOrNull(cursor++) ?: ""
            if (item == "OK" || item == "UNKNOWN") {
                complete = item == "OK"
                break
            }
            if (!item.startsWith("$base/") || item.substringAfterLast('/') !in markers ||
                item.length > 1024 || "/../" in item || "/./" in item || "//" in item ||
                readable(item) != item || hits.size >= 256) {
                broken = true
                break
            }
            hits += item
        }
        Folder(base, hits.distinct(), complete)
    }
    return if (broken || cursor != tokens.lastIndex) rows.map { it.copy(complete = false) } else rows
}

internal fun searchReply(command: String, privileged: Boolean, millis: Long = 30000): String? {
    val proc = try {
        ProcessBuilder(if (privileged) "su" else "/system/bin/sh", "-c", command)
            .redirectErrorStream(true).start()
    } catch (_: Exception) { return null }
    val task = FutureTask<String?> {
        proc.outputStream.close()
        val data = proc.inputStream.use { it.readNBytesCompat(131072) } ?: return@FutureTask null
        if (proc.waitFor() != 0) null else data
    }
    thread(isDaemon = true, name = "RootCleanup-folders") { task.run() }
    return try { task.get(millis, TimeUnit.MILLISECONDS) }
    catch (_: InterruptedException) { Thread.currentThread().interrupt(); null }
    catch (_: Exception) { null }
    finally {
        task.cancel(true)
        runCatching { if (proc.isAlive) proc.destroyForcibly() }
    }
}

internal fun java.io.InputStream.readNBytesCompat(limit: Int): String? {
    val data = ByteArray(limit + 1)
    var count = 0
    while (count < data.size) {
        val n = read(data, count, data.size - count)
        if (n == -1) return String(data, 0, count, Charsets.UTF_8)
        if (n == 0) return null
        count += n
    }
    return null
}

internal fun deepSearch(privileged: Boolean, run: (String, Boolean) -> String? = { cmd, elevated ->
    searchReply(cmd, elevated)
}): Pair<RootCheck, List<Folder>> {
    var root = RootCheck(rootUnknown("No root request was made. Protected folders may be unavailable."))
    if (privileged) {
        val output = run(scanCommand + "\n" + searchCommand, true)
        val prefix = output?.substringBefore("RC5\u0000")
        root = if (prefix == null) RootCheck(rootUnknown("Root request unavailable, refused, too large or timed out. Retried the folders without root."))
               else parseReply(0, prefix)
        if (root.root.result == Result.YES && output != null && output.startsWith("RC5\u0000", prefix!!.length))
            return root to parseAreas(output.substring(prefix.length))
        if (root.root.result == Result.YES) root = RootCheck(rootUnknown("Incomplete root response. Retried without root."))
    }
    if (Thread.currentThread().isInterrupted) return root to parseAreas("")
    return root to parseAreas(run(searchCommand, false).orEmpty())
}
