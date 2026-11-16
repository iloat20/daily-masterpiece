/**
 * Measure the Tretyakov photographs the year actually needs.
 *
 * cdn.tretyakov.ru throttles a client that asks for hundreds of images, and a
 * full build of 365 works trips it every time. So the sizes are measured once,
 * here, a few images at a time, and kept in scripts/tretyakov_dims.json; the
 * builder then trusts that file instead of re-asking the CDN.
 *
 * Usage: node scripts/fetch_tretyakov_dims.mjs
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { MOVEMENTS } from './seed_canon.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const DIMS = path.join(ROOT, 'scripts/tretyakov_dims.json');
const indexPath = path.join(ROOT, 'scripts/tretyakov_index.json');
const UA = 'Mozilla/5.0 (compatible; daily-masterpiece/3.0)';

const index = JSON.parse(fs.readFileSync(indexPath, 'utf8'));
const dims = fs.existsSync(DIMS) ? JSON.parse(fs.readFileSync(DIMS, 'utf8')) : {};

const fold = (s) => (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const hits = (creator, artist) => {
  const c = fold(creator);
  const a = fold(artist);
  if (c && a && c.includes(a)) return true;
  const tokens = a.split(/\s+/).filter((t) => t.length > 2);
  return tokens.length ? c.includes(tokens[tokens.length - 1]) : false;
};

function jpegSize(buf) {
  if (buf.length < 4 || buf[0] !== 0xff || buf[1] !== 0xd8) return null;
  let i = 2;
  while (i < buf.length) {
    if (buf[i] !== 0xff) { i += 1; continue; }
    const m = buf[i + 1];
    const len = buf.readUInt16BE(i + 2);
    if (m >= 0xc0 && m <= 0xcf && m !== 0xc4 && m !== 0xc8 && m !== 0xcc) {
      return { height: buf.readUInt16BE(i + 5), width: buf.readUInt16BE(i + 7) };
    }
    i += 2 + len;
  }
  return null;
}

const wanted = [];
for (const m of MOVEMENTS) {
  for (const row of m.entries) {
    const [artist, , hint = '', src = ''] = row;
    if (src !== 'tre') continue;
    const rows = index.filter((x) => hits(x.author, artist) && (!hint || fold(x.name).includes(fold(hint))));
    if (!rows.length) { console.log('NOTFOUND', artist, hint); continue; }
    wanted.push({ id: String(rows[0].id), url: rows[0].pictureBig || rows[0].picture });
  }
}
console.log(`wanted ${wanted.length} photographs`);

let added = 0;
for (const w of wanted) {
    if (dims[w.id] && dims[w.id].url === w.url) continue;
    let out = null;
    for (let attempt = 0; attempt < 3 && !out; attempt += 1) {
      try {
        const r = await fetch(w.url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(20000) });
        if (r.ok) {
          const buf = Buffer.from(await r.arrayBuffer());
          const size = jpegSize(buf);
          if (size) out = { url: w.url, width: size.width, height: size.height, bytes: buf.length };
        }
      } catch { /* throttled; try again */ }
      if (!out) await new Promise((r) => setTimeout(r, 1500));
    }
    if (out) { dims[w.id] = out; added += 1; console.log('OK  ', w.id, out.width, 'x', out.height); }
    else console.log('FAIL', w.id, w.url.slice(-28));
    await new Promise((r) => setTimeout(r, 1200));
}

fs.writeFileSync(DIMS, `${JSON.stringify(dims, null, 1)}\n`, 'utf8');
console.log(`added ${added}; cached ${Object.keys(dims).length}`);
