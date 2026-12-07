#!/usr/bin/env python3
"""Build ``app/src/main/assets/whitney_paintings.json`` from the Whitney Museum
of American Art public collection API (New York, USA).

Data source and endpoint probe (verified 2026-12-07)
-----------------------------------------------------
Collection site:  https://whitney.org/collection
Anonymous JSON:API list endpoint (no key, no auth):

    GET https://whitney.org/api/artworks?q[classification_eq]=Paintings&page=N&per_page=100

  ``meta.total`` reported 2,626 paintings (``classification == "Paintings"``).
  Each record carries ``id``, ``title``, ``display_artist_text``,
  ``display_date``, ``medium``, ``accession_number`` and ``images[].url``.
  The object page is ``https://whitney.org/collection/works/<id>``.

Images are served from the museum's own media host::

    https://whitneymedia.org/assets/artwork/<id>/<accession>_cropped.jpg

  Renditions are 1000–1600 px on the long side (JPEG). Every selected URL is
  checked with a 64 KB range request: HTTP 200/206, ``Content-Type: image/*``,
  dimensions decoded from the leading JPEG bytes.

Selection
---------
Paintings only (the museum's own ``Paintings`` classification), taken in API
order (newest catalogue entries first) until ``TARGET`` records with a
verified image are collected. Works without an image are skipped.

Rights
------
The museum holds or manages the rights in the images and artist estates;
no open licence is granted. Images are shown in this personal, non-commercial
app for study only, with attribution to the Whitney Museum of American Art
and a link to the object page. This index must not be labelled CC0.

  Terms:        https://whitney.org/visit/image-use
  Object page:  https://whitney.org/collection/works/<id>

Reproducibility
---------------
List pages are fetched one at a time; image checks run in a small worker
pool (``WORKERS``) with >= 300 ms between requests per worker, 3 retries
with backoff on 429/5xx. No raw cache is written to the repository.

Usage::

    python scripts/build_whitney_index.py
"""

import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
ASSET = BASE / "app" / "src" / "main" / "assets" / "whitney_paintings.json"

API = "https://whitney.org/api/artworks"
PAGE_URL = "https://whitney.org/collection/works/{id}"
UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.3
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5
PER_PAGE = 100
TARGET = 1000
WORKERS = 6
MIN_IMAGE_BYTES = 10_000

CLASS_FILTER = "q[classification_eq]=Paintings"
HOST_RE = re.compile(r"^https?://([^/]+)/")


