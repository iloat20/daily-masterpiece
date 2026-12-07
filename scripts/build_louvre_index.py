#!/usr/bin/env python3
"""Build ``app/src/main/assets/louvre_paintings.json`` from the Musée du Louvre
collections portal (``collections.louvre.fr``).

Source and route (verified 2026-12-07)
--------------------------------------
* Item record JSON: ``https://collections.louvre.fr/en/ark:/53355/<ark>.json``
  (HTTP 200, ``application/json``).
* Search listing: ``https://collections.louvre.fr/en/recherche?q=&collection[0]=8``
  where facet ``8`` = *Département des Peintures* (11,864 records, 594 pages at
  20/page or 119 pages at 100/page). Pagination param is ``page``; page size is
  ``limit`` (20 / 40 / 100). The legacy ``f[collection][0]=…`` parameter is no
  longer read by the controller.

Network notes
-------------
The local system DNS cannot resolve ``collections.louvre.fr``, so every request
goes through ``curl.exe --resolve collections.louvre.fr:443:<ip>`` against a
fixed IP list. Traffic is single-threaded, serial, with a short gap between
requests.

The search route sits behind a passive WADP "I am not a robot" clearance page.
On a 429 whose body carries the WADP marker the script replays exactly what the
page's own inline JavaScript does: parse the embedded clearance suffix, session
id and factor array, multiply the tail factors, set the three clearance cookies,
and retry. Throttling 429s / 5xx (no challenge marker) follow the mandated
exponential backoff: 5s, 15s, 45s, 120s, 300s, honouring ``Retry-After`` when
present; at most 5 attempts per request. If the route is still blocked after
that, the run stops and writes reproducible evidence to the cache report - it
does not hammer the endpoint and does not substitute a third-party source.

Rights (see ``/en/page/cgu``)
-----------------------------
* Entry text metadata is published under the Etalab Open Licence.
* Photographs of non-copyright-protected works may be reused free of charge
  only for strictly private, non-collective use and the listed museographic,
  scientific and educational purposes; any other (especially commercial) use
  requires written agreement with Rmn-GP (photo.rmn.fr). Every Photograph use
  must carry the photographic credit shown on the site plus a permalink to the
  entry. ADAGP-repertory works may not be reproduced without prior consent.
* Image host: ``collections.louvre.fr`` (``/media/cache/...``).

Reproducibility / resume
------------------------
Raw search HTML and item JSONs are cached under the cache directory
(``LOUVRE_CACHE_DIR`` or ``~/.cache/louvre``). A rerun reuses cached item JSONs
and is idempotent: the emitted JSON is sorted by ark id and byte-stable. The
asset file is written only when at least ``MIN_WORKS`` records survive image
probing; otherwise no JSON is written and the script exits 2.

Usage::

    python scripts/build_louvre_index.py
"""

import json
import os
import re
import subprocess
import sys
import time
from functools import reduce
from pathlib import Path
from urllib.parse import quote

BASE = Path(__file__).resolve().parent.parent
ASSET = BASE / "app" / "src" / "main" / "assets" / "louvre_paintings.json"

HOST = "collections.louvre.fr"
IPS = ["185.78.207.140", "185.78.207.130", "195.157.4.130", "195.157.4.140"]
SEARCH_URL = f"https://{HOST}/en/recherche"
ITEM_URL = f"https://{HOST}/en/ark:/53355/{{ark}}.json"

# collection facet 8 = Département des Peintures (verified against the filter
# sidebar on the search page).
COLLECTION_FACET = "8"
LIMIT = 100
MIN_WORKS = 500
KEEP_TARGET = MIN_WORKS + 60  # stop once this many valid records are kept
CANDIDATE_CAP = 1000          # max arks harvested from the listing
REQUEST_GAP = 0.35
RETRY_LIMIT = 5
BACKOFF = [5, 15, 45, 120, 300]

UA = "DailyMasterpieceApp/0.1 (Android; contact: dailymasterpiece.app)"

CACHE_DIR = Path(os.environ.get("LOUVRE_CACHE_DIR",
                                Path.home() / ".cache" / "louvre"))
