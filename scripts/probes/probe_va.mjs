// V&A candidate probe: text search, keep records whose objectType looks like a painting.
import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const base = 'https://api.vam.ac.uk/v2/objects/search';
const out = [];

async function search(q, size = 50) {
  const url = `${base}?q=${encodeURIComponent(q)}&page_size=${size}&page=1&images_exist=1`;
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

for (const term of process.argv.slice(2)) {
  try {
    const j = await search(term);
    const recs = j.records || [];
    console.log(`\n== ${term}: total=${j.info?.record_count ?? '?'} shown=${recs.length}`);
    for (const r of recs) {
      const type = r.objectType || '';
      const date = r._primaryDate || '';
      const maker = r._primaryMaker?.name || '';
      const isPainting = /painting|oil|watercolour|watercolor/i.test(type);
      if (!isPainting) continue;
      console.log(`   ${String(r.systemNumber).padEnd(10)} ${date.padEnd(14)} ${maker.slice(0, 24).padEnd(24)} ${type.slice(0, 18).padEnd(18)} ${(r._primaryTitle || r.title || '').slice(0, 44)}`);
      out.push({ id: r.systemNumber, title: r._primaryTitle || r.title, date, maker, type, imageId: r._primaryImageId || '', place: r._primaryPlace || '' });
    }
  } catch (e) { console.log(`\n== ${term} FAILED ${e.message}`); }
}
fs.mkdirSync('C:/Users/Administrator/Downloads/work/check/p1', { recursive: true });
fs.writeFileSync('C:/Users/Administrator/Downloads/work/check/p1/va-candidates.json', JSON.stringify(out, null, 2));
console.log(`\n${out.length} painting-like records`);
