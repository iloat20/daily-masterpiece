import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const base = 'https://www.getty.edu/art/collection/api/search';
const OUT = 'C:/Users/Administrator/Downloads/work/check/p1/getty';

async function j(url) {
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(45000) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url}`);
  return r.json();
}

// find by object number through a search on the artwork's own title
async function findByTitle(title) {
  const res = await j(`${base}?q=${encodeURIComponent(title)}&size=20`);
  const hit = (res.data || []).find((d) => (d.primary_name || '').toLowerCase().startsWith(title.toLowerCase().slice(0, 18)));
  return hit || (res.data || [])[0];
}

const targets = process.argv.slice(2); // objectNumber=title pairs
const out = [];
for (const spec of targets) {
  const [num, ...rest] = spec.split('=');
  const title = rest.join('=');
  try {
    const rec = await findByTitle(title);
    if (!rec) throw new Error('no record');
    const manifestUrl = rec.manifest?.url;
    if (!manifestUrl) throw new Error('no manifest');
    const man = await j(manifestUrl);
    const flat = JSON.stringify(man);
    const m = flat.match(/media\.getty\.edu\/iiif\/image\/([0-9a-fA-F-]{8,})/);
    if (!m) throw new Error('no iiif id in manifest');
    const iiif = `https://media.getty.edu/iiif/image/${m[1]}`;
    const info = await j(`${iiif}/info.json`);
    const row = {
      objectNumber: rec.object_number, accession: rec.accession_number, title: rec.primary_name,
      artist: (rec.producers || []).map((p) => p.primary_name).join(' / '),
      dates: (rec.producers || []).map((p) => p.display_date).filter(Boolean).join(' / '),
      medium: rec.medium || '', iiif, w: info.width, h: info.height, manifest: manifestUrl,
    };
    out.push(row);
    console.log(`ok ${row.objectNumber} | ${row.artist} | ${row.dates} | ${row.title} | ${row.w}x${row.h} | ${row.medium}`);
    fs.mkdirSync(OUT, { recursive: true });
    const img = await fetch(`${iiif}/full/!640,640/0/default.jpg`, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(45000) });
    const buf = Buffer.from(await img.arrayBuffer());
    fs.writeFileSync(`${OUT}/${row.objectNumber.replace(/[^0-9A-Za-z.]/g, '_')}.jpg`, buf);
  } catch (e) {
    console.log(`FAIL ${spec}: ${e.message}`);
  }
}
fs.writeFileSync(`${OUT}/resolved.json`, JSON.stringify(out, null, 2));
