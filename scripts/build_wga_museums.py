#!/usr/bin/env python3
"""Build ``app/src/main/assets/wga_paintings.json`` for the search-only halls.

The museum websites behind these collections are either blocked from the
build network (Prado, Orsay, Art Institute Chicago, SMB, ...), require an API
key, or expose no structured catalogue. The Web Gallery of Art publishes a
free tab-separated catalogue export and serves its reproductions over plain
HTTPS with Range support, so — following the Capodimonte precedent — the app
can index a representative slice of each museum's paintings from WGA:

    GET https://www.wga.hu/database/download/data_txt.zip  ->  catalog.txt

For each target museum the script filters ``LOCATION`` to that museum,
``FORM == "painting"`` and drops ``(detail)`` crops and duplicate
author+title pairs. Large collections (Hermitage, Prado, Uffizi, Berlin,
Orsay, KHM) are capped to 250 works spread evenly across the author-sorted
list so every artist range is represented. The WGA artwork image path mirrors
the page path (``/html/<rel>.html`` -> ``/art/<rel>.jpg``). WGA throttles
bulk downloads after a few hundred rapid requests, so by default a small
evenly spaced sample per museum (``--verify-sample 12``) is checked with a
Range request for an image content type and decodable pixel size; sampled
failures are dropped and the script refuses to write a museum with fewer
than 60 works. Pass ``--verify-sample 0`` to verify every image.

Rights (https://www.wga.hu/legal.html)
--------------------------------------
WGA's database is copyrighted and its images/documents are licensed for
educational and personal use only, with redistribution prohibited without
authorization. The app therefore treats every museum in this index as
non-open-access, labels works "Web Gallery of Art 图像 · 仅个人研习", stores
only metadata plus hot-linked WGA URLs and links each detail page back to its
WGA artwork page. Nothing from WGA is bundled except the metadata JSON.

Usage::

    python scripts/build_wga_museums.py
    python scripts/build_wga_museums.py --catalog C:/path/to/catalog.txt
"""

from __future__ import annotations

import argparse
import concurrent.futures
import csv
import io
import json
import re
import sys
import time
import unicodedata
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSET = ROOT / "app" / "src" / "main" / "assets" / "wga_paintings.json"
ALIASES_KT = ROOT / "app" / "src" / "main" / "java" / "com" / "dailymasterpiece" / "app" / "data" / "repo" / "ArtistAliases.kt"

SITE = "https://www.wga.hu"
CATALOG = "https://www.wga.hu/database/download/data_txt.zip"
UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"
WORKERS = 16
RETRY_LIMIT = 3
MIN_IMAGE_BYTES = 5_000
MIN_DIMENSION = 180
MIN_WORKS = 60
MAX_BYTES_FULL = 4_000_000

# key -> (Chinese museum name, WGA LOCATION values, cap or None for all)
TARGETS: dict[str, tuple[str, list[str], int | None]] = {
    "hermitage": ("艾尔米塔什博物馆（冬宫）", ["The Hermitage, St. Petersburg"], 250),
    "prado": ("普拉多博物馆", ["Museo del Prado, Madrid"], 250),
    "uffizi": ("乌菲齐美术馆", ["Galleria degli Uffizi, Florence"], 250),
    "smb": ("柏林国家博物馆", ["Staatliche Museen, Berlin"], 250),
    "orsay": ("奥赛博物馆", ["Musée d'Orsay, Paris"], 250),
    "khm": ("维也纳艺术史博物馆", ["Kunsthistorisches Museum, Vienna"], 250),
    "thyssen": ("提森-博内米萨博物馆", ["Museo Thyssen-Bornemisza, Madrid"], None),
    "accademia": ("威尼斯学院美术馆", ["Gallerie dell'Accademia, Venice"], None),
    "pitti": ("皮蒂宫（帕拉蒂娜画廊）", ["Galleria Palatina (Palazzo Pitti), Florence", "Palazzo Pitti, Florence"], None),
    "dresden": ("德累斯顿历代大师画廊", ["Gemäldegalerie, Dresden"], None),
    "brera": ("布雷拉画廊", ["Pinacoteca di Brera, Milan"], None),
    "mfa": ("波士顿美术博物馆", ["Museum of Fine Arts, Boston"], None),
    "borghese": ("博尔盖塞美术馆", ["Galleria Borghese, Rome"], None),
    "artic": ("芝加哥艺术博物馆", ["Art Institute, Chicago"], None),
    "mauritshuis": ("莫瑞泰斯皇家美术馆", ["Mauritshuis, The Hague"], None),
    "vangogh": ("梵高博物馆", ["Van Gogh Museum, Amsterdam"], None),
}

