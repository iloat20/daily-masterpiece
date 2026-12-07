#!/usr/bin/env python3
"""Build ``app/src/main/assets/staedel_paintings.json`` from the Städel Museum
Digital Collection (Frankfurt am Main, Germany).

Data source and endpoint probe (verified 2026-12-06)
----------------------------------------------------
Collection portal: https://sammlung.staedelmuseum.de/en

OAI-PMH probe:
  * ``https://sammlung.staedelmuseum.de/oai?verb=Identify``  -> 301 to
    ``/en/oai?verb=Identify``.
  * Every OAI verb (Identify, ListMetadataFormats, ListSets, ListRecords,
    GetRecord) and both metadataPrefixes (``lido``, ``oai_dc``) return
    ``Content-Type: text/html`` — not an OAI XML response. The endpoint is
    gated behind a name/e-mail registration protected by a reCAPTCHA signup form,
    so it cannot be harvested anonymously. The museum states its metadata for
    public-domain works is CC0 1.0, but the OAI service itself requires an
    approved account.
  * Public, unauthenticated route used here: the portal's own JSON search API::

      GET https://sammlung.staedelmuseum.de/api/search

    Facet filter ``f=object:term(48)`` selects ``painting (artwork)``
    (941 records in the default scope; ``flags=allScopes`` additionally includes
    loans and is intentionally not used). Pagination param is ``p`` (page
    number); each page returns ~130 documents. Document fields:
    ``id`` (internal, unique), ``number`` (inventory / accession), ``title``,
    ``creator``, ``production`` (date), ``physical`` (medium), ``dimensions``,
    ``copyright``, ``image{alt,width,height,srcset}``, ``url``.

Rights filter
-------------
A document whose ``copyright`` field is an empty string renders on its work page
as Picture Copyright **"Public Domain"**; a non-empty ``© ...`` string is
rights-restricted and is excluded. Cross-checked 5 PD / 5 restricted records
against their work pages: the split matches 10/10.

Images
------
The srcset lists ``thumb-sm / thumb-md / thumb-lg / thumb-xl``; the last entry
(``thumb-xl``, ``.jpg`` or ``.webp``) is served straight from the museum CDN
(``https://cdn.staedelmuseum.de``, CloudFront, no cookie or Referer gate).
Every URL is checked with HEAD (Range-0 GET fallback); only records returning
HTTP 200 with a ``image/*`` Content-Type survive. Width/height come from the
API record; if absent they are decoded from the fetched bytes (JPEG/PNG).

Reproducibility
---------------
Single-threaded, >=300 ms between requests, 3 retries with exponential backoff
on 429/5xx. No repository-local cache is written: raw responses stay in memory
for the run. The emitted JSON is sorted by internal id and is byte-stable.

Usage::

    python scripts/build_staedel_index.py
"""

import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
ASSET = BASE / "app" / "src" / "main" / "assets" / "staedel_paintings.json"

API = "https://sammlung.staedelmuseum.de/api/search"
# object facet 48 = "painting (artwork)" (see /en/search?f=object:term(48))
PAINTING_FACET = "object:term(48)"

UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.35          # seconds between requests (single threaded)
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5

ID_RE = re.compile(r"[A-Za-z0-9_-]+")


