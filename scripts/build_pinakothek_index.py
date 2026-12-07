#!/usr/bin/env python3
"""Build ``app/src/main/assets/pinakothek_paintings.json`` from the Bavarian
State Painting Collections (Bayerische Staatsgemäldesammlungen) online
collection, which covers the Alte Pinakothek, Neue Pinakothek, Sammlung
Schack, Museum Brandhorst and the galleries in Augsburg, Aschaffenburg,
Bayreuth, Burghausen, Landshut, Schleissheim and Wurzburg (Munich, Germany).

Data source and endpoint probe (verified 2026-12-07)
-----------------------------------------------------
Collection site:  https://www.sammlung.pinakothek.de
Anonymous JSON search endpoint (no key, no auth):

    GET https://www.sammlung.pinakothek.de/api/search?phrase=&perPage=50&page=N
        &filters={"genre":"Malerei","withPicture":true}

  ``search.totalCount`` reported 11,706 paintings with a picture
  (``genre == "Malerei"``, ``imageAvailable == "available"``). Each item
  carries ``id``, ``title``, ``artistInfo.fullName``, ``date``, ``material``,
  ``inventoryId``, ``department``, ``url`` (object page) and ``image.url``
  (a 400 px preview). The record id written to the asset is the artwork
  hash from ``url`` (``/artwork/<hash>/<slug>``): ``/en/artwork/<hash>``
  resolves on its own, so the app links every work back to its object page.

The search API only hands out a 400 px preview. The server-rendered object
page embeds the full-size rendition (``q_80``, long side 1000-3000 px) as
another signed URL with the same file stem; this script reads that URL from
the object page and verifies it. The preview URL is kept as a fallback.

Rights
------
Image file names carry the museum's own licence tag: ``_CC-BY-SA_BSTGS``
(CC BY-SA 3.0, Bayerische Staatsgemäldesammlungen) or ``_CC0_BSTGS``. Only
CC-tagged images are indexed; every other record is dropped and counted.
Attribution is shown in the app together with a link to the object page.

  Terms:        https://www.sammlung.pinakothek.de/en/terms-of-use
  Object page:  https://www.sammlung.pinakothek.de/en/artwork/<hash>/<slug>

Reproducibility
---------------
List pages are fetched one at a time; object pages and image checks run in a
small worker pool (``WORKERS``) with >= 300 ms between requests per worker
and 3 retries with backoff on 429/5xx. Images are verified with a 64 KB
range request (enough to decode the pixel size) instead of downloading every
full-size rendition. Pages are sampled evenly across the whole result set so
that every department is represented. No raw cache is written to the
repository.

Usage::

    python scripts/build_pinakothek_index.py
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
ASSET = BASE / "app" / "src" / "main" / "assets" / "pinakothek_paintings.json"

API = "https://www.sammlung.pinakothek.de/api/search"
SITE = "https://www.sammlung.pinakothek.de"
UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.3
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5
PER_PAGE = 50
TARGET = 1000
WORKERS = 8
MIN_IMAGE_BYTES = 10_000

FILTERS = json.dumps({"genre": "Malerei", "withPicture": True}, separators=(",", ":"))
CDN_RE = re.compile(r"https://cdn\.thenetexperts\.info/image/authenticated/[^\"'\s<>]+")
FULL_RE = re.compile(r"/q_80/artworks/([^/?\"'\s<>]+)")
HOST_RE = re.compile(r"^https?://([^/]+)/")


def get(url: str, accept: str) -> tuple[int, str, bytes]:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": accept})
            with urllib.request.urlopen(req, timeout=40) as resp:
                return resp.status, resp.headers.get("Content-Type", ""), resp.read()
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


def get_image_head(url: str) -> tuple[int, str, bytes]:
    """Fetch only the leading 64 KB of an image (HTTP Range) to read its
    dimensions; the response time is dominated by the first byte, so this
    keeps the build short without pulling every full-size rendition. A
    server that ignores Range still answers 200, and the connection is
    closed after the first chunk."""
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": UA, "Accept": "image/*", "Range": "bytes=0-65535"},
            )
            with urllib.request.urlopen(req, timeout=40) as resp:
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


def licence_of(url: str) -> str:
    if "_CC-BY-SA_" in url:
        return "CC BY-SA 3.0"
    if "_CC0_" in url:
        return "CC0"
    return ""


# The catalogue labels anonymous works by school or nationality ("Deutsch",
# "Italienisch", "Süddeutsch", "Nürnbergisch"...); they are not artist names.
ANONYMOUS_LABEL = re.compile(r"[A-ZÄÖÜ][a-zäöüß]+")


def normalize_artist(artist: str) -> str:
    if artist.lower() in ("unbekannt", "unbekannter kuenstler", "unbekannter künstler"):
        return "Unknown"
    if ANONYMOUS_LABEL.fullmatch(artist) and (
        artist.endswith("isch") or artist in ("Deutsch", "Süddeutsch", "Norddeutsch")
    ):
        return "Unknown"
    return artist


def full_size_url(page_html: str, preview_url: str) -> str:
    """Pick the q_80 rendition that shares the preview's file stem."""
    stem = FULL_RE.sub(r"\1", preview_url.split("/artworks/")[-1]) if "/artworks/" in preview_url else ""
    if not stem:
        return ""
    for url in CDN_RE.findall(page_html):
        if "/q_80/artworks/" + stem in url:
            return url
    return ""