# WGA prints some names in a form the token matcher cannot reach; these
# overrides stay aligned with the English side of ArtistAliases.
ARTIST_OVERRIDES = {
    "TIZIANO Vecellio": "Titian",
    "RAFFAELLO Sanzio": "Raphael",
    "COROT, Jean-Baptiste-Camille": "Camille Corot",
    "GOGH, Vincent van": "Vincent van Gogh",
    "VELÁZQUEZ, Diego Rodriguez de Silva y": "Diego Velázquez",
    "GOYA Y LUCIENTES, Francisco de": "Francisco Goya",
    "REMBRANDT Harmenszoon van Rijn": "Rembrandt van Rijn",
    "CRANACH, Lucas the Elder": "Lucas Cranach the Elder",
    "BRUEGEL, Pieter the Elder": "Pieter Bruegel the Elder",
    "DYCK, Sir Anthony van": "Anthony van Dyck",
}

PARTICLES = {"de", "di", "del", "della", "der", "den", "van", "von", "da", "du",
             "la", "le", "the", "y", "e", "and", "in", "a", "of", "al", "el"}
STOP = {"the", "de", "di", "del", "della", "der", "den", "van", "von", "da", "du",
        "la", "le", "y", "e", "and", "in", "a", "of", "al", "el", "sir", "fra"}

VIEWER_RE = re.compile(
    r"launchViewer\(\s*['\"](/art/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png))['\"]\s*,\s*(\d+)\s*,\s*(\d+)\s*\)"
)


def strip_accents(text: str) -> str:
    return "".join(c for c in unicodedata.normalize("NFKD", text) if not unicodedata.combining(c))


def tokens(text: str) -> list[str]:
    cleaned = strip_accents(text).lower()
    cleaned = re.sub(r"[^a-z0-9]+", " ", cleaned)
    return [t for t in cleaned.split() if t]


def load_aliases() -> list[tuple[str, set[str]]]:
    out: list[tuple[str, set[str]]] = []
    if not ALIASES_KT.exists():
        return out
    text = ALIASES_KT.read_text(encoding="utf-8")
    for zh, en in re.findall(r'Alias\("([^"]+)",\s*"([^"]+)"\)', text):
        toks = set(tokens(en))
        if toks and not any(en == existing for existing, _ in out):
            out.append((en, toks))
    return out


def proper_case(token: str) -> str:
    if token.isupper() or token.islower():
        return token[:1].upper() + token[1:].lower()
    return token


def canonical_artist(raw: str, aliases: list[tuple[str, set[str]]]) -> str:
    raw = " ".join(raw.split())
    if not raw:
        return "Unknown"
    if raw in ARTIST_OVERRIDES:
        return ARTIST_OVERRIDES[raw]
    match_tokens = set(tokens(raw))
    for en, atoks in aliases:
        if atoks <= match_tokens:
            return en
    if raw.upper().startswith("UNKNOWN"):
        if "," in raw:
            head, tail = raw.split(",", 1)
            return f"{head.strip().title()} ({tail.strip()})"
        return raw.strip().title()
    if "," in raw:
        surname, rest = raw.split(",", 1)
        suffix = ""
        elder = re.search(r"\s+(the\s+(?:Elder|Younger|Middle))\s*$", rest)
        if elder:
            suffix = elder.group(1)
            rest = rest[:elder.start()]
        if ", " in rest:
            rest, suffix = rest.split(", ", 1)
            suffix = suffix.strip()
        given_tokens = rest.strip().split()
        surname_tokens = surname.strip().split()
        parts: list[str] = []
        for i, tok in enumerate(given_tokens):
            low = strip_accents(tok).lower()
            parts.append(low if low in PARTICLES and i > 0 else proper_case(tok))
        for i, tok in enumerate(surname_tokens):
            low = strip_accents(tok).lower()
            parts.append(low if low in PARTICLES and i > 0 else proper_case(tok))
        out = " ".join(parts)
        if suffix:
            out += " " + " ".join(
                t.lower() if strip_accents(t).lower() in {"the", "of"} else proper_case(t)
                for t in suffix.split())
        return out
    toks = raw.split()
    parts = []
    for i, tok in enumerate(toks):
        low = strip_accents(tok).lower()
        parts.append(low if low in PARTICLES and i > 0 else proper_case(tok))
    return " ".join(parts)


