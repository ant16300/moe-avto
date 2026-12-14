#!/usr/bin/env python3
"""Verify the bundled notices and the approved OCR model bytes in the actual APK."""
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile
import sys

root = Path(__file__).resolve().parents[1]
notice = "assets/licenses/THIRD_PARTY_NOTICES.txt"
source = (root / "app/src/main" / notice).read_bytes()
for required in (
    b"Apache License", b"LEPTONICA 1.85.0", b"LIBJPEG v9f",
    b"Independent JPEG Group", b"LIBPNG 1.6.48", b"Tesseract4Android 4.9.0",
    b"kotlinx.coroutines", b"AndroidX", b"Boost Software License",
    b"JetBrains Annotations 13.0", b"Guava ListenableFuture 1.0",
):
    if required not in source:
        raise SystemExit("Missing required notice: " + repr(required))

models = {
    "assets/tessdata/eng.traineddata": "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
    "assets/tessdata/rus.traineddata": "e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225",
}
with ZipFile(sys.argv[1]) as apk:
    if apk.read(notice) != source:
        raise SystemExit("APK license file differs from reviewed source")
    for path, digest in models.items():
        if sha256(apk.read(path)).hexdigest() != digest:
            raise SystemExit("Unapproved OCR model bytes: " + path)
print("Bundled license text and OCR model checksums verified")