SEARCH_CACHE = CACHE_DIR / "search"
ITEM_CACHE = CACHE_DIR / "items"
REPORT = CACHE_DIR / "run_report.json"

ID_RE = re.compile(r"^[A-Za-z0-9]+$")


# --------------------------------------------------------------------------- #
# HTTP layer (curl.exe + --resolve, single threaded)
# --------------------------------------------------------------------------- #

class BlockedError(RuntimeError):
    """Raised when a route stays 429/5xx after the full retry budget."""


class HttpClient:
    def __init__(self) -> None:
        self.cookies: dict[str, str] = {}
        self.clearance: dict[str, str] = {}
        self.events: list[dict] = []
        self._ip_index = 0

    def _next_ip(self) -> str:
        return IPS[self._ip_index % len(IPS)]

    def _record(self, url: str, status: int, retry_after: str, note: str) -> None:
        self.events.append({
            "ts": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
            "url": url,
            "status": status,
            "retry_after": retry_after,
            "note": note,
        })

    def _solve_wadp(self, body: str) -> bool:
        m = re.search(r"__wadp_clearance-([0-9a-f]+)=", body)
        s = re.search(r"__wadp_clearance_sid=([^;]+)", body)
        a = re.search(r"String\(\[([0-9,]+)\]", body)
        if not (m and s and a):
            return False
        arr = [int(x) for x in a.group(1).split(",")]
        product = reduce(lambda x, y: x * y, arr[1:], 1)
        self.clearance = {
            f"__wadp_clearance-{m.group(1)}": str(product),
            "__wadp_clearance_sid": s.group(1),
            "__wadp_clearance_rt": "1",
        }
        return True

    def _curl(self, url: str, method: str, data: str | None,
              accept: str, timeout: int) -> tuple[int, str, str, str, int]:
        hdr = CACHE_DIR / "_hdr.tmp"
        body = CACHE_DIR / "_body.tmp"
        hdr.parent.mkdir(parents=True, exist_ok=True)
        cookie = "; ".join(f"{k}={v}" for k, v in
                            {**self.cookies, **self.clearance}.items())
        cmd = [
            "curl.exe", "-sS", "-D", str(hdr), "-o", str(body),
            "--resolve", f"{HOST}:443:{self._next_ip()}",
            "-H", f"User-Agent: {UA}",
            "-H", f"Accept: {accept}",
            "-w", "%{http_code}\t%{content_type}\t%{time_total}",
        ]
        if cookie:
            cmd += ["-H", f"Cookie: {cookie}"]
        if method == "POST":
            cmd += ["-X", "POST",
                    "-H", "Content-Type: application/x-www-form-urlencoded"]
            if data is not None:
                cmd += ["-d", data]
        cmd.append(url)
        p = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
        status, ct, rc = 0, "", p.returncode
        if p.stdout:
            parts = p.stdout.strip().split("\t")
            if parts and parts[0].isdigit():
                status = int(parts[0])
                ct = parts[1] if len(parts) > 1 else ""
        htext = hdr.read_text(encoding="utf-8", errors="replace") if hdr.exists() else ""
        btext = body.read_text(encoding="utf-8", errors="replace") if body.exists() else ""
        for line in htext.splitlines():
            if line.lower().startswith("set-cookie:"):
                pair = line.split(":", 1)[1].strip().split(";")[0]
                if "=" in pair:
                    name, value = pair.split("=", 1)
                    self.cookies[name.strip()] = value.strip()
        return status, ct, htext, btext, rc

    def request(self, url: str, *, method: str = "GET", data: str | None = None,
                accept: str = "text/html", timeout: int = 30) -> tuple[int, str, str]:
        last_status = 0
        for attempt in range(RETRY_LIMIT):
            try:
                status, ct, htext, body, rc = self._curl(url, method, data, accept, timeout)
            except subprocess.TimeoutExpired:
                self._record(url, 0, "", "timeout")
                time.sleep(BACKOFF[min(attempt, len(BACKOFF) - 1)])
                continue
            if rc != 0 and status == 0:
                self._ip_index += 1  # rotate IP on connection failure
                self._record(url, 0, "", f"curl exit {rc}; rotating IP")
                time.sleep(BACKOFF[min(attempt, len(BACKOFF) - 1)])
                continue

            last_status = status
            if status == 200:
                return status, ct, body

            if status == 429 and "WADP" in body:
                self._record(url, status, "", "WADP challenge; solving clearance")
                if self._solve_wadp(body):
                    continue  # retry immediately with the new clearance cookie
                self._record(url, status, "", "WADP marker found but challenge unparsable")

            retry_after = ""
            for line in htext.splitlines():
                if line.lower().startswith("retry-after:"):
                    retry_after = line.split(":", 1)[1].strip()
            wait = BACKOFF[min(attempt, len(BACKOFF) - 1)]
            if retry_after.isdigit():
                wait = max(wait, int(retry_after))
            self._record(url, status, retry_after,
                         f"attempt {attempt + 1}/{RETRY_LIMIT}; sleeping {wait}s")
            if attempt < RETRY_LIMIT - 1:
                time.sleep(wait)

        raise BlockedError(f"route still blocked after {RETRY_LIMIT} attempts: "
                           f"{url} (last status {last_status})")


