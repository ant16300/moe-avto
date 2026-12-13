"""Normalize Wikimedia SHA-1 metadata and compare pinned source revisions."""
import re

def normalize_sha1(value):
    if not isinstance(value, str):
        raise ValueError("invalid source SHA-1")
    value = value.strip().lower()
    if re.fullmatch(r"[a-f0-9]{40}", value):
        return value
    if re.fullmatch(r"[0-9a-z]{1,31}", value):
        number = int(value, 36)
        if number < 1 << 160:
            return f"{number:040x}"
    raise ValueError("invalid source SHA-1")

def require_source_revision(current, pinned=""):
    current = normalize_sha1(current)
    if pinned and current != normalize_sha1(pinned):
        raise ValueError("source revision changed since discovery")
    return current
