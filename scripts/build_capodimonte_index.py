#!/usr/bin/env python3
"""Build ``app/src/main/assets/capodimonte_paintings.json`` from the Web
Gallery of Art (WGA) catalogue entries held at the Museo Nazionale di
Capodimonte, Naples (today ``Museo e Real Bosco di Capodimonte``).

Why the Web Gallery of Art
--------------------------
The museum's own site (``capodimonte.cultura.gov.it``), the ministry portals
(``museiitaliani.it``, ``catalogo.beniculturali.it``) and Wikimedia Commons
(INV-020) all failed to answer from the build network on 2027-01-02: the
first three timed out, Commons is blocked. ``www.wga.hu`` answers 200 from
the same network, serves its reproductions over plain HTTPS with Range
support, and publishes the full catalogue as a free text export:

    GET https://www.wga.hu/database/download/data_txt.zip  ->  catalog.txt

``catalog.txt`` is a tab-separated table with AUTHOR, TITLE, DATE, TECHNIQUE,
LOCATION, URL, FORM and TYPE. Filtering ``LOCATION`` for ``Capodimonte`` and
``FORM == "painting"`` returns 88 rows: 81 paintings (7 are ``(detail)``
crops) plus 5 sculptures, 1 drawing and 1 tapestry. Dropping the detail crops
and de-duplicating identical author+title pairs (the two uploads of Artemisia
Gentileschi's Judith) leaves 66 unique paintings.

Each artwork page embeds its JPEG path and pixel size directly in the viewer
call, ``launchViewer('/art/...jpg', w, h)``; the script reads that path,
requests only the first 64 KB of the image to decode its real JPEG/PNG size
(falling back to the full file when a 64 KB EXIF block hides the SOF marker),
and keeps the record only when the image answers 200/206 with an image
content type. The recorded id is the artwork page path joined with full
stops (``t.tiziano.10.3.4paul3``; the Bellini path keeps its hyphenated
``1480-89`` segment, so hyphens cannot be the separator), and
``Museums.sourceUrlFor`` rebuilds the WGA page URL from it.

Rights (https://www.wga.hu/legal.html, checked 2027-01-02)
----------------------------------------------------------
"The Web Gallery of Art is copyrighted as a database. Images and documents
downloaded from this database can only be used for educational and personal
purposes. Distribution of the images in any form is prohibited without the
authorization of their legal owner." The index therefore only stores
metadata plus hot-linked WGA URLs (no image is bundled except the 360 px
museum door), the app labels every Capodimonte work as personal study only
(not open access) and links each detail page back to its WGA artwork page.

Usage::

    python scripts/build_capodimonte_index.py
"""

from __future__ import annotations

import csv
import io
import json
import re
import shutil
import subprocess
import tempfile
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSET = ROOT / "app" / "src" / "main" / "assets" / "capodimonte_paintings.json"

SITE = "https://www.wga.hu"
CATALOG = "https://www.wga.hu/database/download/data_txt.zip"
LEGAL = "https://www.wga.hu/legal.html"
UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
REQUEST_GAP = 0.3
RETRY_LIMIT = 3
BACKOFF_BASE = 1.5
MIN_IMAGE_BYTES = 5_000
MIN_WORKS = 50

# The viewer call sits in the main image anchor of every artwork page:
#   <a href="/art/t/tiziano/10/3/4paul3.jpg"
#      onClick="return launchViewer('/art/t/tiziano/10/3/4paul3.jpg',1138,1300)">
VIEWER_RE = re.compile(
    r"launchViewer\(\s*['\"](/art/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png))['\"]\s*,\s*(\d+)\s*,\s*(\d+)\s*\)"
)
FALLBACK_RE = re.compile(r'href="(/art/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png))"')

