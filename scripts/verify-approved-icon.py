#!/usr/bin/env python3
"""Reject a release that does not contain the owner-approved icon."""
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
approval = json.loads((root / "docs/approved-app-icon.json").read_text(encoding="utf-8"))
for path, digest in approval["files"].items():
    file = root / path
    if not file.is_file() or hashlib.sha256(file.read_bytes()).hexdigest() != digest:
        raise SystemExit("Release blocked: approved icon asset missing or changed: " + path)
app = ET.parse(root / "app/src/main/AndroidManifest.xml").getroot().find("application")
if app is None or app.get("{http://schemas.android.com/apk/res/android}icon") != "@mipmap/ic_car":
    raise SystemExit("Release blocked: approved launcher icon is not active")
print("Owner-approved icon verified")
