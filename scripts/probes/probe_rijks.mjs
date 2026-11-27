// Rijks Linked Art probe: per-creator painting list -> object detail (compact fields).
//   node scripts/probes/probe_rijks.mjs Rembrandt Vermeer Hals ...
// Search supports ?type=painting&creator=<surname>; ?q is 400, so creator is the only
// usable filter. The IIIF link sits three hops away (HumanMadeObject.shows -> VisualItem
// -> digitally_shown_by -> DigitalObject.access_point), so the probe resolves it here
// and caches everything to check/p1/rijks-candidates.json.
import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const OUT = 'C:/Users/Administrator/Downloads/work/check/p1/rijks-candidates.json';

const get = async (url) => {
  const r = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json' }, signal: AbortSignal.timeout(45000) });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url}`);
  return r.json();
};

const EN = 'http://vocab.getty.edu/aat/300388277';
const names = (x) => (x?.identified_by || []).filter((n) => n.type === 'Name');
const titleOf = (d) => {
  const all = names(d);
  const en = all.find((n) => (n.language || []).some((l) => l.id === EN));
  return (en || all[0])?.content || '';
};
const notation = (n) => (n?.notation || []).map((x) => x['@value'] || x.value || '').filter(Boolean);

async function compact(d) {
  const maker = (d.produced_by?.part || [])
    .flatMap((p) => p.carried_out_by || [])
    .flatMap((m) => notation(m))
    .join(' / ');
  const dates = (d.produced_by?.part || [])
    .flatMap((p) => p.timespan?.identified_by || [])
    .map((n) => n.content)
    .filter(Boolean)
    .join(' / ');
  const accession = (d.identified_by || [])
    .filter((n) => n.type === 'Identifier')
    .map((n) => n.content || '')
    .find((c) => /^(SK|BK|NG|AK)-/.test(c)) || '';
  const dim = (d.dimension || []).map((x) => `${x.value} ${x.unit?.id?.split('/').pop() || ''}`.trim()).join('; ');
  const heightDim = (d.dimension || []).find((x) => /300055644/.test(JSON.stringify(x.classified_as || [])));
  const widthDim = (d.dimension || []).find((x) => /300055647/.test(JSON.stringify(x.classified_as || [])));
  const h = heightDim?.value || '';
  const w = widthDim?.value || '';

  let iiif = '';
  const vis = d.shows?.[0]?.id;
  if (vis) {
    const v = await get(vis);
    const dig = v.digitally_shown_by?.[0]?.id;
    if (dig) {
      const o = await get(dig);
      iiif = (o.access_point || [])[0]?.id || '';
    }
  }
  return { id: d.id.split('/').pop(), title: titleOf(d), maker, dates, accession, iiif, dim, h, w };
}

const creators = process.argv.slice(2);
const out = [];

for (const c of creators) {
  try {
    const list = await get(`https://data.rijksmuseum.nl/search/collection?type=painting&creator=${encodeURIComponent(c)}`);
    const items = list.orderedItems || [];
    console.log(`\n== ${c}: ${list.partOf?.totalItems ?? items.length}`);
    for (const it of items) {
      try {
        const x = await compact(await get(it.id));
        if (!x.iiif) { console.log(`  no image ${x.accession} ${x.title.slice(0, 40)}`); continue; }
        console.log(`  ${x.accession.padEnd(12)} ${x.dates.padEnd(16)} ${x.title.slice(0, 44).padEnd(44)} ${x.iiif}`);
        out.push({ creator: c, ...x });
      } catch (e) { console.log(`  detail FAIL ${it.id} ${e.message}`); }
    }
  } catch (e) { console.log(`== ${c} FAILED ${e.message}`); }
}
const prev = fs.existsSync(OUT) ? JSON.parse(fs.readFileSync(OUT, 'utf8')) : [];
const merged = [...prev.filter((p) => !out.some((o) => o.id === p.id)), ...out];
fs.writeFileSync(OUT, JSON.stringify(merged, null, 1));
console.log(`\nwrote ${out.length} -> ${OUT}`);