# WGA's catalogue prints names reversed and in capitals ("TIZIANO Vecellio",
# "BRUEGEL, Pieter the Elder"). The app searches the artist field as plain
# text, and ArtistAliases maps Chinese names to canonical English ones
# (提香 -> Titian, 勃鲁盖尔 -> Pieter Bruegel the Elder, 拉斐尔 -> Raphael,
# 波提切利 -> Sandro Botticelli...), so normalise to the same canonical form.
ARTIST_NAMES = {
    "ALBOTTO, Francesco": "Francesco Albotto",
    "ANDREA di Vanni d'Andrea": "Andrea di Vanni d'Andrea",
    "ANGUISSOLA, Sofonisba": "Sofonisba Anguissola",
    "BARBARI, Jacopo de'": "Jacopo de' Barbari",
    "BELLINI, Giovanni": "Giovanni Bellini",
    "BELVEDERE, Andrea": "Andrea Belvedere",
    "BERENTZ, Christian": "Christian Berentz",
    "BERNARDINO DEL SIGNORACCIO": "Bernardino del Signoraccio",
    "BOTTICELLI, Sandro": "Sandro Botticelli",
    "BRUEGEL, Pieter the Elder": "Pieter Bruegel the Elder",
    "CAMMARANO, Michele": "Michele Cammarano",
    "CAMUCCINI, Vincenzo": "Vincenzo Camuccini",
    "CARAVAGGIO": "Caravaggio",
    "CARRACCI, Agostino": "Agostino Carracci",
    "CARRACCI, Annibale": "Annibale Carracci",
    "CAVALLINO, Bernardo": "Bernardo Cavallino",
    "DUBOIS-DRAHONET, Alexandre-Jean": "Alexandre-Jean Dubois-Drahonet",
    "GENTILESCHI, Artemisia": "Artemisia Gentileschi",
    "GIGANTE, Giacinto": "Giacinto Gigante",
    "GRECO, El": "El Greco",
    "JOLI, Antonio": "Antonio Joli",
    "LANFRANCO, Giovanni": "Giovanni Lanfranco",
    "LOTTO, Lorenzo": "Lorenzo Lotto",
    "MANTEGNA, Andrea": "Andrea Mantegna",
    "MASACCIO": "Masaccio",
    "MASOLINO da Panicale": "Masolino da Panicale",
    "MASTER of the Annunciation to the Shepherds": "Master of the Annunciation to the Shepherds",
    "MORELLI, Domenico": "Domenico Morelli",
    "ODERISI, Roberto d'": "Roberto d'Oderisi",
    "PANNINI, Giovanni Paolo": "Giovanni Paolo Pannini",
    "PARMIGIANINO": "Parmigianino",
    "PENNI, Giovan Francesco": "Giovan Francesco Penni",
    "PERUGINO, Pietro": "Pietro Perugino",
    "PRETI, Mattia": "Mattia Preti",
    "RAFFAELLO Sanzio": "Raphael",
    "RECCO, Giovan Battista": "Giovanni Battista Recco",
    "RECCO, Giuseppe": "Giuseppe Recco",
    "RENI, Guido": "Guido Reni",
    "RIBERA, Jusepe de": "Jusepe de Ribera",
    "SCHEDONI, Bartolomeo": "Bartolomeo Schedoni",
    "SEBASTIANO DEL PIOMBO": "Sebastiano del Piombo",
    "SIMONE MARTINI": "Simone Martini",
    "SOLIMENA, Francesco": "Francesco Solimena",
    "STANZIONE, Massimo": "Massimo Stanzione",
    "TIZIANO Vecellio": "Titian",
    "ZUCCHI, Francesco": "Francesco Zucchi",
}


def fetch(url: str, *, max_time: int = 40, range_bytes: int | None = None) -> tuple[int, str, bytes]:
    """Fetch through the system curl (Python's bundled OpenSSL fails on some
    museum hosts on the Windows build machine; see build_museum_doors.py)."""
    curl = shutil.which("curl")
    if curl is None:
        raise RuntimeError("curl is required to build the Capodimonte index")
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        with tempfile.NamedTemporaryFile(suffix=".part", delete=False) as tmp:
            target = Path(tmp.name)
        cmd = [
            curl, "-sS", "-L", "--max-time", str(max_time),
            "-A", UA, "-o", str(target),
            "-w", "%{http_code}\t%{content_type}",
        ]
        if range_bytes is not None:
            cmd += ["-H", f"Range: bytes=0-{range_bytes - 1}"]
        cmd.append(url)
        try:
            result = subprocess.run(cmd, capture_output=True, text=True)
            meta = (result.stdout or "").strip().split("\t")
            status = int(meta[0]) if meta and meta[0].isdigit() else 0
            ctype = meta[1] if len(meta) > 1 else ""
            blob = target.read_bytes() if target.exists() else b""
            if status in (200, 206):
                return status, ctype, blob
            if status in (429, 500, 502, 503, 504) or status == 0:
                last = RuntimeError(f"HTTP {status} for {url}")
                time.sleep(BACKOFF_BASE * (attempt + 1))
                continue
            return status, ctype, blob
        finally:
            target.unlink(missing_ok=True)
    raise last if last else RuntimeError(f"fetch failed for {url}")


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


