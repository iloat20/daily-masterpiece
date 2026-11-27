import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const FILT = '[has_image:true][public_domain:true]';
const base = 'https://api.smk.dk/api/v1/art/search/';

async function search(term, rows = 120) {
  const url = `${base}?keys=${encodeURIComponent(term)}&filters=${encodeURIComponent(FILT)}&rows=${rows}&offset=0`;
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(40000) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

const out = [];
for (const s of process.argv.slice(2)) {
  try {
    const j = await search(s);
    const items = j.items || [];
    const hits = items.filter((it) => (it.artist || []).join('/').toLowerCase().includes(s.toLowerCase()));
    console.log(`\n== ${s}: found=${j.found} rows=${items.length} by-artist=${hits.length}`);
    for (const it of hits) {
      const t = (it.titles || []).map((x) => x.title).join(' / ');
      const nm = (it.object_names || []).map((o) => o.name).join(',');
      console.log(`   ${it.object_number.padEnd(14)} ${(it.production_date || []).map((d) => d.period).join('/').padEnd(14)} ${nm.slice(0, 20).padEnd(20)} ${t.slice(0, 50)}`);
      out.push({ id: it.object_number, artist: (it.artist || []).join(' / '), title: t, dates: (it.production_date || []).map((d) => d.period).join(' / '), techniques: (it.techniques || []).join(' / '), names: nm, iiif: it.image_iiif_id, thumb: it.image_thumbnail });
    }
  } catch (e) { console.log(`\n== ${s} FAILED ${e.message}`); }
}
fs.mkdirSync('C:/Users/Administrator/Downloads/work/check/p1', { recursive: true });
fs.writeFileSync('C:/Users/Administrator/Downloads/work/check/p1/smk-paintings.json', JSON.stringify(out, null, 2));
console.log(`\n${out.length} rows written`);