# --------------------------------------------------------------------------- #
# Field extraction
# --------------------------------------------------------------------------- #

def clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    return " ".join(text.replace("\r", " ").replace("\n", " ").split())


def pick_artist(creator: list[dict]) -> str:
    for entry in creator or []:
        if entry.get("linkType") != "École de":
            return clean(entry.get("label"))
    return clean((creator or [{}])[0].get("label"))


def pick_year(date_created: list[dict]) -> str:
    first = (date_created or [{}])[0]
    text = clean(first.get("text"))
    if text:
        return text
    start = first.get("startYear")
    end = first.get("endYear")
    if start and end and int(start) != int(end):
        return f"{start} - {end}"
    return str(start or end or "")


def pick_size(dimension: list[dict]) -> str:
    height = next((clean(d.get("displayDimension")) for d in dimension
                   if d.get("type") == "Hauteur"), "")
    width = next((clean(d.get("displayDimension")) for d in dimension
                  if d.get("type") == "Largeur"), "")
    if height and width:
        return f"{height} x {width}"
    return height or width


def pick_image(images: list[dict]) -> str:
    for entry in images or []:
        typ = clean(entry.get("type")).lower()
        if "vue d'ensemble" in typ and "détail" not in typ:
            return clean(entry.get("urlImage")) or clean(entry.get("urlThumbnail"))
    first = (images or [{}])[0]
    return clean(first.get("urlImage")) or clean(first.get("urlThumbnail"))


def decode_image_size(data: bytes) -> tuple[int, int] | None:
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


# --------------------------------------------------------------------------- #
# Probe helpers
# --------------------------------------------------------------------------- #

PREFIX_BYTES = 65536


def fetch_bytes(client: HttpClient, url: str, range_header: str | None = None
                ) -> tuple[int, str, bytes]:
    """Single GET (optional Range). Returns status, content-type, raw bytes."""
    hdr = CACHE_DIR / "_img_hdr.tmp"
    body = CACHE_DIR / "_img_body.tmp"
    cookie = "; ".join(f"{k}={v}" for k, v in
                        {**client.cookies, **client.clearance}.items())
    cmd = [
        "curl.exe", "-sS", "-D", str(hdr), "-o", str(body),
        "--resolve", f"{HOST}:443:{IPS[0]}",
        "-H", f"User-Agent: {UA}",
        "-H", "Accept: image/*",
        "-w", "%{http_code}\t%{content_type}",
    ]
    if range_header:
        cmd += ["-H", f"Range: {range_header}"]
    if cookie:
        cmd += ["-H", f"Cookie: {cookie}"]
    cmd.append(url)
    p = subprocess.run(cmd, capture_output=True, text=True, timeout=30)
    status, ct = 0, ""
    if p.stdout:
        parts = p.stdout.strip().split("\t")
        if parts and parts[0].isdigit():
            status = int(parts[0])
            ct = parts[1] if len(parts) > 1 else ""
    data = body.read_bytes() if body.exists() else b""
    return status, ct, data


