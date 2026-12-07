#!/usr/bin/env python3
"""Build ``app/src/main/assets/pushkin_paintings.json`` from the Pushkin State
Museum of Fine Arts online collection portal (Moscow, Russia).

Data source and endpoint probe (verified 2026-12-06)
-----------------------------------------------------
Main site:        https://pushkinmuseum.art
Collection portal (Angular SPA, JSON backend):
                  https://collection.pushkinmuseum.art

Anonymous, unauthenticated routes used here:

  * Detail object record (Russian metadata)::

      GET https://collection.pushkinmuseum.art/api/entity/OBJECT/<id>
      Header ``Accept-Language: ru``

  * Detail object record (English metadata)::

      GET https://collection.pushkinmuseum.art/api/entity/OBJECT/<id>
      Header ``Accept-Language: en``

    The English record carries the Latin-locale author name
    (``object_title_l`` shape, e.g. ``Monet Claude``) and an English title /
    medium; the Russian record carries the date, dimensions, inventory
    number, material and technique, which the English record omits.

  * Search endpoint used only to confirm the painting fund::

      POST https://collection.pushkinmuseum.art/api/search-entities/OBJECT
      body ``{"query": null, "start": 0, "count": 200,
              "filters": {"fund": ["13"]}, "sort": null,
              "rawDataFilters": {}}``
      ``fund == 13`` is ``Живопись`` (painting), 1729 records total.

  * Images are served same-origin from the portal::

      https://collection.pushkinmuseum.art/api/spf/<token>.jpg?w=&h=

    ``?w=800&h=800`` fits the rendition inside an 800 px box (the museum's
    non-commercial reuse cap, see rights below). Every URL is fetched and
    checked: HTTP 200, ``Content-Type: image/*``, dimensions decoded from the
    JPEG/PNG bytes.

Selection
---------
Curated, museum-held Western European paintings biased to Impressionism,
Post-Impressionism and early Modernism (Monet, Renoir, Degas, Cézanne,
Van Gogh, Gauguin, Matisse, Picasso and peers). Every selected ``OBJECT`` id
is a real record verified against the live portal; no work from another
museum is substituted. The curated id list below is ordered by artist group;
the emitted JSON keeps that order and is byte-stable across reruns.

Author-name handling
--------------------
The portal returns the author surname-first in Latin (``Monet Claude``) or,
for a few records, an empty English field with a Russian-only author. A
curated alias table maps those strings to the conventional English common
name (``Claude Monet``); the original author string is kept in the optional
``artistNative`` field, which the app ignores.

Rights (see NOTICE.md / README.md wording to be added by the host app)
----------------------------------------------------------------------
The museum is the exclusive owner of the rights to the displayed images.
Non-commercial reuse: images no larger than 800 px on the longer side, with
a clear attribution to the official museum resource and a live hyperlink to
the source object page. No open license / CC waiver is granted; this index
must not be labelled CC0.

  Terms of use: https://pushkinmuseum.art/usage_policy/index.php?lang=en
  Object page:  https://collection.pushkinmuseum.art/entity/OBJECT/<id>

Reproducibility
---------------
Single-threaded, >=400 ms between requests, 3 retries with exponential
backoff on 429/5xx. No repository-local raw cache is written; raw responses
stay in memory for the run.

Usage::

    python scripts/build_pushkin_index.py
"""

import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
ASSET = BASE / "app" / "src" / "main" / "assets" / "pushkin_paintings.json"

API = "https://collection.pushkinmuseum.art"
UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.4          # seconds between requests (single threaded)
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5
IMAGE_BOX = "?w=800&h=800"  # longer side <= 800 px (museum non-commercial cap)

ID_RE = re.compile(r"[A-Za-z0-9_-]+")

