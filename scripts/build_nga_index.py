#!/usr/bin/env python3
"""Build app/src/main/assets/nga_paintings.json from the NGA open data dump.

Source: https://github.com/NationalGalleryOfArt/opendata (CC0).
That repository has no API and no per-object endpoint, so the app ships a
curated index instead of querying it at runtime:

    curl -L -o nga.zip \\
      https://codeload.github.com/NationalGalleryOfArt/opendata/zip/refs/heads/main
    python scripts/build_nga_index.py nga.zip

Filters applied:
  * classification == "Painting"      (the wing only shows paintings)
  * isvirtual != "1"                  (skip records that are not physical works)
  * published image with openaccess=1 and viewtype=primary
  * non-empty title and attribution

Image URLs are rebuilt from the image uuid in Kotlin (NgaIndex), so the asset
stores only what the API dump cannot synthesise: title, artist, date, uuid.
"""

import csv
import io
import json
import os
import sys
import zipfile

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets",
                   "nga_paintings.json")


def rows(zf, name):
    with zf.open(name) as f:
        yield from csv.DictReader(io.TextIOWrapper(f, encoding="utf-8-sig", newline=""))


def clean(text):
    # Some titles carry the museum's own line breaks or double spaces.
    return " ".join((text or "").replace("\r", " ").replace("\n", " ").split())


def main(zip_path):
    with zipfile.ZipFile(zip_path) as zf:
        names = zf.namelist()
        objects_csv = next(n for n in names if n.endswith("data/objects.csv"))
        images_csv = next(n for n in names if n.endswith("data/published_images.csv"))

        paintings = {}
        for row in rows(zf, objects_csv):
            if row["classification"] != "Painting" or row["isvirtual"] == "1":
                continue
            title = clean(row["title"])
            artist = clean(row["attribution"])
            if not title or not artist:
                continue
            paintings[row["objectid"]] = {
                "id": row["objectid"],
                "title": title,
                "artist": artist,
                "date": clean(row["displaydate"]) or row["beginyear"],
            }

        seen = set()
        for row in rows(zf, images_csv):
            if row["openaccess"] != "1" or row["viewtype"] != "primary":
                continue
            oid = row["depictstmsobjectid"]
            if oid not in paintings or oid in seen:
                continue
            seen.add(oid)
            paintings[oid]["uuid"] = row["uuid"]

    items = [p for p in paintings.values() if p.get("uuid")]
    items.sort(key=lambda p: int(p["id"]))

    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(items, f, ensure_ascii=False, separators=(",", ":"))

    size = os.path.getsize(OUT) / 1024
    print(f"wrote {OUT}: {len(items)} paintings, {size:.0f} KB")
    for p in items[:3]:
        print("  ", p["title"][:36], "|", p["artist"][:28], "|", p["date"])


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: build_nga_index.py <opendata.zip>")
    main(sys.argv[1])
