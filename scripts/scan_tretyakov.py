"""Index the Tretyakov's public gallery API into scripts/tretyakov_index.json.

The daily rotation needs the Russian painters of the 巡回展览画派, and the
Tretyakov is the only open catalogue that carries them. Its gallery endpoint
pages through the whole hanging (`?lang=en&pageNum=N`) and each record names the
painter, the work, and two versions of the same photograph: a `/thumb/…_x1.jpg`
tile and a full `…jpg`. The full one is what the app asks for — the transform
that derives it is right for most records but not all, so both are stored and
the builder asks the CDN which one it will actually serve.

Usage: python scripts/scan_tretyakov.py
"""
import json
import os
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
UA = {'User-Agent': 'Mozilla/5.0 (daily-masterpiece/3.0)'}


def get(url):
    req = urllib.request.Request(url, headers=UA)
    return json.loads(urllib.request.urlopen(req, timeout=45).read().decode())


items = []
for page in range(1, 40):
    try:
        d = get('https://my.tretyakov.ru/api/v1/gallery/get/?lang=en&pageNum=%d' % page)
    except Exception as e:
        print('page', page, 'ERR', str(e)[:60])
        continue
    rows = (d.get('data') or {}).get('items') or []
    if not rows:
        break
    for it in rows:
        if not isinstance(it, dict):
            continue
        pics = [p for p in (it.get('picture') or []) if isinstance(p, str) and p]
        bigs = [p for p in (it.get('pictureBig') or []) if isinstance(p, str) and p]
        authors = [a for a in (it.get('author') or []) if isinstance(a, dict)]
        author = (authors[0].get('name') if authors else '') or ''
        items.append({
            'id': it.get('id'),
            'name': it.get('name'),
            'author': author,
            'period': it.get('period'),
            'picture': pics[0] if pics else '',
            'pictureBig': bigs[0] if bigs else '',
            'style': [s.get('propertyNameEnValue') for s in (it.get('style') or []) if isinstance(s, dict)],
        })
    print('page', page, 'rows', len(rows), 'total', len(items))

out = os.path.join(HERE, 'tretyakov_index.json')
json.dump(items, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('written', out, len(items))
