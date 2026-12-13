"""Cache verified original bytes, never license metadata or approval decisions."""
import hashlib
import os
import re
from pathlib import Path

LIMIT=16*1024*1024

def path_for(root,sha):
    if not re.fullmatch(r"[a-f0-9]{40}",sha):
        raise ValueError("Invalid source revision")
    return Path(root)/(sha+".source")

def load(root,sha):
    path=path_for(root,sha)
    try:
        if path.stat().st_size>LIMIT:return None
        with path.open("rb") as stream:data=stream.read(LIMIT+1)
        if len(data)>LIMIT or hashlib.sha1(data).hexdigest()!=sha:return None
        return data
    except OSError:return None

def save(root,sha,data):
    if len(data)>LIMIT or hashlib.sha1(data).hexdigest()!=sha:
        raise ValueError("Invalid original bytes")
    path=path_for(root,sha)
    path.parent.mkdir(parents=True,exist_ok=True)
    tmp=path.with_suffix(".tmp")
    tmp.write_bytes(data)
    os.replace(tmp,path)