def fetch_json(url: str) -> dict:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            req = urllib.request.Request(
                url, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8", "replace"))
        except urllib.error.HTTPError as exc:
            last = exc
            if exc.code in (429, 500, 502, 503, 504):
                time.sleep(BACKOFF_BASE * (attempt + 1))
                continue
            raise
        except Exception as exc:  # noqa: BLE001 - transient network layer
            last = exc
            time.sleep(BACKOFF_BASE * (attempt + 1))
    raise last  # type: ignore[misc]


def fetch_image_head(url: str) -> tuple[int, str, bytes]:
    """Fetch only the leading 64 KB of an image (HTTP Range) to read its
    dimensions; the response time is dominated by the first byte, so this
    keeps the build short without pulling every full rendition."""
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": UA, "Accept": "image/*", "Range": "bytes=0-65535"},
            )
            with urllib.request.urlopen(req, timeout=30) as resp:
                return resp.status, resp.headers.get("Content-Type", ""), resp.read(65536)
        except urllib.error.HTTPError as exc:
            last = exc
            if exc.code in (429, 500, 502, 503, 504):
                time.sleep(BACKOFF_BASE * (attempt + 1))
                continue
            return exc.code, "", b""
        except Exception as exc:  # noqa: BLE001
            last = exc
            time.sleep(BACKOFF_BASE * (attempt + 1))
    raise last  # type: ignore[misc]


def decode_image_size(data: bytes) -> tuple[int, int] | None:
    """Minimal JPEG/PNG size decoder."""
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        w = int.from_bytes(data[16:20], "big")
        h = int.from_bytes(data[20:24], "big")
        return w, h
    if data[:2] == b"\xff\xd8":
        i = 2
        while i + 9 < len(data):
            if data[i] != 0xFF:
                i += 1
                continue
            marker = data[i + 1]
            if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7,
                          0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                h = int.from_bytes(data[i + 5:i + 7], "big")
                w = int.from_bytes(data[i + 7:i + 9], "big")
                return w, h
            if 0xD0 <= marker <= 0xD9:
                i += 2
                continue
            seg = int.from_bytes(data[i + 2:i + 4], "big")
            i += 2 + seg
    return None


def clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    return " ".join(text.replace("\r", " ").replace("\n", " ").split())


def main() -> None:
    skip: dict[str, int] = {}

    def dropped(reason: str) -> None:
        skip[reason] = skip.get(reason, 0) + 1

    records: list[dict] = []
    seen_ids: set[str] = set()
    seen_images: set[str] = set()

    def verify(candidate: dict) -> tuple[str, dict | None]:
        """Worker: check one candidate's image; return (reason, record)."""
        status, ctype, blob = fetch_image_head(candidate["imageUrl"])
        time.sleep(REQUEST_GAP)
        if status not in (200, 206) or not ctype.startswith("image/") or len(blob) < MIN_IMAGE_BYTES:
            return "image_unreachable", None
        dims = decode_image_size(blob)
        if not dims:
            return "bad_dimensions", None
        return "", {**candidate, "imageWidth": dims[0], "imageHeight": dims[1]}

    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
        page = 1
        total = None
        while len(records) < TARGET:
            url = f"{API}?{urllib.parse.quote(CLASS_FILTER, safe='=[]&=')}&page={page}&per_page={PER_PAGE}"
            try:
                doc = fetch_json(url)
            except Exception as exc:  # noqa: BLE001
                print(f"list fetch failed page {page}: {exc}", flush=True)
                dropped("list_unreachable")
                break
            time.sleep(REQUEST_GAP)
            if total is None:
                total = doc.get("meta", {}).get("total")
                print(f"api reports {total} paintings", flush=True)
            rows = doc.get("data", [])
            if not rows:
                break

            # Serial pass: cheap field checks and de-duplication, in API order.
            candidates: list[dict] = []
            for row in rows:
                a = row.get("attributes", {})
                oid = str(row.get("id") or "")
                if not oid:
                    dropped("bad_id")
                    continue
                if oid in seen_ids:
                    dropped("duplicate_id")
                    continue
                if a.get("classification") != "Paintings":
                    dropped("not_painting")
                    continue
                title = clean(a.get("title"))
                artist = clean(a.get("display_artist_text"))
                if not title or not artist:
                    dropped("missing_title_or_artist")
                    continue
                images = a.get("images") or []
                image_url = clean(images[0].get("url")) if images else ""
                if not image_url.startswith("https://"):
                    dropped("no_image")
                    continue
                if image_url in seen_images:
                    dropped("duplicate_image")
                    continue
                seen_ids.add(oid)
                seen_images.add(image_url)
                candidates.append({
                    "id": oid,
                    "title": title,
                    "artist": artist,
                    "year": clean(a.get("display_date")),
                    "medium": clean(a.get("medium")),
                    "accession": clean(a.get("accession_number")),
                    "pageUrl": PAGE_URL.format(id=oid),
                    "imageUrl": image_url,
                })

            # Parallel pass: image checks, results kept in listing order.
            for reason, record in pool.map(verify, candidates):
                if record is None:
                    dropped(reason)
                    continue
                if len(records) >= TARGET:
                    break
                records.append(record)
            print(f"page {page}: kept {len(records)} / {TARGET}", flush=True)
            if not doc.get("links", {}).get("next"):
                break
            page += 1

    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), "duplicate images"

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(records, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    print(f"\nwrote {ASSET}: {len(records)} paintings", flush=True)
    print("skip reasons:", json.dumps(skip, ensure_ascii=False, indent=1), flush=True)
    domains = sorted({m.group(1) for m in (HOST_RE.match(r["imageUrl"]) for r in records) if m})
    print("image domains:", domains, flush=True)


if __name__ == "__main__":
    main()
