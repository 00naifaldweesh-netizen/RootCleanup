"""Check the built APK. Run from the repository root and pass the APK path."""
import os, re, subprocess, sys, zipfile
from pathlib import Path

bt = Path(os.getenv("BT", os.getenv("ANDROID_HOME", "") + "/build-tools/35.0.0"))
apk = sys.argv[1]
def dump(*args):
    return subprocess.check_output([str(bt/"aapt"), "dump", *args], text=True)
xml = dump("xmltree", apk, "AndroidManifest.xml")
ids = re.findall(r'"([a-z.]+)" to ', Path("src/Result.kt").read_text())
assert len(ids) == 7 and {"tir.am.isu", "com.sukisu.nova"}.issubset(ids)
queries = xml.split("E: queries")[1].split("E: application")[0]
assert queries.count("E: package ") == len(ids)
assert all(f'"{i}"' in queries for i in ids)
assert re.findall(r"uses-permission: name='([^']+)'", dump("permissions", apk)) == [
    "android.permission.REQUEST_DELETE_PACKAGES", "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.MANAGE_EXTERNAL_STORAGE"]
badging = dump("badging", apk)
assert "org.questtools.rootcleanup.MainActivity" in badging
assert "versionCode='6' versionName='2.0.0-beta.6'" in badging
assert "application-label:'NBD Root Cleanup Beta'" in badging
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    dex = z.read("classes.dex")
    assert b"Lorg/questtools/rootcleanup/MainActivity;" in dex
    assert all(s in dex for s in (b'Permissions & log', b'Review root request', b'Scan headset', b'Known apps', b'Review shared files', b'/system/bin/stat', b'SessionLog;', b'Beta Terms of Service', b'Agree and continue', b'Decline and exit', b'Start guided cleanup', b'Compare scans', b'/system/bin/svc power reboot', b'RootCleanup-', b'symbolic link', b'EntryKind;', b'Deep scan', b'/system/bin/find', b'getInstalledPackages', b'Delete installer'))
    assert all(i.encode() in dex for i in ids + ["/data/adb/ksud", "/data/adb/ksu/bin/ksud"])
    assert not any(x.endswith((".p12", ".keystore", ".jks")) for x in z.namelist())
print("Passed APK integrity, version, permissions, visibility, activity and DEX checks")
