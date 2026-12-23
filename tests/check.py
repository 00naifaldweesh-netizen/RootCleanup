"""Check the APK after building. Pass the APK path as argument one."""
import os, re, subprocess, sys, zipfile
from pathlib import Path

bt = Path(os.getenv("BT", os.getenv("ANDROID_HOME", "") + "/build-tools/35.0.0"))
apk = sys.argv[1]
def dump(*args):
    return subprocess.check_output([str(bt/"aapt"), "dump", *args], text=True)
xml = dump("xmltree", apk, "AndroidManifest.xml")
ids = re.findall(r'"(com\.[a-z.]+)" to ', Path("src/Scan.kt").read_text())
assert len(ids) == 3
queries = xml.split("E: queries")[1].split("E: application")[0]
assert all(f'"{i}"' in queries for i in ids)
assert re.findall(r"uses-permission: name='([^']+)'", dump("permissions", apk)) == [
    "android.permission.REQUEST_DELETE_PACKAGES"]
assert "org.questtools.rootcleanup.MainActivity" in dump("badging", apk)
with zipfile.ZipFile(apk) as z:
    dex = z.read("classes.dex")
    assert b"Lorg/questtools/rootcleanup/MainActivity;" in dex
    assert all(i.encode() in dex for i in ids)
print("APK manifest, permissions, package queries and DEX checks passed")
