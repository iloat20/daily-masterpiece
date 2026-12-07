#!/usr/bin/env python3
"""Build ``app/src/main/assets/nationalgallery_paintings.json`` from The National
Gallery, London online collection (United Kingdom).

Data source and endpoint probe (verified 2026-12-07)
-----------------------------------------------------
Collection portal: https://www.nationalgallery.org.uk/paintings/explore-the-collection

The legacy ``/paintings/search-the-collection`` URL 301-redirects to
``/paintings/explore-the-collection``. The page loads its works through a POST
back to the same path (Umbraco surface). The browser posts the serialised form
plus the range ``fi`` / ``la`` (first / last record numbers) and ``viids``
(viewed ids). Two hidden controls drive ordering:

  * ``ob``    sort order: ``ArtistAsc`` / ``ArtistDesc`` / ``DateAsc`` /
               ``DateDesc`` / ``Random`` / ``Relevance``.
  * ``obiuc``  ``0`` = server default (Random, non-reproducible); ``1`` = the
               visitor's chosen order is honoured. ``ob=ArtistAsc`` is ignored
               unless ``obiuc=1`` is also sent.

The enumeration therefore posts ``ob=ArtistAsc&obiuc=1&fi=<first>&la=<last>``
with 30 records per page; the panel reports ``data-total-item-count`` (2666 on
probe). Each result card exposes:

  * ``data-full-image-url``  full (non-cropped) work image under ``/media/...``
  * title link ``/paintings/<slug>``
  * artist line and "Date made" row.

Per-object page
---------------
Each ``/paintings/<slug>`` HTML page carries a definition list with rows:
``Full title``, ``Artist``, ``Artist dates``, ``Date made``,
``Medium and support``, ``Dimensions``, ``Acquisition credit``,
``Inventory number``, ``Location``, ``Collection``, ``Previous owners``.

The same page links a IIIF Presentation 3 manifest at
``<slug>?altTemplate=PaintingManifest&zoomImageType=Front``. On probe the
manifest returns ``application/json`` for works with a Front pyramid image;
some older/unillustrated works 404. The manifest body exposes the IIIF image
service id and the canvas full-resolution width/height. When the manifest has
no usable service, the card ``/media`` image is used instead.

Painting filter
---------------
Only paintings are kept. A record survives when its "Medium and support"
mentions an easel/fresco painting technique (``oil``, ``tempera``,
``fresco`` or ``encaustic``). Drawings (pencil/chalk/ink/wash/watercolour),
prints, sculpture and decorative arts are dropped with reason
``non_painting_medium``.

Images
------
Only URLs returning HTTP 200 (or 206 on a Range probe) with an ``image/*``
Content-Type are shipped. Preferred image: the IIIF service rendered inside a
``!1200,1200`` max box; fallback: the card ``/media`` image with the 575 px
range upgraded to 1200 px. (The IIIF pyramid server caps renders at an 800 px
long edge regardless of the requested size.) Width/height are decoded from the
fetched JPEG/PNG header for every shipped record.

Rights (quoted from https://www.nationalgallery.org.uk/terms-of-use)
--------------------------------------------------------------------
"Certain images from the Website are made available for download for
non-commercial purposes, subject to a creative commons licence (currently
CC BY NC ND 4.0). Key facts in relation to paintings in our collection are
made available for download under a creative commons licence (currently CC0)."

"Where any of the items on the Website are being republished or copied to
others, the source of the content must be identified and the copyright status
acknowledged. For example, “Leonardo, The Virgin of the Rocks, 1491–1508
Photo © The National Gallery, London”."

The commercial picture library (nationalgalleryimages.co.uk) sits behind a
JavaScript/Cloudflare challenge and could not be inspected anonymously; the
terms above are the accessible governing statement.

Reproducibility
---------------
Single-threaded, >=300 ms between requests, 3 retries with exponential backoff
on 429/5xx. No repository-local cache is written: raw responses stay in memory
for the run. The emitted JSON is sorted by id and is byte-stable.

Usage::

    python scripts/build_nationalgallery_index.py
"""

