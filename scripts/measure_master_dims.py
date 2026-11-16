"""Measure the pixels the download button will actually hand over.

The seed's imageWidth/imageHeight were taken from the stored *display* URL, so
321 of 365 works claim to be 800×800 — a square that no painting is. The detail
page prints those numbers under 下载原图, so they have to describe the master
file, not the thumbnail.

Cheap where possible: IIIF hosts answer /info.json with the native size (NGA
caps its master at a 4096 box, so that is applied), Cleveland's open-access API
lists the print derivative it serves, and the rest (Met / Tretyakov / 故宫, 28
works) are downloaded and decoded.

Usage: python scripts/measure_master_dims.py [--write]
"""
import io
import json
import os
import re
import sys
import urllib.error
import urllib.request

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SEED = os.path.join(ROOT, 'app/src/main/assets/seed_paintings.json')
OUT = os.path.join(ROOT, 'scripts/master_dims.json')

UA = {'User-Agent': 'Mozilla/5.0 (compatible; DailyMasterpiece/1.0)'}

IIIF_HOSTS = ('framemark.vam.ac.uk', 'iiif.micr.io', 'media.getty.edu',
              'api.nga.gov', 'iip.smk.dk', 'images.collections.yale.edu')

# api.nga.gov renders at most a 4096 box whatever is asked for, so the master
# it serves is smaller than its own info.json advertises.
NGA_BOX = 4096


def is_iiif(url):
    return '/full/' in url and any(h in url for h in IIIF_HOSTS)


def master_url(url):
    """Mirror of CommonsImage.highResUrl() after the fix."""
    if is_iiif(url):
        return re.sub(r'/full/[^/]+/', '/full/max/', url)
    if 'shuziwenwu' in url or 'imageMogr2' in url or 'digicol.dpm.org.cn' in url:
        return url.split('?')[0]
    if url.endswith('_web.jpg'):
        return url.replace('_web.jpg', '_print.jpg')
    return url


def get(url, timeout=25):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout) as r:
        return r.read()


def iiif_size(url):
    base = url.split('/full/')[0]
    info = json.loads(get(base + '/info.json', 30))
    w, h = int(info['width']), int(info['height'])
    if 'api.nga.gov' in url and max(w, h) > NGA_BOX:
        scale = NGA_BOX / max(w, h)
        w, h = round(w * scale), round(h * scale)
    return w, h


def cleveland_size(accession):
    data = json.loads(get('https://openaccess-api.clevelandart.org/api/artworks/' + accession, 30))
    im = data['data']['images']
    tier = im.get('print') or im.get('full') or im.get('web')
    return int(tier['width']), int(tier['height'])


def decode_size(url):
    im = Image.open(io.BytesIO(get(url)))
    return im.size


def main():
    write = '--write' in sys.argv
    paintings = json.load(open(SEED, encoding='utf-8'))
    dims, changed, failed = {}, 0, []

    for p in paintings:
        pid, url = p['id'], p['commonsUrl']
        try:
            if is_iiif(url):
                w, h = iiif_size(master_url(url))
            elif 'clevelandart.org' in url:
                w, h = cleveland_size(p['accession'])
            else:
                w, h = decode_size(master_url(url))
        except Exception as e:
            failed.append((pid, p['museum'], str(e)[:70]))
            dims[pid] = [p['imageWidth'], p['imageHeight']]
            continue
        dims[pid] = [w, h]
        if (w, h) != (p['imageWidth'], p['imageHeight']):
            changed += 1
        if len(dims) % 25 == 0:
            print(f'  {len(dims)}/{len(paintings)} … {p["museum"]}', flush=True)

    json.dump(dims, open(OUT, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(f'measured {len(dims)} works, {changed} differ from the seed, {len(failed)} failed', flush=True)
    for f in failed:
        print('  failed', f)

    if write:
        for p in paintings:
            w, h = dims[p['id']]
            p['imageWidth'], p['imageHeight'] = w, h
        # Same shape the builder writes: two-space indent, no ASCII escaping.
        with open(SEED, 'w', encoding='utf-8', newline='\n') as fh:
            json.dump(paintings, fh, ensure_ascii=False, indent=2)
            fh.write('\n')
        print('seed updated')


if __name__ == '__main__':
    main()
