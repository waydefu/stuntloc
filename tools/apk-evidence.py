#!/usr/bin/env python3
"""Produce reproducible, non-sensitive APK size and content evidence; stdlib only."""
import hashlib
import json
import subprocess
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "build" / "apk-evidence"
OUT.mkdir(parents=True, exist_ok=True)

def group(name):
    if name.startswith("lib/"):
        parts = name.split("/")
        return "native/" + (parts[1] if len(parts) > 2 else "other")
    if name.startswith("res/font/") or name.endswith((".ttf", ".otf", ".woff2")):
        return "fonts"
    if name.startswith("assets/"):
        return "assets"
    if name.startswith("classes") and name.endswith(".dex"):
        return "dex"
    if name.startswith("res/") or name == "resources.arsc":
        return "resources"
    return "other"

apks = sorted((ROOT / "app/build/outputs/apk").rglob("*.apk"))
if not apks:
    raise SystemExit("No APK found: build debug and release first")
report = {
    "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip(),
    "apks": [],
}
for apk in apks:
    buckets = {}
    with ZipFile(apk) as z:
        for entry in z.infolist():
            if entry.is_dir():
                continue
            item = buckets.setdefault(group(entry.filename), {"compressed_bytes": 0, "uncompressed_bytes": 0, "entries": 0})
            item["compressed_bytes"] += entry.compress_size
            item["uncompressed_bytes"] += entry.file_size
            item["entries"] += 1
    digest = hashlib.sha256()
    with apk.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    report["apks"].append({
        "path": apk.relative_to(ROOT).as_posix(),
        "bytes": apk.stat().st_size,
        "sha256": digest.hexdigest(),
        "zip_groups": buckets,
    })
(OUT / "report.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
print(json.dumps(report, indent=2, sort_keys=True))
