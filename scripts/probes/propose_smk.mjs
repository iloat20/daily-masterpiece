// Probe one museum for replacement candidates. Dumps metadata + downloads a preview.
import fs from 'node:fs';
import path from 'node:path';

const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const OUT = path.resolve('C:/Users/Administrator/Downloads/work/check/p1');

async function getJson(url) {
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url}`);
  return r.json();
}

async function download(url, file) {
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(60000) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url}`);
  const buf = Buffer.from(await r.arrayBuffer());
  if (!(buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff)) throw new Error('not JPEG');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, buf);
  return buf.length;
}

// ---- SMK -------------------------------------------------------------------
async function smk(artist, want) {
  const q = `https://api.smk.dk/api/v1/art/search/?keys=${encodeURIComponent(artist)}&filters=${encodeURIComponent('[has_image:true][public_domain:true]')}&rows=${want}&offset=0`;
  const j = await getJson(q);
  return (j.items || []).map((it) => ({
    src: 'smk',
    id: it.object_number,
    title: (it.titles || []).map((t) => t.title).join(' / '),
    artist: (it.artist || []).join(' / '),
    dates: (it.production_date || []).map((d) => d.period).join(' / '),
    materials: (it.techniques || []).join(' / '),
    names: (it.object_names || []).map((o) => o.name).join(' / '),
    iiif: it.image_iiif_id,
    thumb: it.image_thumbnail,
  })).filter((c) => c.iiif);
}

const JOBS = [
  ['smk', 'Rørbye', 8],
  ['smk', 'Bendz', 6],
  ['smk', 'Lundbye', 6],
  ['smk', 'Skovgaard', 6],
  ['smk', 'Zahrtmann', 6],
  ['smk', 'Anna Ancher', 6],
  ['smk', 'Bache', 6],
  ['smk', 'Dalsgaard', 6],
];

const all = [];
for (const [kind, term, want] of JOBS) {
  try {
    const list = await smk(term, want);
    console.log(`\n== ${term} → ${list.length}`);
    for (const c of list) console.log(`  ${c.id.padEnd(10)} ${c.dates.padEnd(14)} ${c.artist.slice(0, 34).padEnd(34)} ${c.title.slice(0, 52)}`);
    all.push(...list);
  } catch (e) {
    console.log(`\n== ${term} FAILED: ${e.message}`);
  }
}

fs.mkdirSync(OUT, { recursive: true });
fs.writeFileSync(path.join(OUT, 'smk-candidates.json'), JSON.stringify(all, null, 2));
console.log(`\n${all.length} candidates written`);
