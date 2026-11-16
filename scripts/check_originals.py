"""Check what the download button actually fetches, per museum.

The stored `commonsUrl` is an 800px display variant; `downloadUrl(Quality.ORIGINAL)`
is supposed to upgrade it to the master file. This script takes one work from
each institution, applies the same upgrade the app applies, fetches the bytes and
reports the real pixel size next to the size recorded in the seed. If they
differ, the "original" is a resized copy.

Usage: python scripts/check_originals.py [--all]
"""
import io
import json
import os
import re
import sys
import urllib.request

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SEED = os.path.join(ROOT, 'app/src/main/assets/seed_paintings.json')

UA = {'User-Agent': 'Mozilla/5.0 (compatible; DailyMasterpiece/1.0)'}

IIIF_HOSTS = ('framemark.vam.ac.uk', 'iiif.micr.io', 'media.getty.edu',
              'api.nga.gov', 'iip.smk.dk', 'images.collections.yale.edu')


def upgrade(url):
    """Mirror of CommonsImage.highResUrl() as it stands."""
    if '/full/' in url and any(h in url for h in IIIF_HOSTS):
        return re.sub(r'/full/[^/]+/', '/full/max/', url)
    if 'shuziwenwu-' in url or 'imageMogr2' in url or 'digicol.dpm.org.cn' in url:
        return url.split('?')[0]
    return url.replace('_web.jpg', '_print.jpg')


def fetch(url):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=45) as r:
        return r.status, r.headers.get('Content-Type'), r.read()


def main():
    paintings = json.load(open(SEED, encoding='utf-8'))
    first = {}
    for p in paintings:
        first.setdefault(p['museum'], p)

    only = [a for a in sys.argv[1:] if not a.startswith('--')]
    for museum, p in first.items():
        if only and museum not in only:
            continue
        url = upgrade(p['commonsUrl'])
        try:
            status, ctype, body = fetch(url)
            im = Image.open(io.BytesIO(body))
            w, h = im.size
        except Exception as e:
            print(f'{museum}: {str(e)[:70]}')
            continue
        expect = (p['imageWidth'], p['imageHeight'])
        ratio = w / expect[0] if expect[0] else 0
        flag = 'OK' if abs(w - expect[0]) <= 8 else f'RESIZED ({ratio:.2f}x width)'
        print(f'{museum}: {w}x{h} vs seed {expect[0]}x{expect[1]}  {flag}  '
              f'{ctype} {len(body)//1024}KB')
        print(f'    {url}')


if __name__ == '__main__':
    main()