def _request(url: str, *, method: str = "GET", headers: dict | None = None):
    hdrs = {"User-Agent": UA, "Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    return urllib.request.Request(url, headers=hdrs, method=method)


def fetch_json(url: str) -> dict:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            with urllib.request.urlopen(_request(url), timeout=30) as resp:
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


def _probe_image(url: str) -> tuple[bool, str]:
    """HEAD first, Range-0 GET as fallback. Return (ok, content-type)."""
    try:
        with urllib.request.urlopen(_request(url, method="HEAD"), timeout=12) as resp:
            ct = resp.headers.get("Content-Type", "")
            if resp.status == 200 and ct.startswith("image/"):
                return True, ct
    except urllib.error.HTTPError as exc:
        if exc.code not in (429, 500, 502, 503, 504):
            return False, ""
        raise
    except Exception:  # noqa: BLE001 - HEAD may be disallowed; try GET below
        pass
    try:
        req = _request(url, headers={"Range": "bytes=0-0"})
        with urllib.request.urlopen(req, timeout=12) as resp:
            ct = resp.headers.get("Content-Type", "")
            if resp.status in (200, 206) and ct.startswith("image/"):
                return True, ct
    except urllib.error.HTTPError as exc:
        if exc.code not in (429, 500, 502, 503, 504):
            return False, ""
        raise
    except Exception:  # noqa: BLE001
        return False, ""
    return False, ""


def check_image(url: str) -> tuple[bool, str]:
    """Probe the image with 3 retries + exponential backoff on 429/5xx."""
    last = (False, "")
    for attempt in range(RETRY_LIMIT):
        try:
            return _probe_image(url)
        except urllib.error.HTTPError:
            last = (False, "")
            time.sleep(BACKOFF_BASE * (attempt + 1))
        except Exception:  # noqa: BLE001
            return False, ""
    return last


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


def fetch_bytes(url: str) -> bytes:
    with urllib.request.urlopen(_request(url), timeout=30) as resp:
        return resp.read()


def xl_from_srcset(srcset: str) -> str:
    parts = [p.split(" ")[0] for p in (srcset or "").split(",") if p.strip()]
    return parts[-1] if parts else ""


def clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    return " ".join(text.replace("\r", " ").replace("\n", " ").split())


def collect_paintings() -> list[dict]:
    """Page through the painting facet, deduplicating by internal id."""
    seen: dict[int, dict] = {}
    page = 1
    while True:
        url = f"{API}?f={PAINTING_FACET}&p={page}"
        batch = fetch_json(url)
        docs = batch.get("documents", [])
        if not docs:
            break
        new = 0
        for doc in docs:
            oid = doc.get("id")
            if oid not in seen:
                seen[oid] = doc
                new += 1
        print(f"page {page}: {len(docs)} docs, cumulative {len(seen)}", flush=True)
        if new == 0:
            break
        page += 1
        time.sleep(REQUEST_GAP)
    return list(seen.values())


def main() -> None:
    paintings = collect_paintings()
    print(f"painting records fetched: {len(paintings)}", flush=True)

    skip: dict[str, int] = {}
    def dropped(reason: str) -> None:
        skip[reason] = skip.get(reason, 0) + 1

    records: list[dict] = []
    seen_image: set[str] = set()
    checked = 0

    for doc in paintings:
        title = clean(doc.get("title"))
        if not title:
            dropped("no_title")
            continue

        copyright_state = clean(doc.get("copyright"))
        if copyright_state:  # non-empty -> "© ..." restricted
            dropped("copyrighted")
            continue

        image = doc.get("image") or {}
        image_url = xl_from_srcset(image.get("srcset", ""))
        if not image_url.startswith("https://"):
            dropped("no_image")
            continue
        if image_url in seen_image:
            dropped("duplicate_image")
            continue

        ok, _ct = check_image(image_url)
        checked += 1
        if checked % 50 == 0:
            print(f"image check: {checked} checked, {len(records)} kept", flush=True)
        if not ok:
            dropped("image_unreachable")
            continue
        time.sleep(REQUEST_GAP)

        width = image.get("width")
        height = image.get("height")
        if not width or not height:
            dims = decode_image_size(fetch_bytes(image_url))
            if not dims:
                dropped("bad_dimensions")
                continue
            width, height = dims
            time.sleep(REQUEST_GAP)

        oid = str(doc.get("id"))
        if not ID_RE.fullmatch(oid):
            dropped("bad_id")
            continue

        creator = clean(doc.get("creator")) or "Unknown"
        records.append({
            "id": oid,
            "title": title,
            "artist": creator,
            "year": clean(doc.get("production")),
            "medium": clean(doc.get("physical")),
            "size": clean(doc.get("dimensions")),
            "accession": clean(doc.get("number")),
            "imageUrl": image_url,
            "imageWidth": int(width),
            "imageHeight": int(height),
        })
        seen_image.add(image_url)

    records.sort(key=lambda r: int(r["id"]))

    # Final invariants: unique ids, unique image URLs, every image checked.
    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), "duplicate images"

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(
        json.dumps(records, ensure_ascii=False, indent=1) + "\n",
        encoding="utf-8",
    )

    print(f"\nwrote {ASSET}: {len(records)} paintings", flush=True)
    print("skip reasons:", json.dumps(skip, ensure_ascii=False, indent=1), flush=True)
    domains = sorted({re.sub(r"^https?://([^/]+)/.*", r"\1", r["imageUrl"])
                      for r in records})
    print("image domains:", domains, flush=True)
    if len(records) < 500:
        print(f"WARNING: only {len(records)} paintings (target >= 500)", flush=True)
        sys.exit(2)


if __name__ == "__main__":
    main()
