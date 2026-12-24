package org.questtools.rootcleanup

import java.util.concurrent.TimeUnit

// Only offered in an explicitly started guide, after approval of the restart.
// Never pass arguments, data, paths or options from a user, Intent or scan.
// Android can decline this request or kill us during shutdown. A return code
// is not evidence of reboot. Only the subsequent boot counter can verify it.
internal val restartCommand = """
    export PATH=/system/bin
    [ "$(/system/bin/id -u)" = "0" ] || exit 1
    exec /system/bin/svc power reboot
""".trimIndent()

internal fun requestRestart() {
    val proc = try {
        ProcessBuilder("su", "-c", restartCommand).redirectErrorStream(true).start()
    } catch (_: Exception) { return }
    try {
        proc.outputStream.close()
        proc.waitFor(15, TimeUnit.SECONDS)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
    } catch (_: Exception) {
        // Fall back to the headset power menu. Never try again automatically.
    } finally {
        runCatching { if (proc.isAlive) proc.destroyForcibly() }
        runCatching { proc.inputStream.close() }
    }
}