import html
import json
import re
import sys
import time
import urllib.error
import urllib.request
import http.cookiejar
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
ASSET = BASE / "app" / "src" / "main" / "assets" / "nationalgallery_paintings.json"

LIST_URL = "https://www.nationalgallery.org.uk/paintings/explore-the-collection"
HOST = "https://www.nationalgallery.org.uk"
PAGE_SIZE = 30

UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.35          # seconds between requests (single threaded)
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5

ID_RE = re.compile(r"[A-Za-z0-9_-]+")

# Medium keywords that mark an easel / panel / fresco painting.
PAINTING_MEDIUM_RE = re.compile(r"oil|tempera|fresco|encaustic", re.I)

_cookiejar = http.cookiejar.CookieJar()
_opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(_cookiejar))


def _request(url: str, *, method: str = "GET", data: bytes | None = None,
             ctype: str | None = None) -> urllib.request.Request:
    if data is not None and method == "GET":
        method = "POST"
    r = urllib.request.Request(url, data=data, method=method)
    r.add_header("User-Agent", UA)
    r.add_header("Accept-Language", "en")
    if ctype:
        r.add_header("Content-Type", ctype)
    if data is not None:
        r.add_header("X-Requested-With", "XMLHttpRequest")
    return r


def _open(url: str, *, data: bytes | None = None, ctype: str | None = None):
    return _opener.open(_request(url, data=data, ctype=ctype), timeout=30)


def fetch_text(url: str) -> str:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            with _open(url) as resp:
                return resp.read().decode("utf-8", "replace")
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


def post_listing(first: int, last: int) -> str:
    body = f"ob=ArtistAsc&obiuc=1&fi={first}&la={last}&viids=".encode()
    last_exc: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            with _open(LIST_URL, data=body,
                       ctype="application/x-www-form-urlencoded") as resp:
                return resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as exc:
            last_exc = exc
            if exc.code in (429, 500, 502, 503, 504):
                time.sleep(BACKOFF_BASE * (attempt + 1))
                continue
            raise
        except Exception as exc:  # noqa: BLE001
            last_exc = exc
            time.sleep(BACKOFF_BASE * (attempt + 1))
    raise last_exc  # type: ignore[misc]


CARD_RE = re.compile(
    r'data-full-image-url="([^"]*)"[^>]*>.*?<div class="title">\s*'
    r'<a href="/paintings/([a-z0-9][a-z0-9-]*)"[^>]*>(.*?)</a>\s*</div>\s*'
    r'<div class="description">(.*?)</div>\s*<div class="data-row">(.*?)</div>',
    re.S)
TOTAL_RE = re.compile(r'data-total-item-count="(\d+)"')


def clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    text = html.unescape(re.sub(r"<[^>]+>", "", text))
    return " ".join(text.replace("\r", " ").replace("\n", " ").split())


def parse_listing(htmltext: str) -> tuple[list[dict], int]:
    cards: list[dict] = []
    for m in CARD_RE.finditer(htmltext):
        image, slug, title, desc, date = m.groups()
        artist = clean(desc)
        artist = re.sub(r"^Artist:\s*", "", artist)
        date = clean(date)
        date = re.sub(r"^Date made:\s*", "", date)
        cards.append({
            "slug": slug,
            "title": clean(title),
            "artist": artist,
            "year": date,
            "image": html.unescape(image),
        })
    total = -1
    tm = TOTAL_RE.search(htmltext)
    if tm:
        total = int(tm.group(1))
    return cards, total


def enumerate_listing() -> list[dict]:
    # Warm the session cookie the surface expects.
    fetch_text(LIST_URL)
    seen: dict[str, dict] = {}
    first, page = 1, 0
    total = -1
    while True:
        htmltext = post_listing(first, first + PAGE_SIZE - 1)
        cards, reported = parse_listing(htmltext)
        if reported >= 0:
            total = reported
        new = 0
        for card in cards:
            if card["slug"] not in seen:
                seen[card["slug"]] = card
                new += 1
        page += 1
        print(f"listing page {page}: {len(cards)} cards, "
              f"cumulative {len(seen)} (total={total})", flush=True)
        if not cards or new == 0:
            break
        if total > 0 and first >= total:
            break
        first += PAGE_SIZE
        time.sleep(REQUEST_GAP)
    return list(seen.values())