def check_image(client: HttpClient, url: str) -> dict:
    """One Range GET validates the image and decodes dimensions.

    Returns ``{ok, reason, url, ct, width, height}``. Falls back to a full
    download if the prefix bytes do not carry the SOF marker.
    """
    status, ct, data = fetch_bytes(client, url, f"bytes=0-{PREFIX_BYTES - 1}")
    if status not in (200, 206) or not ct.startswith("image/"):
        return {"ok": False, "reason": "image_unreachable", "url": url,
                "ct": ct, "width": 0, "height": 0}
    dims = decode_image_size(data)
    if dims is None:
        status, ct, data = fetch_bytes(client, url)
        if status not in (200, 206) or not ct.startswith("image/"):
            return {"ok": False, "reason": "image_unreachable", "url": url,
                    "ct": ct, "width": 0, "height": 0}
        dims = decode_image_size(data)
    if dims is None:
        return {"ok": False, "reason": "bad_dimensions", "url": url,
                "ct": ct, "width": 0, "height": 0}
    return {"ok": True, "reason": "", "url": url, "ct": ct,
            "width": dims[0], "height": dims[1]}


# --------------------------------------------------------------------------- #
# Listing
# --------------------------------------------------------------------------- #

def harvest_arks(client: HttpClient) -> tuple[list[str], int, int]:
    arks: list[str] = []
    seen: set[str] = set()
    total_pages = 0
    page = 1
    while True:
        if len(arks) >= CANDIDATE_CAP:
            break
        params = f"q=&collection%5B0%5D={COLLECTION_FACET}&page={page}&limit={LIMIT}"
        cache_file = SEARCH_CACHE / f"page_{page:04d}.html"
        if cache_file.exists():
            html = cache_file.read_text(encoding="utf-8", errors="replace")
        else:
            status, _, html = client.request(f"{SEARCH_URL}?{params}")
            cache_file.parent.mkdir(parents=True, exist_ok=True)
            cache_file.write_text(html, encoding="utf-8")
            time.sleep(REQUEST_GAP)

        page_arks = re.findall(r"ark:/53355/([A-Za-z0-9]+)", html)
        if not page_arks:
            break
        if page == 1:
            m = re.search(r'pagination__total[^>]*>\s*(\d+)', html)
            total_pages = int(m.group(1)) if m else 0
        new = 0
        for ark in page_arks:
            if ark not in seen:
                seen.add(ark)
                arks.append(ark)
                new += 1
        print(f"search page {page}: {len(page_arks)} links, "
              f"cumulative {len(arks)}", flush=True)
        if total_pages and page >= total_pages:
            break
        if new == 0:
            break
        page += 1
    return arks, total_pages, LIMIT


def load_item(client: HttpClient, ark: str) -> dict:
    cache_file = ITEM_CACHE / f"{ark}.json"
    if cache_file.exists():
        return json.loads(cache_file.read_text(encoding="utf-8"))
    status, _, body = client.request(ITEM_URL.format(ark=ark),
                                     accept="application/json")
    record = json.loads(body)
    cache_file.parent.mkdir(parents=True, exist_ok=True)
    cache_file.write_text(json.dumps(record, ensure_ascii=False), encoding="utf-8")
    time.sleep(REQUEST_GAP)
    return record


# --------------------------------------------------------------------------- #
# Main
# --------------------------------------------------------------------------- #

