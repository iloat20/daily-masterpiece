import json, os, urllib.request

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
        pic = (it.get('picture') or [''])[0]
        authors = [a for a in (it.get('author') or []) if isinstance(a, dict)]
        author = (authors[0].get('name') if authors else '') or ''
        items.append({
            'id': it.get('id'),
            'name': it.get('name'),
            'author': author,
            'period': it.get('period'),
            'picture': pic,
            'style': [s.get('propertyNameEnValue') for s in (it.get('style') or []) if isinstance(s, dict)],
        })
    print('page', page, 'rows', len(rows), 'total', len(items))

out = os.path.join(HERE, '_tretyakov_index.json')
json.dump(items, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('written', out, len(items))