ROW_RE = re.compile(r"<dt>([^<]+)</dt>\s*<dd>(.*?)</dd>", re.S)


def parse_object(htmltext: str) -> dict[str, str]:
    rows: dict[str, str] = {}
    for key, value in ROW_RE.findall(htmltext):
        rows[key.strip()] = clean(value)
    return rows


def fetch_manifest(slug: str) -> dict:
    """Return IIIF service id + canvas dims; empty values when unavailable."""
    url = (f"{HOST}/paintings/{slug}?altTemplate=PaintingManifest"
           "&zoomImageType=Front")
    try:
        with _open(url) as resp:
            ctype = resp.headers.get("Content-Type", "")
            body = resp.read().decode("utf-8", "replace")
        if not ctype.startswith("application/json"):
            return {"status": "non_json"}
        manifest = json.loads(body)
        canvas = (manifest.get("items") or [{}])[0]
        service = ""
        try:
            body_node = canvas["items"][0]["items"][0]["body"]
            service = (body_node.get("service") or [{}])[0].get("id", "")
        except (KeyError, IndexError, TypeError):
            service = ""
        return {
            "status": "ok",
            "service": service,
            "width": canvas.get("width") or 0,
            "height": canvas.get("height") or 0,
        }
    except urllib.error.HTTPError as exc:
        return {"status": "404" if exc.code == 404 else f"http_{exc.code}"}
    except Exception:  # noqa: BLE001
        return {"status": "error"}


def fetch_partial(url: str) -> tuple[int, str, bytes]:
    """Range GET the first 32 KB; return (status, content-type, bytes)."""
    req = _request(url)
    req.add_header("Range", "bytes=0-32767")
    with _opener.open(req, timeout=30) as resp:
        return resp.status, resp.headers.get("Content-Type", ""), resp.read()


def check_image(url: str) -> tuple[bool, str, tuple[int, int] | None, bytes]:
    """Verify the image returns 200/206 image/* and decode its dimensions.

    One partial GET doubles as the liveness probe and the size source; a full
    GET is the fallback if the partial header does not carry the JPEG/PNG SOF.
    """
    last_ct = ""
    for attempt in range(RETRY_LIMIT):
        try:
            status, ct, data = fetch_partial(url)
            if status in (200, 206) and ct.startswith("image/"):
                dims = decode_image_size(data)
                if dims is None:
                    data = fetch_bytes(url)
                    dims = decode_image_size(data)
                return True, ct, dims, data
            last_ct = ct
        except urllib.error.HTTPError as exc:
            if exc.code not in (429, 500, 502, 503, 504):
                return False, "", None, b""
            time.sleep(BACKOFF_BASE * (attempt + 1))
        except Exception:  # noqa: BLE001
            return False, "", None, b""
    return False, last_ct, None, b""


def decode_image_size(data: bytes) -> tuple[int, int] | None:
    """Minimal JPEG/PNG size decoder for records missing API dimensions."""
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
            seg = int.from_bytes(data[i + 2:i + 4], "big")
            i += 2 + seg
    return None


def fetch_bytes(url: str, *, partial: bool = False) -> bytes:
    req = _request(url)
    if partial:
        req.add_header("Range", "bytes=0-32767")
    with _opener.open(req, timeout=30) as resp:
        return resp.read()


def card_image_url(card_image: str) -> str:
    """Upgrade the listing card image to a 1200 px range, absolute URL."""
    url = card_image
    if not url.startswith("/"):
        return ""
    url = re.sub(r"width=575", "width=1200", url)
    url = re.sub(r"height=575", "height=1200", url)
    return HOST + url


def make_id(inventory: str, slug: str) -> str:
    base = inventory or slug
    sid = re.sub(r"[^A-Za-z0-9_-]", "-", base)
    sid = re.sub(r"-+", "-", sid).strip("-")
    return sid or slug