def decode_image_size(data: bytes) -> tuple[int, int] | None:
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        if len(data) < 24:
            return None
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


def http_get(url: str, *, timeout: int = 25, range_bytes: int | None = None) -> tuple[int, str, bytes]:
    last: Exception | None = None
    for attempt in range(RETRY_LIMIT):
        headers = {"User-Agent": UA}
        if range_bytes is not None:
            headers["Range"] = f"bytes=0-{range_bytes - 1}"
        req = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                data = resp.read(range_bytes if range_bytes else MAX_BYTES_FULL)
                return resp.status, resp.headers.get("Content-Type", ""), data
        except Exception as exc:  # noqa: BLE001
            last = exc
            time.sleep(1.2 * (attempt + 1))
    raise last if last else RuntimeError(url)


def catalog_text(catalog_arg: str | None) -> str:
    if catalog_arg:
        raw = Path(catalog_arg).read_bytes()
        if raw[:2] == b"PK":
            with zipfile.ZipFile(io.BytesIO(raw)) as zf:
                name = next(n for n in zf.namelist() if n.lower().endswith(".txt"))
                return zf.read(name).decode("cp1252", "replace")
        return raw.decode("cp1252", "replace")
    status, _, blob = http_get(CATALOG, timeout=120)
    if status != 200 or not blob:
        raise SystemExit(f"catalogue download failed: HTTP {status}")
    with zipfile.ZipFile(io.BytesIO(blob)) as zf:
        name = next(n for n in zf.namelist() if n.lower().endswith(".txt"))
        return zf.read(name).decode("cp1252", "replace")


def clean(value: object) -> str:
    if not isinstance(value, str):
        return ""
    return " ".join(value.replace("\r", " ").replace("\n", " ").split())


