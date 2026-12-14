#!/usr/bin/env python3
"""Fail closed if a new runtime dependency needs license review."""
import re
import sys
from pathlib import Path
text = Path(sys.argv[1]).read_text()
if "releaseRuntimeClasspath - Resolved configuration" not in text or "FAILED" in text:
    raise SystemExit("Unresolved or missing runtime inventory")
expected = set(Path(__file__).with_name("reviewed-runtime-dependencies.txt").read_text().splitlines())
pattern = re.compile(r"(?:\+---|\\---)\s+([\w.-]+):([\w.-]+):([\w.-]+)(?:\s+->\s+([\w.-]+))?")
actual = {f"{g}:{a}:{resolved or v}" for g,a,v,resolved in pattern.findall(text)}
if actual != expected:
    raise SystemExit(f"Runtime dependency review required; added={sorted(actual-expected)}, missing={sorted(expected-actual)}")
print(f"Verified {len(actual)} reviewed runtime coordinates")
