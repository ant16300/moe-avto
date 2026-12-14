#!/usr/bin/env python3
"""Reject retired vehicle catalogs and experimental photo models in distributable APKs."""
import argparse
from pathlib import Path
from zipfile import ZipFile

DIRECTORIES = ("vehicle-render-library", "vehicle-photo-seed", "vehicle-photo-library", "legacy-photo", "segmentation")
FILES = ("vehicle-catalog.tsv", "vehicle-catalog-attribution.txt", "vehicle-catalog.json")
MODEL_EXTENSIONS = (".onnx", ".ort", ".tflite", ".pt", ".pth", ".safetensors")

def forbidden_asset(name):
    parts = name.split("/")
    return (parts[0] in DIRECTORIES or parts[0] in FILES or
            name.lower().endswith(MODEL_EXTENSIONS))

def verify_source(assets):
    for path in assets.rglob("*"):
        name = path.relative_to(assets).as_posix()
        if forbidden_asset(name):
            raise ValueError("Retired asset: " + name)

def verify_apk(apk):
    with ZipFile(apk) as archive:
        for name in archive.namelist():
            if name.startswith("assets/") and forbidden_asset(name.removeprefix("assets/")):
                raise ValueError("Retired asset in APK: " + name)
            if name.startswith("lib/") and Path(name).name.startswith("libonnxruntime"):
                raise ValueError("Retired ONNX library in APK: " + name)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path, nargs="?")
    args = parser.parse_args()
    verify_source(Path(__file__).resolve().parents[1] / "app/src/main/assets")
    if args.apk:
        verify_apk(args.apk)
    print("Simplified garage package policy verified")
