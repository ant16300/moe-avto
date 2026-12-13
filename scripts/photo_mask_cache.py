"""Reuse only verified segmentation masks; all other review checks still run."""
import hashlib,io,json,os
from pathlib import Path
from importlib.metadata import version
from PIL import Image

def digest(data):
    return hashlib.sha256(data).hexdigest()

def fingerprint(model_path):
    model_path=Path(model_path)
    if not model_path.is_file():return None
    h=hashlib.sha256()
    with model_path.open("rb") as f:
        for chunk in iter(lambda:f.read(4*1024*1024),b""):h.update(chunk)
    versions={name:version(name) for name in ("rembg","onnxruntime","Pillow","numpy")}
    return digest(json.dumps({"modelSha256":h.hexdigest(),"versions":versions,
        "method":"birefnet-general/cpu/only_mask/no-postprocess/v1",
        "implementation":digest(Path(__file__).read_bytes())},sort_keys=True).encode())

def cache_key(source,model_fingerprint):
    if not model_fingerprint:return None
    return digest(f"{source.mode}:{source.width}:{source.height}:{model_fingerprint}:".encode()+source.tobytes())

def load_mask(root,key,size):
    if not key:return None
    try:
        entry=Path(root)/key
        raw=(entry/"mask.png").read_bytes()
        if len(raw)>8*1024*1024:return None
        if digest(raw)!=(entry/"sha256.txt").read_text().strip():return None
        with Image.open(io.BytesIO(raw)) as im:
            if im.mode!="L" or im.size!=size:return None
            return im.copy()
    except (OSError,ValueError):return None

def save_mask(root,key,mask):
    if not key:return
    entry=Path(root)/key
    entry.mkdir(parents=True,exist_ok=True)
    buf=io.BytesIO();mask.save(buf,"PNG")
    data=buf.getvalue()
    for name,value in (("mask.png",data),("sha256.txt",digest(data).encode())):
        tmp=entry/(name+".tmp")
        tmp.write_bytes(value);os.replace(tmp,entry/name)
