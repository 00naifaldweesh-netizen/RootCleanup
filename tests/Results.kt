package org.questtools.rootcleanup

import java.io.IOException

fun main() {
    check(uidResult(0, "0\n") == Result.YES)
    check(uidResult(0, "10234") == Result.NO)
    check(uidResult(1, "0") == Result.UNKNOWN)
    for (value in listOf("", "denied", "warning\n0", "+0", "-1", "4294967296")) {
        check(uidResult(0, value) == Result.UNKNOWN)
    }
    val ids = listOf("tir.am.isu", "com.sukisu.nova", "com.lumi.singularity",
        "com.singularity.magisk", "com.topjohnwu.magisk", "me.weishu.kernelsu", "me.bmax.apatch")
    check(apps.keys.toList() == ids)
    check(ids.all { packageFinding(it, Result.YES).advice.isNotBlank() })
    check(packageFinding("tir.am.isu", Result.YES).advice.contains("Root on Boot"))
    val paths = markerPaths("/system/bin:/system/bin/:relative:/other/bin::")
    check(paths.size == paths.distinct().size)
    check(paths.containsAll(listOf("/system/bin/su", "/other/bin/magisk", "/data/adb/ksud",
        "/data/adb/ksu/bin/ksud", "/data/adb/magisk/su", "/data/adb/magisk/magisk")))
    check(paths.none { it.contains("relative") })
    val noApps = ids.map { packageFinding(it, Result.NO) }
    val files = paths.map { fileFinding(it, if (it.startsWith("/data/adb/magisk/")) Result.UNKNOWN else Result.NO) }
    val incomplete = ScanReport(rootUnknown("test unavailable"), noApps, files)
    check(incomplete.found == 0 && incomplete.uncertain == 3 && incomplete.headline == "Scan incomplete")
    val allBlocked = incomplete.copy(ordinaryFiles = paths.map {
        fileFinding(it, if (it.startsWith("/data/adb/")) Result.UNKNOWN else Result.NO)
    })
    check(allBlocked.uncertain == 5 && allBlocked.found == 0)
    val twoManagers = incomplete.copy(packages = ids.map { packageFinding(it, if (it in ids.take(2)) Result.YES else Result.NO) })
    check(twoManagers.found == 2 && twoManagers.root.result == Result.UNKNOWN)
    val ksud = incomplete.copy(ordinaryFiles = listOf(fileFinding("/data/adb/ksud", Result.YES)))
    check(ksud.found == 1 && ksud.uncertain == 1 && ksud.root.result == Result.UNKNOWN)
    check(incomplete.copy(root = rootResponse(0, "0")).headline == "Root access confirmed for this app")
    check(readReply("0\n".byteInputStream()) == "0\n")
    check(readReply("0".repeat(65).byteInputStream()).isEmpty())
    val missing = runTest(1000) { throw IOException("test") }
    check(missing.root.result == Result.UNKNOWN && "could not start" in missing.root.detail)
    fun simulated(script: String, time: Long = 2000) = runTest(time) {
        ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start()
    }
    check(simulated("echo 10256").root.result == Result.NO)
    val refused = simulated("echo denied >&2; exit 1")
    check(refused.root.result == Result.UNKNOWN && "denied" in refused.root.detail)
    val timeout = simulated("exec sleep 2", 40)
    check(timeout.root.result == Result.UNKNOWN && "timed out" in timeout.root.detail)
    for (bad in listOf("0", "0\nY\nN", "0\nY\nN\nU\n?\n", "warning\n0\nY\nN\nU\nD",
        "1\nY\nY\nY\nY", "0\nY\nY\nY\nY\nY", "0\nY\nY\nY\nY\n\n")) {
        val result = parseReply(0, bad)
        check(result.root.result == Result.UNKNOWN && result.paths.isEmpty())
    }
    check(parseReply(1, "0\nY\nY\nY\nY").paths.isEmpty())
    check(protectedPaths.size == 4 && protectedPaths.all { it in paths && it.startsWith("/data/adb/") })
    // Run the actual fixed command using harmless shell functions for id and stat.
    // No su process, local filesystem probes or superuser privileges are required.
    val script = scanCommand.replace("/system/bin/stat", "test_stat")
        .replace("/system/bin/id", "test_id")
    val mock = """
        test_id() { echo 0; }
        test_stat() {
            case "$3" in
                /data/adb/ksud) echo 81ed ;;
                /data/adb/ksu/bin/ksud) echo "stat: '$3': No such file or directory" >&2; return 1 ;;
                /data/adb/magisk/su) echo "stat: '$3': Permission denied" >&2; return 1 ;;
                /data/adb/magisk/magisk) echo "Private diagnostic" >&2; return 1 ;;
                *) exit 9 ;;
            esac
        }
    """.trimIndent() + "\n"
    val granted = simulated(mock + script)
    check(granted.root.result == Result.YES)
    check(granted.paths.values.first().kind == EntryKind.FILE)
    check(simulated(mock.replace("echo 81ed","echo a1ff") + script).paths.values.first().kind == EntryKind.LINK)
    check(simulated(mock.replace("echo 81ed","echo 41ed") + script).paths.values.first().kind == EntryKind.OTHER)
    check(simulated(mock.replace("echo 81ed","echo 8") + script).paths.values.first().result == Result.UNKNOWN)
    check(parseReply(0,"0\nF\nL\nD\nN").paths.values.map{it.kind} == listOf(EntryKind.FILE,EntryKind.LINK,null,null))
    check(granted.paths.values.map { it.result } == listOf(Result.YES, Result.NO, Result.UNKNOWN, Result.UNKNOWN))
    check(granted.paths.values.elementAt(2).advice.contains("denied"))
    check(simulated(mock.replace("echo 0;", "echo 10345;") + script).root.result == Result.NO)
    check(simulated(mock.replace("echo 0;", "return 1;") + script).root.result == Result.UNKNOWN)
    check(simulated(mock.replace("echo 81ed", "echo warning") + script).paths.values.first().result == Result.UNKNOWN)
    val audited = allBlocked.copy(root = granted.root, requested = true, elevated = granted.paths)
    check(audited.found == 2 && audited.uncertain == 2)
    val alreadySeen = fileFinding("/data/adb/ksu/bin/ksud", Result.YES)
    check(audited.copy(ordinaryFiles = listOf(alreadySeen)).files.single().result == Result.YES)
    check(allBlocked.copy(root = refused.root, requested = true).uncertain == 5)
    val log = SessionLog()
    val custom = fileFinding("/private-path-name/su", Result.NO)
    log.recordScan(audited.copy(ordinaryFiles = audited.ordinaryFiles + custom), 123, true)
    val text = log.snapshot()
    check("123 ms" in text && "Root scan requested" in text && "With root • Found" in text)
    check("Standard • Could not check" in text && "Access was denied" in text)
    check("private-path-name" !in text && "Private diagnostic" !in text)
    log.recordUninstallRequest("random.app")
    check(log.snapshot() == text)
    repeat(8) { log.recordUninstallRequest("tir.am.isu") }
    check(!log.snapshot().contains("123 ms"))
    check(log.snapshot().lines().count { it.contains("Uninstall requested") } == 8)
    log.clear()
    check(log.empty && log.snapshot().isEmpty())
    check(!hasAgreement(0) && !hasAgreement(TERMS_REVISION + 1) && hasAgreement(TERMS_REVISION))
    check(!canGuide(false, audited) && canGuide(true, audited))
    check(!canGuide(true, audited.copy(requested = false)))
    check(!canGuide(true, audited.copy(root = refused.root)))
    check(!canGuide(true, audited.copy(root = rootResponse(0, "10324"))))
    check(restartSince(null, 3) == Restart.UNKNOWN && restartSince(8, null) == Restart.UNKNOWN)
    check(restartSince(4, 3) == Restart.UNKNOWN && restartSince(-1, 0) == Restart.UNKNOWN)
    check(restartSince(14, 14) == Restart.SAME && restartSince(14, 15) == Restart.LATER)
    check(uptimeText(10000) == "under a minute" && uptimeText(37860000) == "10 h 31 min")
    // Replay the observed six findings, two manager removals and a limited
    // follow-up on the next boot with unreadable protected locations.
    val example = twoManagers.copy(root = granted.root, requested = true,
        ordinaryFiles = paths.map { fileFinding(it, if (it == "/system/bin/su" ||
            it.endsWith("/ksud")) Result.YES else Result.NO) })
    check(example.found == 6)
    val afterRemoval = example.copy(packages = noApps)
    check(afterRemoval.found == 4)
    val saved = Snapshot.of(example, 44)
    check(Snapshot.read(saved.encode()) == saved)
    check(Snapshot.read(Snapshot.of(example,null).encode()) == Snapshot.of(example,null))
    check(Snapshot.of(example.copy(ordinaryFiles = example.ordinaryFiles + custom),44) == saved)
    check("private-path" !in saved.encode() && "/other/bin/magisk" !in saved.rows)
    for (bad in listOf(null,"", "3|44|?", "1|-2|", saved.encode().dropLast(1),
        saved.encode()+"x",saved.encode().replace('Y','X'),saved.encode().replace("44","-6"))) {
        check(Snapshot.read(bad)==null)
    }
    val beforeReboot = Comparison(saved,Snapshot.of(afterRemoval,44))
    check(beforeReboot.restart == Restart.SAME && beforeReboot.seenAgain==4 && beforeReboot.noLongerSeen==2)
    val afterReboot = Comparison(saved,Snapshot.of(allBlocked,45))
    check(afterReboot.restart==Restart.LATER && afterReboot.seenAgain==0)
    check(afterReboot.hiddenNow==3 && afterReboot.noLongerSeen==3)
    check(afterReboot.text().contains("Root access  •  Found  →  Could not check"))
    check("private-path" !in afterReboot.text() && "/other/bin/" !in afterReboot.text())
    log.recordScan(allBlocked,123,true,afterReboot,60000)
    check("Restart detected" in log.snapshot() && "0 h 1 min" in log.snapshot())
    log.note(Event.RESTART)
    check("Requested a normal restart" in log.snapshot())
    // Replace the entire power operation and UID probe with simulation stubs.
    val trial = restartCommand.replace("/system/bin/id","test_id")
        .replace("exec /system/bin/svc power reboot","echo simulated")
    fun powerTest(id: String): Pair<Int,String> {
        val p = ProcessBuilder("/bin/sh","-c","test_id() { echo $id; }\n$trial").start()
        return p.waitFor() to p.inputStream.bufferedReader().readText()
    }
    check(powerTest("0") == (0 to "simulated\n"))
    check(powerTest("12345") == (1 to ""))
    check(powerTest("unknown") == (1 to ""))
    check(restartCommand.lines().last() == "exec /system/bin/svc power reboot")
    println("Passed consent and guide gates, simulated power command, restart counter, six-to-four replay, persisted comparison and privacy")
    println("Passed UID parsing, path and app lists, simulated manager and stat replies, timeout, result merging, log privacy, limits and clearing")
    val legacy = "1|44|YNNYNN" + "N".repeat(markerPaths(null).size)
    val migrated = checkNotNull(Snapshot.read(legacy))
    check(migrated.rows["com.lumi.singularity"] == Result.YES && migrated.rows["me.bmax.apatch"] == Result.UNKNOWN)
    check(Snapshot.read(migrated.encode()) == migrated)
    val a = InstalledApp("private.manager", "Magi-sk Alpha", false, true, false, 11023, 1)
    val b = a.copy(id = "org.user.root", label = "Root checker")
    val c = b.copy(id = "com.headset.core", system = true, superuser = true)
    val inventory = AppList(listOf(a,b,c), false)
    check(inventory.review == listOf(a,c) && inventory.select(1,"ALPHA")==listOf(a))
    check(inventory.select(2,"core")==listOf(c) && inventory.select(3,"").size == 3)
    check(a.removable("org.test") && !a.removable(a.id) && !c.removable(a.id))
    check(!a.copy(id="bad\n.id").removable("org.test"))
    check(nameClue("org.questtools.rootcleanup")==null && nameClue("SukiSU-Nova") != null)
    check(readable("text\u202emock\n") == "text�mock�")
    val apk = Download("Download/root file.APK", "tir.am.isu", "digest", 20, 100)
    check(apk.deletable && !apk.copy(id = "other.app").deletable && !apk.copy(fingerprint = null).deletable)
    for (bad in listOf("Download/../file.apk", "Download/a/b.apk", "Download/foo.apk.zip", "/Download/foo.apk",
        "Android/data/a.apk", "Download/abc\n.apk", "Download/a\u202e.apk", "download/other.apk"))
        check(!apk.copy(relative = bad).deletable)
    val reply = "RC5\u0000/system/bin/su\u0000OK\u0000UNKNOWN\u0000" + "OK\u0000".repeat(areas.size - 2)
    val folders = parseAreas(reply)
    check(folders.size == areas.size && folders.first().hits == listOf("/system/bin/su"))
    check(folders.first().status == Result.YES && folders[1].status == Result.UNKNOWN && folders[2].status == Result.NO)
    for (bad in listOf("", reply.dropLast(1), "stderr"+reply, reply+"X", reply.replace("bin","../bin"),
            reply.replace("bin", "dir\nOK"), reply.replace("system","vendor"))) check(parseAreas(bad).none { it.complete })
    val tries = mutableListOf<Boolean>()
    val denied = deepSearch(true) { cmd, grant ->
        tries += grant
        if (grant) { check(cmd.startsWith(scanCommand)); null } else { check(cmd == searchCommand); reply }
    }
    check(tries == listOf(true,false) && denied.first.root.result == Result.UNKNOWN && denied.second == folders)
    val good = deepSearch(true) { _, grant -> check(grant); "0\nF\nL\nD\nU\n$reply" }
    check(good.first.root.result == Result.YES && good.second == folders)
    val off = deepSearch(false) { _, grant -> check(!grant); null }
    check(off.second.all { it.status == Result.UNKNOWN } && off.first.root.result == Result.UNKNOWN)
    check("rm " !in searchCommand && "-delete" !in searchCommand && "-exec" !in searchCommand)
    check("abc".byteInputStream().readNBytesCompat(3) == "abc" && "abcd".byteInputStream().readNBytesCompat(3)==null)
    // Run the actual traversal command on a disposable tree with no root or device paths.
    val temp = java.nio.file.Files.createTempDirectory("rc5").toFile()
    try {
        temp.resolve("system/bin").mkdirs()
        temp.resolve("system/bin/su").writeText("synthetic")
        temp.resolve("unused").mkdir()
        temp.resolve("unused/magisk").writeText("synthetic")
        java.nio.file.Files.createSymbolicLink(temp.resolve("system/alias").toPath(), temp.resolve("unused").toPath())
        val sandboxed = searchCommand.replace("/system/bin/find", "find")
            .replace(areas.joinToString(" "),areas.joinToString(" ") { temp.path + it })
        val proc = ProcessBuilder("/bin/sh","-c",sandboxed).redirectErrorStream(true).start()
        val data = proc.inputStream.bufferedReader().readText().replace(temp.path, "")
        check(proc.waitFor() == 0)
        val scan = parseAreas(data)
        check(scan.first().complete && scan.first().hits == listOf("/system/bin/su"))
        check(scan.drop(1).all { it.status == Result.UNKNOWN })
        check(temp.resolve("system/bin/su").readText() == "synthetic")
    } finally { temp.deleteRecursively() }
    val deep = DeepReport(inventory, folders, Shared(listOf(apk), 13, true), false)
    log.clear()
    log.recordScan(incomplete.copy(deep = deep), 100, true)
    check("Deep scan" in log.snapshot() && "private.manager" !in log.snapshot() && "root file" !in log.snapshot())
    check(Snapshot.of(incomplete, 2) == Snapshot.of(incomplete.copy(deep = deep), 2))
    println("Passed scan scope, offline tree fixture, fallback, app safety, APK eligibility, migration and private-name exclusion")

    val copies = (1..4).map { apk.copy(relative = "Download/copy$it.apk",id = "com.sukisu.nova") }
    val stored = DeepReport(AppList(emptyList(),false),listOf(Folder("/system",emptyList(),false)),Shared(copies,26,true),false)
    val downloadsOnly = Overview(allBlocked.copy(deep = stored),false)
    check(downloadsOnly.next == Next.DOWNLOADS && downloadsOnly.known.isEmpty())
    check(downloadsOnly.appStatus == Result.NO && downloadsOnly.fileStatus == Result.UNKNOWN)
    check(downloadsOnly.storageStatus == Result.YES && downloadsOnly.storageNote == "SukiSU Nova × 4")
    check(downloadsOnly.pathUnknown == 4 && downloadsOnly.incompleteFolders == 1)
    val pathsOnly = Overview(ksud.copy(deep = stored.copy(areas = listOf(Folder("/data",listOf("/data/adb/ksud"),true)))),true)
    check(pathsOnly.next == Next.PATHS && pathsOnly.paths.size == 1)
    check(Overview(twoManagers.copy(deep = stored),false).next == Next.APPS)
    check(Overview(audited.copy(deep = stored),false).next == Next.GUIDE)
    val partial = Overview(incomplete.copy(deep = stored.copy(inventory = AppList(emptyList(),true),shared = null)),true)
    check(partial.next == Next.COMPARE && partial.appStatus == Result.UNKNOWN && partial.storageStatus == Result.UNKNOWN)
    check(Overview(incomplete.copy(deep = stored.copy(inventory = inventory)),false).next == Next.CLUES)
    check(Overview(incomplete,false).next == Next.HELP)
    println("Passed Beta 6 result routing, partial coverage, duplicate path and installer-only checks")
}