def main() -> None:
    skip: dict[str, int] = {}

    def dropped(reason: str) -> None:
        skip[reason] = skip.get(reason, 0) + 1

    records: list[dict] = []
    seen_ids: set[str] = set()
    seen_stems: set[str] = set()

    def verify(candidate: dict) -> tuple[str, dict | None]:
        """Worker: object page -> full-size URL -> image check. Returns
        (reason, record); ``fallback_preview_400px`` is only a note, the
        record is still returned."""
        preview = candidate["preview"]
        page_url = candidate["pageUrl"]
        image_url = ""
        status, _, html = get(page_url, "text/html")
        time.sleep(REQUEST_GAP)
        if status == 200:
            image_url = full_size_url(html.decode("utf-8", "replace"), preview)
        reason = ""
        if not image_url:
            image_url = preview
            reason = "fallback_preview_400px"

        status, ctype, blob = get_image_head(image_url)
        time.sleep(REQUEST_GAP)
        if status not in (200, 206) or not ctype.startswith("image/") or len(blob) < MIN_IMAGE_BYTES:
            if image_url is not preview:
                status, ctype, blob = get_image_head(preview)
                time.sleep(REQUEST_GAP)
                image_url = preview
            if status not in (200, 206) or not ctype.startswith("image/") or len(blob) < MIN_IMAGE_BYTES:
                return "image_unreachable", None
        dims = decode_image_size(blob)
        if not dims:
            # Rare: the SOF marker sits beyond the first 64 KB (large EXIF/ICC block).
            status, _, blob = get(image_url, "image/*")
            time.sleep(REQUEST_GAP)
            dims = decode_image_size(blob) if status == 200 else None
        if not dims:
            return "bad_dimensions", None
        record = dict(candidate["record"])
        record["imageUrl"] = image_url
        record["imageWidth"] = dims[0]
        record["imageHeight"] = dims[1]
        return reason, record

    list_url = f"{API}?phrase=&perPage={PER_PAGE}&filters={urllib.parse.quote(FILTERS, safe='')}"
    status, _, blob = get(list_url + "&page=1", "application/json")
    if status != 200:
        raise SystemExit(f"list endpoint returned {status}")
    first = json.loads(blob.decode("utf-8", "replace"))
    total = first["search"]["totalCount"]
    pages = (total + PER_PAGE - 1) // PER_PAGE
    print(f"api reports {total} paintings with a picture on {pages} pages", flush=True)
    time.sleep(REQUEST_GAP)

    wanted_pages = max(1, -(-TARGET // PER_PAGE))
    step = max(1, pages // wanted_pages)
    page_numbers = list(range(1, pages + 1, step))[:wanted_pages]
    if page_numbers and page_numbers[-1] != pages and len(page_numbers) < wanted_pages:
        page_numbers.append(pages)

    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
        for page in page_numbers:
            if len(records) >= TARGET:
                break
            status, _, blob = get(list_url + f"&page={page}", "application/json")
            time.sleep(REQUEST_GAP)
            if status != 200:
                dropped("list_unreachable")
                continue
            items = json.loads(blob.decode("utf-8", "replace")).get("items", [])

            # Serial pass: cheap field checks and de-duplication, in listing order.
            candidates: list[dict] = []
            for it in items:
                if it.get("type") != "artwork" or it.get("genre") != "Malerei":
                    dropped("not_painting")
                    continue
                if it.get("imageAvailable") != "available":
                    dropped("no_image")
                    continue
                oid = clean(it.get("url")).split("/artwork/")[-1].split("/")[0]
                if not oid or not re.fullmatch(r"[A-Za-z0-9]+", oid):
                    dropped("bad_id")
                    continue
                if oid in seen_ids:
                    dropped("duplicate_id")
                    continue
                title = clean(it.get("title"))
                artist = clean((it.get("artistInfo") or {}).get("fullName"))
                if not title or not artist:
                    dropped("missing_title_or_artist")
                    continue
                preview = clean((it.get("image") or {}).get("url"))
                if not preview.startswith("https://"):
                    dropped("no_image")
                    continue
                stem = preview.split("/artworks/")[-1]
                if stem in seen_stems:
                    dropped("duplicate_image")
                    continue
                licence = licence_of(preview)
                if not licence:
                    dropped("not_cc_licensed")
                    continue
                seen_ids.add(oid)
                seen_stems.add(stem)
                candidates.append({
                    "preview": preview,
                    "pageUrl": f"{SITE}/en/artwork/{oid}",
                    "record": {
                        "id": oid,
                        "title": title,
                        "artist": normalize_artist(artist),
                        "year": clean(it.get("date")),
                        "medium": clean(it.get("material")),
                        "accession": clean(it.get("inventoryId")),
                        "department": clean(it.get("department")),
                        "pageUrl": f"{SITE}/en/artwork/{oid}",
                        "license": licence,
                    },
                })

            # Parallel pass: object pages and image checks, results kept in listing order.
            for reason, record in pool.map(verify, candidates):
                if reason:
                    dropped(reason)
                if record is None:
                    continue
                if len(records) >= TARGET:
                    break
                records.append(record)
            print(f"page {page}: kept {len(records)} / {TARGET}", flush=True)

    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), "duplicate images"

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(records, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    print(f"\nwrote {ASSET}: {len(records)} paintings", flush=True)
    print("skip reasons:", json.dumps(skip, ensure_ascii=False, indent=1), flush=True)
    print("licences:", json.dumps({l: sum(1 for r in records if r["license"] == l)
                                  for l in sorted({r["license"] for r in records})}), flush=True)
    print("departments:", json.dumps({d: sum(1 for r in records if r["department"] == d)
                                      for d in sorted({r["department"] for r in records})},
                                     ensure_ascii=False), flush=True)
    domains = sorted({m.group(1) for m in (HOST_RE.match(r["imageUrl"]) for r in records) if m})
    print("image domains:", domains, flush=True)


if __name__ == "__main__":
    main()
