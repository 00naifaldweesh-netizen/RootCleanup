"""Retrieve only pinned build-time libraries for the optional Android UI tests."""
import concurrent.futures
import hashlib
from pathlib import Path
import subprocess
import zipfile

dest = Path("build/ui")
allowed = ("https://repo.maven.apache.org/maven2/", "https://dl.google.com/dl/android/maven2/")
def retrieve(row):
    digest, subdir, url = row.split()
    assert url.startswith(allowed) and subdir in ("deps","sdk")
    out = dest / subdir / url.rsplit("/",1)[1]
    out.parent.mkdir(parents=True, exist_ok=True)
    if not out.is_file():
        subprocess.run(["curl","-fsSL","--retry","2","--proto","=https",url,"-o",str(out)],check=True)
    with out.open("rb") as stream:
        h = hashlib.sha256()
        for block in iter(lambda: stream.read(262144),b""):
            h.update(block)
    if h.hexdigest()!=digest:
        raise ValueError("Hash mismatch. Check or remove this download: "+str(out))
    if out.suffix==".aar":
        with zipfile.ZipFile(out) as archive:
            out.with_suffix(".jar").write_bytes(archive.read("classes.jar"))

if __name__=="__main__":
    rows=Path("tests/ui.lock").read_text().splitlines()
    with concurrent.futures.ThreadPoolExecutor(5) as pool:
        list(pool.map(retrieve,rows))