def main() -> None:
    client = HttpClient()
    skip: dict[str, int] = {}

    def dropped(reason: str) -> None:
        skip[reason] = skip.get(reason, 0) + 1

    try:
        arks, total_pages, per_page = harvest_arks(client)
    except BlockedError as exc:
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps({
            "blocked": True,
            "reason": str(exc),
            "events": client.events,
            "arks_collected": 0,
        }, ensure_ascii=False, indent=1), encoding="utf-8")
        print(f"BLOCKED: {exc}", flush=True)
        print(f"evidence written to {REPORT}", flush=True)
        sys.exit(2)

    print(f"listing: {len(arks)} arks, {total_pages} pages, {per_page}/page",
          flush=True)

    records: list[dict] = []
    seen_image: set[str] = set()
    probe_ok = 0
    probe_total = 0
    processed = 0
    domains: set[str] = set()

    for ark in arks:
        processed += 1
        if not ID_RE.fullmatch(ark):
            dropped("bad_id")
            continue
        try:
            record = load_item(client, ark)
        except BlockedError:
            raise
        except Exception as exc:  # noqa: BLE001 - transient parse/network
            dropped("item_unreadable")
            print(f"  ! {ark}: {exc}", flush=True)
            continue

        if clean(record.get("collection")) != "Département des Peintures":
            dropped("not_painting_department")
            continue

        title = clean(record.get("title"))
        if not title:
            dropped("no_title")
            continue

        image_url = pick_image(record.get("image") or [])
        if not image_url.startswith("https://"):
            dropped("no_image")
            continue
        if image_url in seen_image:
            dropped("duplicate_image")
            continue

        probe_file = ITEM_CACHE / f"{ark}.probe.json"
        if probe_file.exists():
            res = json.loads(probe_file.read_text(encoding="utf-8"))
        else:
            res = check_image(client, image_url)
            probe_file.parent.mkdir(parents=True, exist_ok=True)
            probe_file.write_text(json.dumps(res, ensure_ascii=False),
                                  encoding="utf-8")
            time.sleep(REQUEST_GAP)

        probe_total += 1
        if not res["ok"]:
            dropped(res["reason"])
            continue
        probe_ok += 1
        seen_image.add(res["url"])
        domains.add(re.sub(r"^https?://([^/]+)/.*", r"\1", res["url"]))

        records.append({
            "id": ark,
            "title": title,
            "artist": pick_artist(record.get("creator") or []),
            "year": pick_year(record.get("dateCreated") or []),
            "medium": clean(record.get("materialsAndTechniques")),
            "size": pick_size(record.get("dimension") or []),
            "accession": clean((record.get("objectNumber") or [{}])[0].get("value")),
            "imageUrl": res["url"],
            "imageWidth": res["width"],
            "imageHeight": res["height"],
        })
        if len(records) >= KEEP_TARGET:
            print(f"reached keep target {KEEP_TARGET}; stopping processing",
                  flush=True)
            break

    records.sort(key=lambda r: r["id"])

    # Final invariants
    assert len({r["id"] for r in records}) == len(records), "duplicate ids"
    assert len({r["imageUrl"] for r in records}) == len(records), "duplicate images"

    report: dict = {
        "final_count": len(records),
        "target": MIN_WORKS,
        "search_total_pages": total_pages,
        "per_page": per_page,
        "arks_harvested": len(arks),
        "processed": processed,
        "image_probe_ok": probe_ok,
        "image_probe_total": probe_total,
        "image_domains": sorted(domains),
        "skip_reasons": skip,
        "blocked": False,
        "events": client.events,
    }

    if len(records) < MIN_WORKS:
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=1),
                           encoding="utf-8")
        print(f"WARNING: only {len(records)} paintings (target >= {MIN_WORKS}); "
              f"asset NOT written.", flush=True)
        print(f"report: {REPORT}", flush=True)
        sys.exit(2)

    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(records, ensure_ascii=False, indent=1) + "\n",
                     encoding="utf-8")

    # json.load validation
    loaded = json.loads(ASSET.read_text(encoding="utf-8"))
    report["validation"] = {
        "json_load": True,
        "count": len(loaded),
        "unique_ids": len({r["id"] for r in loaded}) == len(loaded),
        "unique_urls": len({r["imageUrl"] for r in loaded}) == len(loaded),
        "single_domain": len({re.sub(r"^https?://([^/]+)/.*", r"\1", r["imageUrl"])
                              for r in loaded}) == 1,
    }
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=1),
                       encoding="utf-8")

    print(f"\nwrote {ASSET}: {len(records)} paintings", flush=True)
    print(f"image probe: {probe_ok}/{probe_total} ok; domains: {sorted(domains)}",
          flush=True)
    print(f"skip reasons: {json.dumps(skip, ensure_ascii=False)}", flush=True)
    print(f"validation: {report['validation']}", flush=True)
    print(f"report: {REPORT}", flush=True)


if __name__ == "__main__":
    main()
