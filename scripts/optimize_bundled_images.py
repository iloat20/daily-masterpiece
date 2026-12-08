#!/usr/bin/env python3
"""Convert the bundled cover thumbnails and museum doors to WebP.

Covers come from two kinds of host: IIIF servers that already answer with a
256px rendition, and hosts (Cleveland, Städel, Whitney, Tretyakov, the Met)
that only serve one fixed-size JPEG. Both are normalised here — shrunk to fit
256px on their long side, then encoded as WebP — so every bundled cover is
the same small size whatever its museum offers. Run this after
``build_cover_thumbnails.mjs`` (or whenever the source JPEGs change), then
rebuild:

    python scripts/optimize_bundled_images.py
    python scripts/optimize_bundled_images.py --check

``--check`` exits non-zero if any JPEG remains or the cover index is stale,
so a release checklist can catch an unoptimized asset drop without rewriting
anything.
"""

from __future__ import annotations

import argparse
import io
import json
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
COVERS = ROOT / "app/src/main/assets/covers"
MUSEUM = ROOT / "app/src/main/res/drawable-nodpi"
INDEX = COVERS / "index.json"
QUALITY = 80
COVER_MAX_SIDE = 256


def webp_bytes(path: Path, quality: int, max_side: int | None = None) -> bytes:
    with Image.open(path) as im:
        im = im.convert("RGB")
        if max_side and max(im.size) > max_side:
            scale = max_side / max(im.size)
            im = im.resize((max(1, round(im.width * scale)), max(1, round(im.height * scale))), Image.LANCZOS)
        buf = io.BytesIO()
        im.save(buf, "WEBP", quality=quality, method=6)
        return buf.getvalue()


def convert_tree(directory: Path, quality: int, check: bool, max_side: int | None = None) -> list[Path]:
    jpgs = sorted(directory.glob("*.jpg"))
    if check:
        return jpgs
    for jpg in jpgs:
        webp = jpg.with_suffix(".webp")
        webp.write_bytes(webp_bytes(jpg, quality, max_side))
        jpg.unlink()
        print(f"{jpg.name} -> {webp.name} ({webp.stat().st_size} bytes)")
    return []


def rewrite_index(quality: int, check: bool) -> bool:
    data = json.loads(INDEX.read_text(encoding="utf-8"))
    changed = False
    for cover in data.get("covers", []):
        asset = cover.get("asset", "")
        if not asset.endswith(".jpg"):
            continue
        if check:
            print(f"stale index entry: {asset}")
            return False
        path = COVERS / Path(asset).name
        webp = path.with_suffix(".webp")
        if not webp.exists():
            raise SystemExit(f"missing converted asset: {webp}")
        cover["asset"] = asset[:-4] + ".webp"
        cover["bytes"] = webp.stat().st_size
        changed = True
    if changed:
        INDEX.write_text(
            json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        print(f"updated {INDEX.relative_to(ROOT)}")
    return True


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--quality", type=int, default=QUALITY)
    args = parser.parse_args()

    left = convert_tree(COVERS, args.quality, args.check, COVER_MAX_SIDE)
    left += convert_tree(MUSEUM, args.quality, args.check)
    index_ok = rewrite_index(args.quality, args.check)
    if args.check:
        if left:
            print(f"{len(left)} JPEG(s) still bundled; run without --check")
            return 1
        if not index_ok:
            return 1
        print("assets are optimized")
    return 0


if __name__ == "__main__":
    sys.exit(main())
