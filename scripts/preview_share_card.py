"""Desktop preview of the share card.

Mirrors the coordinates in ShareCard.kt (1080 × 1920, margin 84, frame 14,
mat 26) with PIL so the composition can be judged before it ships. Fonts are
Windows' SimSun / Microsoft YaHei rather than Android's Noto, so the text width
is approximate — this checks layout, not pixel-perfect typography.

Usage: python scripts/preview_share_card.py <painting-id> [<painting-id> ...]
"""
import json
import os
import re
import sys
import urllib.request

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SEED = os.path.join(ROOT, 'app/src/main/assets/seed_paintings.json')
POEMS = os.path.join(ROOT, 'app/src/main/assets/seed_poems.json')
OUT = os.path.join(ROOT, 'docs/share-preview')

W, H = 1080, 1920
MARGIN, FRAME, MAT = 84, 14, 26

THEME = {
    'wall': (0x16, 0x13, 0x0F),
    'surface': (0x22, 0x1C, 0x14),
    'ink': (0xED, 0xE4, 0xD3),
    'muted': (0xA8, 0x9B, 0x83),
    'accent': (0xC9, 0xA3, 0x5C),
    'frame': (0x0D, 0x0B, 0x08),
    'matBoard': (0x05, 0x04, 0x03),
    'seal': (0xB5, 0x45, 0x34),
    'onAccent': (0x24, 0x1C, 0x0E),
    'matte': (0xA8, 0x9B, 0x83),
}

SERIF = 'C:/Windows/Fonts/simsun.ttc'
SANS = 'C:/Windows/Fonts/msyh.ttc'


def font(path, size, bold=False):
    try:
        idx = 1 if (bold and path.endswith('.ttc')) else 0
        return ImageFont.truetype(path, int(size), index=idx)
    except Exception:
        return ImageFont.truetype(path, int(size))


def wrap(text, f, max_w, draw):
    """Character-wise wrapping for CJK, word-wise for Latin."""
    lines, cur = [], ''
    for token in re.findall(r'\S+\s*|\n', text):
        candidate = cur + token
        if draw.textlength(candidate.rstrip(), font=f) <= max_w or not cur:
            cur = candidate
        else:
            lines.append(cur.rstrip())
            cur = token
    if cur.strip():
        lines.append(cur.rstrip())
    return lines


def paragraph(draw, text, x, y, max_w, f, max_lines, spacing, fill):
    lines = wrap(text, f, max_w, draw)
    if len(lines) > max_lines:
        lines = lines[:max_lines]
        lines[-1] = lines[-1][:-1] + '…'
    line_h = f.size * spacing
    for i, ln in enumerate(lines):
        draw.text((x, y + i * line_h), ln, font=f, fill=fill)
    return len(lines) * line_h


def fetch_image(url, target_w):
    try:
        req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
        data = urllib.request.urlopen(req, timeout=30).read()
        import io
        return Image.open(io.BytesIO(data)).convert('RGB')
    except Exception as e:
        print('  image failed:', str(e)[:60])
        return None


def card_title(raw):
    s = re.sub(r'\s+', ' ', raw).strip()
    if len(s) <= 46:
        return s
    for marker in (', from ', ', From ', ', after ', ' from '):
        i = s.find(marker)
        if i > 0:
            return s[:i]
    i = s.find(', ')
    return s[:i] if 0 < i <= 70 else s