def main() -> None:
    listing = enumerate_listing()
    print(f"listing records fetched: {len(listing)}", flush=True)

    skip: dict[str, int] = {}
    manifest_tally: dict[str, int] = {}
    checked = 0
    kept_images: set[str] = set()
    records: list[dict] = []
    seen_ids: set[str] = set()

    for card in listing:
        slug = card["slug"]
        page_url = f"{HOST}/paintings/{slug}"
        try:
            htmltext = fetch_text(page_url)
        except Exception as exc:  # noqa: BLE001
            skip["object_fetch_error"] = skip.get("object_fetch_error", 0) + 1
            print(f"  object fetch failed: {slug}: {exc}", flush=True)
            continue

        meta = parse_object(htmltext)

        title = meta.get("Full title") or card["title"]
        artist = meta.get("Artist") or card["artist"]
        if not title:
            skip["no_title"] = skip.get("no_title", 0) + 1
            continue

        medium = meta.get("Medium and support", "")
        if not PAINTING_MEDIUM_RE.search(medium):
            skip["non_painting_medium"] = skip.get("non_painting_medium", 0) + 1
            continue

        manifest = fetch_manifest(slug)
        manifest_tally[manifest["status"]] = manifest_tally.get(
            manifest["status"], 0) + 1
        time.sleep(REQUEST_GAP)

        service = manifest.get("service", "")
        image_url = ""
        if service:
            image_url = service + "/full/!1200,1200/0/default.jpg"
        if not image_url:
            image_url = card_image_url(card["image"])
        if not image_url or "ImageUnavailableThumbnail" in image_url:
            skip["no_image"] = skip.get("no_image", 0) + 1
            continue
        if image_url in kept_images:
            skip["duplicate_image"] = skip.get("duplicate_image", 0) + 1
            continue

        ok, _ct, dims, _data = check_image(image_url)
        checked += 1
        if checked % 50 == 0:
            print(f"image check: {checked} checked, {len(records)} kept",
                  flush=True)
        if not ok:
            skip["image_unreachable"] = skip.get("image_unreachable", 0) + 1
            continue
        time.sleep(REQUEST_GAP)

        if dims is None or dims[0] <= 0 or dims[1] <= 0:
            skip["bad_dimensions"] = skip.get("bad_dimensions", 0) + 1
            continue
        width, height = dims

        inventory = meta.get("Inventory number", "")
        oid = make_id(inventory, slug)
        if not ID_RE.fullmatch(oid) or oid in seen_ids:
            skip["duplicate_or_bad_id"] = skip.get(
                "duplicate_or_bad_id", 0) + 1
            continue
        seen_ids.add(oid)
        kept_images.add(image_url)

        records.append({
            "id": oid,
            "title": title,
            "artist": artist or "Unknown",
            "year": meta.get("Date made") or card["year"],
            "medium": medium,
            "size": meta.get("Dimensions", ""),
            "accession": inventory,
            "imageUrl": image_url,
            "imageWidth": int(width),
            "imageHeight": int(height),
        })

    records.sort(key=lambda r: r["id"])

    # Final invariants: unique ids, unique image URLs, every image checked.
    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), \
        "duplicate images"

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(
        json.dumps(records, ensure_ascii=False, indent=1) + "\n",
        encoding="utf-8",
    )

    print(f"\nwrote {ASSET}: {len(records)} paintings", flush=True)
    print(f"image probes: {checked}; 200/206 image/*: {len(records)} "
          f"({(len(records) / checked * 100):.1f}% pass)" if checked else
          "no images checked", flush=True)
    print("manifest status:", json.dumps(manifest_tally, ensure_ascii=False),
          flush=True)
    print("skip reasons:", json.dumps(skip, ensure_ascii=False, indent=1),
          flush=True)
    domains = sorted({re.sub(r"^https?://([^/]+)/.*", r"\1", r["imageUrl"])
                      for r in records})
    print("image domains:", domains, flush=True)
    if len(records) < 500:
        print(f"WARNING: only {len(records)} paintings (target >= 500)",
              flush=True)
        sys.exit(2)


if __name__ == "__main__":
    main()