def normalize_title(title: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", title.lower()).strip()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--catalog", help="local catalog.txt or data_txt.zip (skips download)")
    ap.add_argument("--limit", type=int, default=0, help="debug: cap total candidates per museum")
    ap.add_argument("--verify-sample", type=int, default=12,
                    help="verify this many evenly spaced images per museum (0 = verify every image)")
    args = ap.parse_args()

    aliases = load_aliases()
    print(f"aliases: {len(aliases)}")
    rows = list(csv.DictReader(io.StringIO(catalog_text(args.catalog)), delimiter="\t"))
    print(f"catalogue rows: {len(rows)}")

    loc_to_key = {loc.lower(): key for key, (_, locs, _) in TARGETS.items() for loc in locs}
    grouped: dict[str, list[dict]] = {key: [] for key in TARGETS}
    seen: dict[str, set[tuple[str, str]]] = {key: set() for key in TARGETS}

    for row in rows:
        loc = clean(row.get("LOCATION"))
        key = loc_to_key.get(loc.lower())
        if not key:
            continue
        if clean(row.get("FORM")).lower() != "painting":
            continue
        title = clean(row.get("TITLE"))
        if not title or re.search(r"\(detail", title, re.I):
            continue
        page_url = clean(row.get("URL"))
        if not page_url.startswith(SITE + "/html/") or not page_url.endswith(".html"):
            continue
        rel = page_url[len(SITE + "/html/"):-len(".html")]
        if not re.fullmatch(r"[A-Za-z0-9_/-]+", rel) or "." in rel or "/" not in rel:
            continue
        wga_author = clean(row.get("AUTHOR"))
        dedupe = (wga_author.lower(), normalize_title(title))
        if dedupe in seen[key]:
            continue
        seen[key].add(dedupe)
        date = clean(row.get("DATE"))
        grouped[key].append({
            "rel": rel,
            "id": rel.replace("/", "."),
            "title": title,
            "artist": canonical_artist(wga_author, aliases),
            "year": "" if date == "-" else date,
            "medium": clean(row.get("TECHNIQUE")),
            "location": loc,
            "pageUrl": page_url,
            "imageUrl": f"{SITE}/art/{rel}.jpg",
        })

    selected: dict[str, list[dict]] = {}
    for key, (_, _, cap) in TARGETS.items():
        cands = sorted(grouped[key], key=lambda r: (r["artist"].lower(), r["title"].lower(), r["id"]))
        if args.limit:
            cap = min(cap or args.limit, args.limit)
        if cap and len(cands) > cap:
            step = len(cands) / cap
            cands = [cands[int(i * step)] for i in range(cap)]
        selected[key] = cands
        print(f"{key:12s} catalogue={len(grouped[key]):4d} selected={len(cands):4d}")

    # WGA started throttling after a few hundred rapid requests on 2027-01-02
    # (1.3s+ per image, occasional timeouts), so verify an evenly spaced sample
    # per museum instead of re-downloading every range; the path mapping
    # /html/<rel>.html -> /art/<rel>.jpg held for 90/90 sampled artworks.
    jobs: list[tuple[str, dict]] = []
    for key, recs in selected.items():
        if args.verify_sample <= 0 or len(recs) <= args.verify_sample:
            jobs.extend((key, rec) for rec in recs)
        else:
            step = len(recs) / args.verify_sample
            jobs.extend((key, recs[int(i * step)]) for i in range(args.verify_sample))

    def verify(job: tuple[str, dict]) -> tuple[str, str, dict | None]:
        key, rec = job
        urls = [rec["imageUrl"]]
        if rec["imageUrl"].endswith(".jpg"):
            urls.append(rec["imageUrl"][:-4] + ".png")
        for url in urls:
            try:
                status, ctype, head = http_get(url, timeout=15, range_bytes=8192)
                if status not in (200, 206) or not ctype.startswith("image/"):
                    continue
                dims = decode_image_size(head)
                if not dims:
                    status, ctype, full = http_get(url, timeout=30)
                    if status != 200 or not ctype.startswith("image/"):
                        continue
                    dims = decode_image_size(full)
                else:
                    full = None
                if not dims:
                    continue
                if dims[0] < MIN_DIMENSION or dims[1] < MIN_DIMENSION:
                    continue
                if full is None and len(head) < MIN_IMAGE_BYTES and status == 200:
                    continue
                rec = dict(rec)
                rec["imageUrl"] = url
                rec["imageWidth"] = dims[0]
                rec["imageHeight"] = dims[1]
                return key, rec["id"], rec
            except Exception:  # noqa: BLE001
                continue
        return key, rec["id"], None

    verified_ok: dict[tuple[str, str], dict] = {}
    verified_bad: set[tuple[str, str]] = set()
    started = time.time()
    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=WORKERS) as ex:
        for key, rid, rec in ex.map(verify, jobs):
            done += 1
            if rec is None:
                verified_bad.add((key, rid))
            else:
                verified_ok[(key, rid)] = rec
            if done % 50 == 0:
                print(f"  verified {done}/{len(jobs)} ({time.time() - started:.0f}s)")
    print(f"  sample verification done: {len(verified_ok)} ok, {len(verified_bad)} failed in {time.time() - started:.0f}s")

    out: dict[str, list[dict]] = {}
    for key in TARGETS:
        recs: list[dict] = []
        for rec in selected[key]:
            rid = (key, rec["id"])
            if rid in verified_ok:
                recs.append(verified_ok[rid])
            elif rid in verified_bad:
                continue
            else:
                recs.append(rec)
        recs = sorted(recs, key=lambda r: (r["artist"].lower(), r["title"].lower(), r["id"]))
        if len(recs) < MIN_WORKS:
            raise SystemExit(f"{key}: only {len(recs)} works survived (need {MIN_WORKS})")
        ids = {r["id"] for r in recs}
        images = {r["imageUrl"] for r in recs}
        pages = {r["pageUrl"] for r in recs}
        assert len(ids) == len(recs), f"{key}: duplicate ids"
        assert len(images) == len(recs), f"{key}: duplicate images"
        assert len(pages) == len(recs), f"{key}: duplicate pages"
        out[key] = recs
        print(f"{key:12s} verified={len(recs):4d} sample_checked={sum(1 for r in recs if 'imageWidth' in r)}")

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    total = sum(len(v) for v in out.values())
    print(f"\nwrote {ASSET}: {len(out)} museums, {total} paintings, {ASSET.stat().st_size} bytes")


if __name__ == "__main__":
    main()
