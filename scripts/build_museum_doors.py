#!/usr/bin/env python3
"""Build the twenty museum-door thumbnails shipped in the APK.

The Explore page's museum rail used to be a row of text chips: a reader could
not see which collection a wing held until they tapped the chip and waited for
the grid. These 360px WebP images give every museum a visible door on the first
frame, including cold installs and offline launches. They are deliberately
small (long side 360px, quality 80) and are drawn with ContentScale.Fit so a
portrait work is never cropped to a landscape band.

Each image is the same open-access / museum-copyright artwork the app already
shows; rights and attribution live in NOTICE.md. Re-run only when a museum's
representative work changes, then bump the asset names or invalidate any
future widget/cover cache (these assets are not cached by Coil).

Every registered museum owns a door regardless of catalogue size. Pass door
keys to rebuild only those (e.g. ``python scripts/build_museum_doors.py whitney``);
without arguments every door is rebuilt.

Usage:
    python scripts/build_museum_doors.py [key ...]
"""

from __future__ import annotations

import io
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
UA = "DailyMasterpiece/2.17.0 (personal art viewer; museum-door builder)"

# key, source work, credit line, image url
DOORS = [
    (
        "cleveland",
        "Hunting near Hartenfels Castle / Lucas Cranach the Elder",
        "Lucas Cranach the Elder",
        "https://openaccess-cdn.clevelandart.org/1958.425/1958.425_web.jpg",
    ),
    (
        "va",
        "The Sea off Satta in Suruga Province / Utagawa Hiroshige",
        "Utagawa Hiroshige",
        "https://framemark.vam.ac.uk/collections/2013GG4388/full/!800,800/0/default.jpg",
    ),
    (
        "rijks",
        "The Milkmaid / Johannes Vermeer",
        "Johannes Vermeer",
        "https://iiif.micr.io/QkOGy/full/!800,800/0/default.jpg",
    ),
    (
        "getty",
        "Irises / Vincent van Gogh",
        "Vincent van Gogh",
        "https://media.getty.edu/iiif/image/8c255d80-7382-46db-9fa8-892c0d37247e/full/!800,800/0/default.jpg",
    ),
    (
        "met",
        "Under the Wave off Kanagawa / Katsushika Hokusai",
        "Katsushika Hokusai",
        "https://collectionapi.metmuseum.org/api/collection/v1/iiif/45434/main-image",
    ),
    (
        "tretyakov",
        "Morning in a Pine Forest / Ivan Shishkin",
        "Ivan Shishkin",
        "https://cdn.tretyakov.ru/mytretyakov/25/eab17226ef57de37eafa3177e746355e/2349674b95d2d549d274f216fe4ec2a4.jpg",
    ),
    (
        "dpm",
        "Flower and Bird Album / Giuseppe Castiglione",
        "郎世宁",
        "https://shuziwenwu-1259446244.cos.ap-beijing.myqcloud.com/relic/2011301033353281536/84f7bd6a5d2a49a2ba582c3da465ab77.png?imageMogr2/thumbnail/800x/format/jpg",
    ),
    (
        "nga",
        "The Calling of the Apostles Peter and Andrew / Duccio di Buoninsegna",
        "Duccio di Buoninsegna",
        "https://api.nga.gov/iiif/8c36f19a-c3c2-450f-b6b7-5217d1eafc82/full/!800,800/0/default.jpg",
    ),
    (
        "nationalmuseum",
        "Norwegian Mountain Landscape / Johan Christian Dahl",
        "Johan Christian Dahl",
        "https://nationalmuseumse.iiifhosting.com/iiif/c433069ca0a747750569c9adbe2e803154b707bc0143401c2503f9c43ab7862a/full/!800,800/0/default.jpg",
    ),
    (
        "mia",
        "Garden in Provence / Armand Guillaumin",
        "Armand Guillaumin",
        "https://img.artsmia.org/web_objects_cache/124000/600/60/124666/mia_8004517_400.jpg",
    ),
    (
        "smk",
        "Evening in the Living Room / Vilhelm Hammershøi",
        "Vilhelm Hammershøi",
        "https://iip-thumb.smk.dk/iiif/jp2/5x21tg258_KMS6658.tif.jp2/full/!1024,/0/default.jpg",
    ),
    (
        "si",
        "Excelsior Geyser, Yellowstone Park / Thomas Moran",
        "Thomas Moran",
        "https://ids.si.edu/ids/deliveryService?id=SAAM-1958.5.1_1&max=800",
    ),
    (
        "yale",
        "Staffa, Fingal's Cave / J. M. W. Turner",
        "J. M. W. Turner",
        "https://images.collections.yale.edu/iiif/2/ycba:76324c8c-635d-430a-b3db-c5da6b510151/full/!800,800/0/default.jpg",
    ),
    (
        "staedel",
        "Villa by the Sea / Arnold Böcklin",
        "Arnold Böcklin",
        "https://cdn.staedelmuseum.de/images/7a/74/1260/thumb-xl.jpg",
    ),
    (
        "ngl",
        "Two Crabs / Vincent van Gogh",
        "Vincent van Gogh",
        "https://www.nationalgallery.org.uk/media/up4f4xoa/l-0995-00-000007-web-hd.jpg?rmode=max&width=1200&height=1200&v=1dbcbca90cd5650",
    ),
    (
        "louvre",
        "Flore, Pomone et Cérès / Peter Paul Rubens",
        "Peter Paul Rubens",
        "https://collections.louvre.fr/media/cache/large/0000000021/0000052683/0000940889_OG.JPG",
    ),
    (
        "pushkin",
        "Luncheon on the grass / Claude Monet",
        "Claude Monet",
        "https://collection.pushkinmuseum.art/api/spf/YkJaOloGCQrzl_fb8dS8Wc5L6DoW9qA0DT3ZLeR3mIg0B6Eh2X90oq1QvEdA8A8A.jpg?w=800&h=800",
    ),
    (
        "whitney",
        "Early Sunday Morning / Edward Hopper",
        "Edward Hopper",
        "https://whitneymedia.org/assets/artwork/46345/31_426_cropped.jpg",
    ),
    (
        "pinakothek",
        "Selbstbildnis im Pelzrock / Albrecht Dürer",
        "Albrecht Dürer",
        "https://cdn.thenetexperts.info/image/authenticated/s--XBh_ShAg--/q_60/w_400/artworks/ALBRECHT-DUERER-1471_SELBSTBILDNIS-IM-PELZROCK-537_1400482_CC-BY-SA_BSTGS.jpg",
    ),
    (
        "capodimonte",
        "Pope Paul III with his Grandsons Alessandro and Ottavio Farnese / Titian",
        "Titian",
        "https://www.wga.hu/art/t/tiziano/10/3/4paul3.jpg",
    ),
]


