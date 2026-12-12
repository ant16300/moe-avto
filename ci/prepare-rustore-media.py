"""Fit actual app screenshots into store portrait dimensions, preserving all UI."""
from pathlib import Path
import sys
from PIL import Image, ImageOps

icon, directory = Path(sys.argv[1]), Path(sys.argv[2])
with Image.open(icon) as image:
    assert image.size == (512, 512), image.size
    rgba = image.convert("RGBA")
    canvas = Image.new("RGBA", (512, 512), "#16242A")
    canvas.alpha_composite(rgba)
    canvas.convert("RGB").save(icon, optimize=True)
assert icon.stat().st_size <= 3_000_000
files = sorted(directory.glob("*.png"))
assert 3 <= len(files) <= 10
for path in files:
    with Image.open(path) as source:
        source = source.convert("RGB")
        assert source.height > source.width
        fitted = ImageOps.contain(source, (1080, 1920), Image.Resampling.LANCZOS)
        canvas = Image.new("RGB", (1080, 1920), source.getpixel((0, 0)))
        canvas.paste(fitted, ((1080 - fitted.width)//2, (1920 - fitted.height)//2))
        canvas.save(path, optimize=True)
    assert path.stat().st_size <= 3_000_000, path