# Curated, verified OBJECT ids, grouped by artist. Each is a painting held by
# the Pushkin State Museum of Fine Arts and reachable on the live portal.
SELECTION = [
    # Impressionists and contemporaries
    "78221", "78222", "78223", "78225", "78227", "78229",  # Monet
    "78251", "78252", "78254",                              # Renoir
    "78121", "78122", "78123",                              # Degas
    "78239", "78240",                                       # Pissarro
    "78283", "78284",                                       # Sisley
    "78190", "78191",                                       # Manet
    "77997", "77998",                                       # Courbet
    "77982",                                                # Corot
    "78011",                                                # Millet
    # Post-Impressionists
    "78267", "78268", "78270", "78272", "78273",            # Cézanne
    "78769", "78770", "78771", "78772", "78773",            # Van Gogh
    "78105", "78109", "78112", "78115",                     # Gauguin
    "78282",                                                # Signac
    "78249",                                                # Redon
    "78290",                                                # Toulouse-Lautrec
    # Modern / Fauvism / Cubism / Nabis
    "78208", "78209", "78212", "78213", "78215",            # Matisse
    "77609", "77612", "77613", "77614", "77607",            # Picasso
    "78076",                                                # Braque
    "78127",                                                # Derain
    "78089",                                                # Vlaminck
    "78070",                                                # Bonnard
    "78167",                                                # Léger
    "78263",                                                # Rousseau (le Douanier)
]

# Museum Latin author string (lowercased substring) -> conventional English
# common name. Surname-first in the portal; table fixes the order and spelling.
AUTHOR_MAP = {
    "monet": "Claude Monet",
    "renior": "Pierre-Auguste Renoir",   # portal misspells "Renoir" as "Renior"
    "renoir": "Pierre-Auguste Renoir",
    "degas": "Edgar Degas",
    "pissarro": "Camille Pissarro",
    "sisley": "Alfred Sisley",
    "manet": "Édouard Manet",
    "courbet": "Gustave Courbet",
    "corot": "Jean-Baptiste-Camille Corot",
    "millet": "Jean-François Millet",
    "cezanne": "Paul Cézanne",
    "gogh": "Vincent van Gogh",
    "gauguin": "Paul Gauguin",
    "signac": "Paul Signac",
    "redon": "Odilon Redon",
    "toulouse-lautrec": "Henri de Toulouse-Lautrec",
    "matisse": "Henri Matisse",
    "picasso": "Pablo Picasso",
    "braque": "Georges Braque",
    "derain": "André Derain",
    "vlaminck": "Maurice de Vlaminck",
    "bonnard": "Pierre Bonnard",
    "léger": "Fernand Léger",
    "leger": "Fernand Léger",
    "rousseau": "Henri Rousseau",
}

# Russian-only author fallback (English author field empty on the portal).
RU_AUTHOR_MAP = {
    "кандинск": "Wassily Kandinsky",
}

# Faithful localization of the small date vocabulary used in painting records.
YEAR_RU = [
    ("Начало 1850-х", "Early 1850s"),
    ("Около", "c."),
    ("Июнь", "June"),
    ("Июль", "July"),
    ("Август", "August"),
    ("Сентябрь", "September"),
    ("Октябрь", "October"),
    ("Ноябрь", "November"),
    ("Декабрь", "December"),
    ("Январь", "January"),
    ("Февраль", "February"),
    ("Март", "March"),
    ("Апрель", "April"),
    ("Май", "May"),
]

# Obvious portal transliteration / homoglyph slips, corrected without
# changing the underlying work.
TITLE_FIX = {
    "Вlue Dancers": "Blue Dancers",
    "Сomposition": "Composition",
    "Portrain of Ambroise Vollard": "Portrait of Ambroise Vollard",
}

SHAPE_RU = {
    "прямоугольник": "rectangle",
    "овал": "oval",
}


def _request(url: str, *, method: str = "GET", headers: dict | None = None):
    hdrs = {"User-Agent": UA, "Accept": "application/json, text/plain, */*"}
    if headers:
        hdrs.update(headers)
    return urllib.request.Request(url, headers=hdrs, method=method)


def fetch_json(url: str, *, lang: str | None = None) -> dict:
    last: Exception | None = None
    headers = {"Accept-Language": lang} if lang else None
    for attempt in range(RETRY_LIMIT):
        try:
            with urllib.request.urlopen(_request(url, headers=headers), timeout=30) as resp:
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


def fetch_bytes(url: str) -> tuple[int, str, bytes]:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        try:
            with urllib.request.urlopen(_request(url), timeout=30) as resp:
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


def attrs(detail: dict) -> dict:
    out: dict[str, object] = {}
    for entry in detail.get("data", []):
        if "value" in entry:
            out[entry["attribute"]] = entry["value"]
        elif "data" in entry:
            out[entry["attribute"]] = [x.get("title", "") for x in entry["data"]]
    return out