def fetch(url: str) -> bytes:
    """Download with curl.

    Python's bundled OpenSSL cannot complete the handshake to several museum
    CDNs on this Windows build, while the system curl can; using curl also
    keeps redirects and the shared User-Agent consistent with the app's
    existing asset scripts.
    """
    curl = shutil.which("curl")
    if curl is None:
        raise RuntimeError("curl is required to build museum doors")
    with tempfile.NamedTemporaryFile(suffix=".img", delete=False) as tmp:
        target = Path(tmp.name)
    try:
        subprocess.run(
            [
                curl,
                "-sS",
                "-L",
                "--fail",
                "--max-time",
                "60",
                "-A",
                UA,
                "-o",
                str(target),
                url,
            ],
            check=True,
        )
        return target.read_bytes()
    finally:
        target.unlink(missing_ok=True)


def build(only: set[str]) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    doors = [d for d in DOORS if not only or d[0] in only]
    if only:
        missing = only - {d[0] for d in DOORS}
        if missing:
            raise SystemExit(f"unknown door keys: {sorted(missing)}")
    for key, work, _credit, url in doors:
        raw = fetch(url)
        image = Image.open(io.BytesIO(raw))
        if image.format not in {"JPEG", "PNG", "WEBP"}:
            raise RuntimeError(f"{work}: unexpected format {image.format}")
        image = ImageOps.exif_transpose(image).convert("RGBA")
        # Flatten any transparency onto the app's warm mat board, not pure
        # white: a transparent PNG otherwise gets a bright halo inside the
        # dark frame.
        mat = Image.new("RGBA", image.size, (244, 239, 228, 255))
        image = Image.alpha_composite(mat, image).convert("RGB")
        image.thumbnail((360, 360), Image.Resampling.LANCZOS)
        target = OUT / f"museum_{key}.webp"
        image.save(target, "WEBP", quality=80, method=6)
        print(f"{target.relative_to(ROOT)}  {image.width}x{image.height}  {target.stat().st_size} B")


if __name__ == "__main__":
    try:
        build(set(sys.argv[1:]))
    except Exception as exc:  # noqa: BLE001 - a build helper should print the failing door
        print(f"museum doors failed: {exc}", file=sys.stderr)
        raise