def normalize_title(title: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", title.lower()).strip()


def main() -> None:
    status, _, blob = fetch(CATALOG, max_time=90)
    if status != 200 or not blob:
        raise SystemExit(f"catalogue download failed: HTTP {status}")
    with zipfile.ZipFile(io.BytesIO(blob)) as archive:
        name = next((n for n in archive.namelist() if n.lower().endswith(".txt")), None)
        if name is None:
            raise SystemExit("catalogue zip has no .txt file")
        text = archive.read(name).decode("cp1252", "replace")
    rows = list(csv.DictReader(io.StringIO(text), delimiter="\t"))
    print(f"catalogue rows: {len(rows)}")

    dropped: dict[str, int] = {}

    def drop(reason: str) -> None:
        dropped[reason] = dropped.get(reason, 0) + 1

    candidates: list[dict] = []
    seen: set[tuple[str, str]] = set()
    for row in rows:
        if "capodimonte" not in clean(row.get("LOCATION")).lower():
            continue
        if clean(row.get("FORM")).lower() != "painting":
            drop("not_painting")
            continue
        title = clean(row.get("TITLE"))
        if not title or re.search(r"\(detail", title, re.I):
            drop("detail_crop")
            continue
        wga_author = clean(row.get("AUTHOR"))
        key = (wga_author, normalize_title(title))
        if key in seen:
            drop("duplicate_title")
            continue
        seen.add(key)
        page_url = clean(row.get("URL"))
        if not page_url.startswith(SITE + "/html/") or not page_url.endswith(".html"):
            drop("bad_page_url")
            continue
        rel = page_url[len(SITE + "/html/"):-len(".html")]
        if not re.fullmatch(r"[A-Za-z0-9_/-]+", rel) or "." in rel or "/" not in rel:
            drop("bad_id_path")
            continue
        artist = ARTIST_NAMES.get(wga_author)
        if not artist:
            drop("unknown_artist")
            print(f"  unmapped artist: {wga_author!r} ({title})")
            continue
        date = clean(row.get("DATE"))
        candidates.append({
            "id": rel.replace("/", "."),
            "rel": rel,
            "title": title,
            "artist": artist,
            "year": "" if date == "-" else date,
            "medium": clean(row.get("TECHNIQUE")),
            "pageUrl": page_url,
            "location": clean(row.get("LOCATION")),
        })
    print(f"candidates: {len(candidates)}")

    records: list[dict] = []
    for cand in candidates:
        try:
            status, _, html_raw = fetch(cand["pageUrl"], max_time=30)
        except Exception as exc:  # noqa: BLE001
            drop("page_unreachable")
            print(f"  page failed: {cand['pageUrl']} ({exc})")
            continue
        time.sleep(REQUEST_GAP)
        html = html_raw.decode("latin-1", "replace")
        match = VIEWER_RE.search(html) or FALLBACK_RE.search(html)
        if not match:
            drop("no_image_path")
            print(f"  no image path: {cand['pageUrl']}")
            continue
        image_url = SITE + match.group(1)
        declared = (int(match.group(2)), int(match.group(3))) if match.re is VIEWER_RE else None
        try:
            status, ctype, head = fetch(image_url, max_time=40, range_bytes=65536)
        except Exception as exc:  # noqa: BLE001
            drop("image_unreachable")
            print(f"  image failed: {image_url} ({exc})")
            continue
        time.sleep(REQUEST_GAP)
        if status not in (200, 206) or not ctype.startswith("image/") or len(head) < MIN_IMAGE_BYTES:
            drop("image_unreachable")
            print(f"  image rejected: {image_url} HTTP {status} {ctype} ({len(head)} B)")
            continue
        dims = decode_image_size(head)
        if not dims:
            # Some WGA JPEGs open with a full 65,535-byte EXIF block, so the
            # SOF marker sits past the first 64 KB: fetch the whole file.
            try:
                full_status, _, full_blob = fetch(image_url, max_time=60)
            except Exception as exc:  # noqa: BLE001
                drop("bad_dimensions")
                print(f"  full image failed: {image_url} ({exc})")
                continue
            time.sleep(REQUEST_GAP)
            dims = decode_image_size(full_blob) if full_status == 200 else None
        if not dims:
            drop("bad_dimensions")
            print(f"  no dimensions: {image_url}")
            continue
        if dims != declared or dims[0] < 200 or dims[1] < 200:
            drop("bad_dimensions")
            print(f"  unexpected size: {image_url} {dims} vs declared {declared}")
            continue
        record = {
            "id": cand["id"],
            "title": cand["title"],
            "artist": cand["artist"],
            "year": cand["year"],
            "medium": cand["medium"],
            "location": cand["location"],
            "pageUrl": cand["pageUrl"],
            "imageUrl": image_url,
            "imageWidth": dims[0],
            "imageHeight": dims[1],
        }
        records.append(record)

    records.sort(key=lambda r: (r["artist"].lower(), r["title"].lower(), r["id"]))
    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), "duplicate images"
    assert len({r["pageUrl"] for r in records}) == len(records), "duplicate pages"
    if len(records) < MIN_WORKS:
        raise SystemExit(f"only {len(records)} works survived; need at least {MIN_WORKS}")

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(records, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"\nwrote {ASSET}: {len(records)} paintings")
    if dropped:
        print("dropped:", ", ".join(f"{k}={v}" for k, v in sorted(dropped.items())))


if __name__ == "__main__":
    main()