def first(attr: dict, key: str) -> str:
    v = attr.get(key)
    if isinstance(v, list) and v:
        return clean(v[0])
    return clean(v)


def resolve_author(ru_attr: dict, en_attr: dict) -> tuple[str, str]:
    """Return (English common name, original author string)."""
    en_raw = first(en_attr, "author")
    if en_raw:
        low = en_raw.lower()
        for key, name in AUTHOR_MAP.items():
            if key in low:
                return name, en_raw
        parts = en_raw.split()
        if len(parts) >= 2:  # surname-first -> given-first fallback
            return " ".join(parts[1:] + [parts[0]]), en_raw
        return en_raw, en_raw
    ru_raw = first(ru_attr, "author")
    low = ru_raw.lower()
    for key, name in RU_AUTHOR_MAP.items():
        if key in low:
            return name, ru_raw
    return "", ru_raw


def normalize_year(value: str) -> str:
    out = value
    for ru, en in YEAR_RU:
        out = out.replace(ru, en)
    return " ".join(out.split())


def normalize_size(value: str) -> str:
    out = value.replace("х", "×").replace("см", "cm")
    out = out.replace(",", ".")
    for ru, en in SHAPE_RU.items():
        out = out.replace(ru, en)
    return " ".join(out.split())


def normalize_title(en_title: str, ru_title: str) -> str:
    title = en_title
    if not title:
        title = re.sub(r"^Картина\.\s*", "", ru_title)
    title = TITLE_FIX.get(title, title)
    return title.strip(" “”\"'")


def main() -> None:
    skip: dict[str, int] = {}

    def dropped(reason: str) -> None:
        skip[reason] = skip.get(reason, 0) + 1

    records: list[dict] = []
    seen_ids: set[str] = set()
    seen_images: set[str] = set()

    for oid in SELECTION:
        if not ID_RE.fullmatch(oid):
            dropped("bad_id")
            continue
        if oid in seen_ids:
            dropped("duplicate_id")
            continue

        try:
            ru = fetch_json(f"{API}/api/entity/OBJECT/{oid}", lang="ru")
            time.sleep(REQUEST_GAP)
            en = fetch_json(f"{API}/api/entity/OBJECT/{oid}", lang="en")
            time.sleep(REQUEST_GAP)
        except Exception as exc:  # noqa: BLE001
            print(f"detail fetch failed {oid}: {exc}", flush=True)
            dropped("detail_unreachable")
            continue

        ru_attr, en_attr = attrs(ru), attrs(en)
        fund = first(ru_attr, "fund")
        if fund and fund != "Живопись":
            dropped("not_painting")
            continue

        title = normalize_title(first(en_attr, "object_title"),
                                first(ru_attr, "object_title"))
        if not title:
            dropped("no_title")
            continue

        artist, artist_native = resolve_author(ru_attr, en_attr)
        if not artist:
            dropped("no_author")
            continue

        medium = first(en_attr, "material_techniq")
        if not medium:
            medium = clean(f"{first(ru_attr, 'material')}; "
                           f"{first(ru_attr, 'techniq')}").strip("; ")

        image_path = ru.get("image") or ""
        if not image_path:
            dropped("no_image")
            continue
        image_url = f"{API}{image_path}{IMAGE_BOX}"
        if image_url in seen_images:
            dropped("duplicate_image")
            continue

        status, ctype, blob = fetch_bytes(image_url)
        time.sleep(REQUEST_GAP)
        if status != 200 or not ctype.startswith("image/") or len(blob) <= 1000:
            dropped("image_unreachable")
            continue
        dims = decode_image_size(blob)
        if not dims:
            dropped("bad_dimensions")
            continue

        records.append({
            "id": oid,
            "title": title,
            "artist": artist,
            "year": normalize_year(first(ru_attr, "create_date4")),
            "medium": medium,
            "size": normalize_size(first(ru_attr, "dimensions")),
            "accession": first(ru_attr, "record_id"),
            "imageUrl": image_url,
            "imageWidth": dims[0],
            "imageHeight": dims[1],
            "artistNative": artist_native,
        })
        seen_ids.add(oid)
        seen_images.add(image_url)
        print(f"kept {oid}: {artist} — {title}", flush=True)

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
    if len(records) < 55:
        print(f"NOTE: {len(records)} verified paintings (target 55); "
              f"museum-held works below target are reported honestly.", flush=True)


if __name__ == "__main__":
    main()
