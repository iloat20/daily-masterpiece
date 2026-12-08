"""Tile candidate works into one labelled contact sheet so a curator can see
what a catalogue row actually looks like before it is written into the year.

    python scripts/contact_sheet.py candidates.json out.jpg [cols=6] [cell=260]

candidates.json: [{"label": "ngl:NG3863 Sunflowers", "url": "https://..."}, ...]
"""
import io
import json
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor

from PIL import Image, ImageDraw, ImageFont

UA = "Mozilla/5.0 (daily-masterpiece-dataset/4.0)"
FONT = None
for candidate in (r"C:\Windows\Fonts\msyh.ttc", r"C:\Windows\Fonts\simhei.ttf", r"C:\Windows\Fonts\simsun.ttc"):
    try:
        FONT = ImageFont.truetype(candidate, 15)
        break
    except OSError:
        continue
if FONT is None:
    FONT = ImageFont.load_default()


def load(item):
    try:
        req = urllib.request.Request(item["url"], headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=40) as r:
            data = r.read()
        img = Image.open(io.BytesIO(data))
        img.load()
        return item, img.convert("RGB")
    except Exception as e:  # noqa: BLE001
        return item, str(e)[:40]


def main():
    src, out = sys.argv[1], sys.argv[2]
    cols = int(sys.argv[3]) if len(sys.argv) > 3 else 6
    cell = int(sys.argv[4]) if len(sys.argv) > 4 else 260
    items = json.load(open(src, encoding="utf-8"))
    with ThreadPoolExecutor(8) as pool:
        results = list(pool.map(load, items))
    label_h = 38
    rows = (len(results) + cols - 1) // cols
    sheet = Image.new("RGB", (cols * cell, rows * (cell + label_h)), (24, 24, 24))
    draw = ImageDraw.Draw(sheet)
    for i, (item, img) in enumerate(results):
        x, y = (i % cols) * cell, (i // cols) * (cell + label_h)
        if isinstance(img, Image.Image):
            img.thumbnail((cell - 6, cell - 6))
            sheet.paste(img, (x + 3 + (cell - 6 - img.width) // 2, y + 3 + (cell - 6 - img.height) // 2))
        label = item["label"]
        if not isinstance(img, Image.Image):
            label = f"[x] {label}"
        draw.text((x + 4, y + cell + 2), label[:44], fill=(220, 220, 220), font=FONT)
    sheet.save(out, quality=82)
    print(out, sheet.size, "failed:", sum(1 for _, img in results if not isinstance(img, Image.Image)))


if __name__ == "__main__":
    main()
