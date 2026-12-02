import json, re, time, urllib.request, pathlib, sys
from concurrent.futures import ThreadPoolExecutor, as_completed

# One-off index builder: save the museum's painting browse page as
# `nmpaint.html` in the repo root (it embeds __NEXT_DATA__ with collection
# 5005 / 5006 ids), then run this. The raw response cache is kept under
# scripts/_nationalmuseum_raw.json while the run is in progress.
BASE = pathlib.Path(__file__).resolve().parent.parent
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"


def fetch(url: str) -> str:
    last = None
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "en"})
            with urllib.request.urlopen(req, timeout=30) as r:
                return r.read().decode("utf-8", "replace")
        except Exception as e:  # noqa
            last = e
            time.sleep(1.0 + attempt)
    raise last


def parse_item(oid: str) -> dict:
    url = f"https://collection.nationalmuseum.se/en/collection/item/{oid}/"
    html = fetch(url)
    m = re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>', html, re.S)
    if not m:
        raise ValueError(f"no next data for {oid}")
    item = json.loads(m.group(1))["props"]["pageProps"]["data"]["item"]

    def s(key):
        v = item.get(key, "")
        return v.strip() if isinstance(v, str) else ""

    title = s("ObjTitleMainTxt") or s("ObjTitleMainTxt_sv")
    artist = s("ObjPersonRefTxt")
    date = s("ObjDateMainTxt") or s("ObjDateGroupTxt")
    inv = s("ObjInventoryNumberTxt")
    coll = s("ObjCollectionTxt")
    iiif = s("ObjIIIFLnkTxt")
    desc = s("ObjDescriptionTxt") or s("ObjDescriptionTxt_sv")
    material = s("ObjMaterialTxt")
    technique = s("ObjTechniqueTxt")
    dimensions = s("ObjDimensionGroupTxt")
    uuid = ""
    mm = re.search(r"/iiif/([0-9a-f]{32,})/", iiif)
    if mm:
        uuid = mm.group(1)

    if "creativecommons.org/licenses/by-sa/" in html:
        lic = "CC BY-SA 4.0"
    elif "creativecommons.org/publicdomain/mark/" in html:
        lic = "PD"
    else:
        lic = "unknown"

    # Trim the noisy prefixes the museum's text uses.
    date = re.sub(r"^(Made|Signed|Production):\s*", "", date, flags=re.I)
    desc = re.sub(r"^(Description|Inventory description):\s*", "", desc, flags=re.I)
    desc = re.sub(r"\s+", " ", desc).strip()
    if len(desc) > 700:
        desc = desc[:700].rsplit(" ", 1)[0] + "…"

    return {
        "id": oid,
        "title": title,
        "artist": artist,
        "date": date,
        "inventory": inv,
        "collection": coll,
        "uuid": uuid,
        "license": lic,
        "description": desc,
        "material": material,
        "technique": technique,
        "dimensions": dimensions,
        "source": url,
    }


def main() -> None:
    html = (BASE / "nmpaint.html").read_text(encoding="utf-8")
    m = re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>', html, re.S)
    page = json.loads(m.group(1))
    cols = {c["Id"]: c for c in page["props"]["pageProps"]["collections"]}
    ids = []
    for cid in ("5005", "5006"):
        for it in cols[cid]["OclObjectRef"]["Items"]:
            oid = it["ReferencedId"]
            if oid not in ids:
                ids.append(oid)

    raw_path = BASE / "scripts" / "_nationalmuseum_raw.json"
    done = {}
    if raw_path.exists():
        done = {r["id"]: r for r in json.loads(raw_path.read_text(encoding="utf-8"))}

    todo = [oid for oid in ids if oid not in done]
    print(f"total={len(ids)} cached={len(done)} todo={len(todo)}", flush=True)
    with ThreadPoolExecutor(max_workers=8) as ex:
        futures = {ex.submit(parse_item, oid): oid for oid in todo}
        for n, fut in enumerate(as_completed(futures), 1):
            oid = futures[fut]
            try:
                done[oid] = fut.result()
            except Exception as e:
                print(f"FAIL {oid}: {e}", flush=True)
            if n % 20 == 0:
                raw_path.write_text(json.dumps(list(done.values()), ensure_ascii=False, indent=1), encoding="utf-8")
                print(f"{n}/{len(todo)}", flush=True)

    rows = list(done.values())
    raw_path.write_text(json.dumps(rows, ensure_ascii=False, indent=1), encoding="utf-8")
    good = [r for r in rows if r["uuid"] and r["title"] and r["artist"] and "Paintings" in r["collection"]]
    print("rows", len(rows), "good", len(good), flush=True)
    print("license", {k: sum(1 for r in good if r["license"] == k) for k in {r["license"] for r in good}}, flush=True)
    print("sample", json.dumps(good[:2], ensure_ascii=False, indent=1), flush=True)

    # Ship only public-domain oils: the remainder are CC BY-SA photographs
    # whose photographer credit the Explore card cannot display.
    keep = [
        r for r in good
        if r["license"] == "PD" and "Oil paint" in r["material"] and "Painting" in r["technique"]
    ]
    keep.sort(key=lambda r: int(r["id"]) if r["id"].isdigit() else 0)
    wire = [
        {
            "id": r["id"],
            "title": re.sub(r"\s+", " ", r["title"]).strip(),
            "artist": re.sub(r"\s*\([0-9][^)]*\)", "", r["artist"]).strip(" ,"),
            "uuid": r["uuid"],
        }
        for r in keep
    ]
    out = BASE / "app" / "src" / "main" / "assets" / "nationalmuseum_paintings.json"
    out.write_text(json.dumps(wire, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"asset rows={len(wire)} bytes={out.stat().st_size}", flush=True)



if __name__ == "__main__":
    main()