def render(painting, poem, path):
    img = Image.new('RGB', (W, H), THEME['wall'])
    d = ImageDraw.Draw(img)

    # vertical wash, wall -> surface
    for row in range(H):
        t = row / H
        color = tuple(int(THEME['wall'][i] * (1 - t) + THEME['surface'][i] * t) for i in range(3))
        d.line([(0, row), (W, row)], fill=color)

    content_w = W - MARGIN * 2

    # header
    d.text((MARGIN, 74), '每 日 一 画', font=font(SERIF, 34), fill=THEME['accent'])
    date = '2026.11.16'
    dw = d.textlength(date, font=font(SANS, 26))
    d.text((W - MARGIN - dw, 78), date, font=font(SANS, 26), fill=THEME['muted'])
    d.line([(MARGIN, 142), (W - MARGIN, 142)], fill=(60, 52, 42), width=2)

    # frame
    art = fetch_image(painting['commonsUrl'], 1080)
    art_top, box_w, box_h = 186, content_w, 1010
    inner_w, inner_h = box_w - (FRAME + MAT) * 2, box_h - (FRAME + MAT) * 2
    aspect = (art.width / art.height) if art else painting['imageWidth'] / max(painting['imageHeight'], 1)
    pic_w = inner_w
    pic_h = pic_w / aspect
    if pic_h > inner_h:
        pic_h = inner_h
        pic_w = pic_h * aspect
    outer_w, outer_h = pic_w + (FRAME + MAT) * 2, pic_h + (FRAME + MAT) * 2
    left = (W - outer_w) / 2
    frame_box = (left, art_top, left + outer_w, art_top + outer_h)

    d.rectangle(frame_box, fill=THEME['frame'])
    mat_box = (frame_box[0] + FRAME, frame_box[1] + FRAME, frame_box[2] - FRAME, frame_box[3] - FRAME)
    d.rectangle(mat_box, fill=THEME['matBoard'])
    pic_box = (mat_box[0] + MAT, mat_box[1] + MAT, mat_box[2] - MAT, mat_box[3] - MAT)
    # the picture may letterbox inside the mount
    if art:
        ph = min(pic_box[3] - pic_box[1], pic_h)
        pw = ph * aspect
        px = (pic_box[0] + pic_box[2]) / 2 - pw / 2
        py = (pic_box[1] + pic_box[3]) / 2 - ph / 2
        img.paste(art.resize((int(pw), int(ph)), Image.LANCZOS), (int(px), int(py)))
    d.rectangle(pic_box, outline=(180, 170, 150), width=2)

    # tombstone
    y = frame_box[3] + 88
    y += paragraph(d, card_title(painting['title']), MARGIN, y, content_w, font(SERIF, 56, True), 2, 1.16, THEME['ink'])
    y += 18
    y += paragraph(d, painting['artist'], MARGIN, y, content_w, font(SANS, 34), 1, 1.2, THEME['ink'])
    y += 10
    facts = ' · '.join([painting['year'], painting['medium'], painting['museum']])
    y += paragraph(d, facts, MARGIN, y, content_w, font(SANS, 26), 2, 1.25, THEME['muted'])

    # verse anchored to the foot of the card
    verse_top = H
    verse_h = 0
    poem_lines = []
    if poem and poem.get('line'):
        pf = font(SERIF, 46)
        poem_lines = wrap(poem['line'], pf, content_w, d)[:2]
        src = ' · '.join([x for x in (poem.get('dynasty'), poem.get('author')) if x])
        if poem.get('title'):
            src += '《%s》' % poem['title']
        verse_h = 1.4 + 40 + 30 + len(poem_lines) * 46 * 1.34 + 16 + 26 * 1.2
        verse_top = H - 168 - verse_h

    if poem_lines:
        vy = verse_top
        d.line([(MARGIN, vy), (W - MARGIN, vy)], fill=(70, 60, 48), width=2)
        vy += 40
        d.text((MARGIN, vy), '今 日 诗 句', font=font(SANS, 24), fill=THEME['muted'])
        vy += 30
        pf = font(SERIF, 46)
        for i, ln in enumerate(poem_lines):
            d.text((MARGIN, vy + i * 46 * 1.34), ln, font=pf, fill=THEME['ink'])
        vy += len(poem_lines) * 46 * 1.34 + 16
        d.text((MARGIN, vy), src, font=font(SANS, 26), fill=THEME['muted'])

    # reading note in the room between the label and the verse
    body_top = y + 40
    body_room = (verse_top if poem_lines else H - 150) - 32 - body_top
    body_lines = int(body_room / 39)
    if body_lines >= 2:
        clean = painting['description'].split('\n')[0]
        paragraph(d, clean, MARGIN, body_top, content_w, font(SANS, 26), min(body_lines, 3), 1.5, THEME['muted'])

    # footer
    d.line([(MARGIN, H - 118), (W - MARGIN, H - 118)], fill=(52, 45, 36), width=1)
    d.text((MARGIN, H - 84), '每天一件，慢慢看', font=font(SANS, 24), fill=THEME['muted'])
    seal = (W - MARGIN - 56, H - 96, W - MARGIN, H - 40)
    d.rectangle(seal, fill=THEME['seal'])
    d.text((seal[0] + 14, seal[1] + 8), '画', font=font(SERIF, 26, True), fill=THEME['onAccent'])

    img.save(path, quality=92)
    print('wrote', path)


def main():
    ids = [int(a) for a in sys.argv[1:]] or [0, 318, 235]
    paintings = json.load(open(SEED, encoding='utf-8'))
    poems = {p['pairIndex']: p for p in json.load(open(POEMS, encoding='utf-8'))}
    os.makedirs(OUT, exist_ok=True)
    for pid in ids:
        p = paintings[pid]
        render(p, poems.get(pid), os.path.join(OUT, 'card-%d.jpg' % pid))


if __name__ == '__main__':
    main()
