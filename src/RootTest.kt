package org.questtools.rootcleanup

import java.io.InputStream
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

// A fixed list only. No external input, user-entered path, package ID or PATH
// entry can become part of the command. Never read file contents.
internal val protectedPaths = listOf(
    "/data/adb/ksud", "/data/adb/ksu/bin/ksud",
    "/data/adb/magisk/su", "/data/adb/magisk/magisk"
)

// Only execute after the user explicitly asks for a root scan. Use a single
// manager request. No privileged file probes until the child reports UID 0.
// Toybox stat defaults to lstat. Match ENOENT conservatively, never infer
// absence from 'test -e' returning false or a generic failure.
internal val scanCommand = """
    export LC_ALL=C
    rc_uid=$(/system/bin/id -u) || exit 1
    printf '%s\n' "${'$'}rc_uid"
    [ "${'$'}rc_uid" = 0 ] || exit 0
    for rc_path in ${protectedPaths.joinToString(" ")}; do
      if rc_status=$(/system/bin/stat -c %f "${'$'}rc_path" 2>&1); then
        case "${'$'}rc_status" in
          ''|*[!0-9a-fA-F]*) echo U ;;
          [aA]???) echo L ;;
          8???) echo F ;;
          ????) echo Y ;;
          *) echo U ;;
        esac
      else
        case "${'$'}rc_status" in
          "stat: '${'$'}rc_path': No such file or directory"|"stat: ${'$'}rc_path: No such file or directory") echo N ;;
          "stat: '${'$'}rc_path': Permission denied"|"stat: ${'$'}rc_path: Permission denied") echo D ;;
          *) echo U ;;
        esac
      fi
    done
""".trimIndent()

data class RootCheck(val root: Finding, val paths: Map<String, Finding> = emptyMap())

private fun unknown(message: String) = RootCheck(rootUnknown(message))

internal fun parseReply(exit: Int, reply: String): RootCheck {
    if (exit != 0) return RootCheck(rootResponse(exit, ""))
    val lines = reply.replace("\r\n", "\n").removeSuffix("\n").split('\n')
    val first = lines.first()
    val uid = rootResponse(0, first)
    if (uid.result == Result.NO && lines.size == 1) return RootCheck(uid)
    if (first != "0" || lines.size != 1 + protectedPaths.size ||
        lines.drop(1).any { it !in setOf("Y", "N", "U", "D", "L", "F") }) {
        return unknown("Incomplete or unexpected su response. No protected results were used.")
    }
    val results = protectedPaths.mapIndexed { index, path ->
        path to when (lines[index + 1]) {
            "Y" -> fileFinding(path, Result.YES, kind = EntryKind.OTHER)
            "F" -> fileFinding(path, Result.YES, kind = EntryKind.FILE)
            "L" -> fileFinding(path, Result.YES, kind = EntryKind.LINK)
            "N" -> fileFinding(path, Result.NO)
            "D" -> fileFinding(path, Result.UNKNOWN, "Access was denied even with root. The file may or may not exist.")
            else -> fileFinding(path, Result.UNKNOWN, "The root check could not verify this path.")
        }
    }.toMap()
    return RootCheck(uid, results)
}

internal fun readReply(stream: InputStream): String {
    val bytes = ByteArray(65)
    var length = 0
    while (length < bytes.size) {
        val n = stream.read(bytes, length, bytes.size - length)
        if (n < 0) return String(bytes, 0, length, Charsets.US_ASCII)
        if (n == 0) return ""
        length += n
    }
    return ""
}

internal fun testSu(): RootCheck = runTest(15000) {
    ProcessBuilder("su", "-c", scanCommand).redirectErrorStream(true).start()
}

internal fun runTest(timeoutMs: Long, start: () -> Process): RootCheck {
    val p = try { start() } catch (_: Exception) {
        return unknown("The su test could not start. The command may be missing or blocked.")
    }
    val answer = FutureTask {
        p.outputStream.close()
        val output = p.inputStream.use { readReply(it) }
        parseReply(p.waitFor(), output)
    }
    thread(isDaemon = true, name = "RootCleanup-test") { answer.run() }
    return try {
        answer.get(timeoutMs, TimeUnit.MILLISECONDS)
    } catch (_: TimeoutException) {
        unknown("The su test timed out. No reliable answer was received.")
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        unknown("The test was interrupted.")
    } catch (_: Exception) {
        unknown("The test did not return a readable result.")
    } finally {
        answer.cancel(true)
        runCatching { if (p.isAlive) p.destroyForcibly() }
    }
}
