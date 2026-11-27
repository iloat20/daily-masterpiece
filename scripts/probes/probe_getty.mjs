import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const base = 'https://www.getty.edu/art/collection/api/search';

async function search(q, size = 20) {
  const url = `${base}?q=${encodeURIComponent(q)}&size=${size}`;
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

const out = [];
for (const term of process.argv.slice(2)) {
  try {
    const j = await search(term);
    const rows = j.data || [];
    console.log(`\n== ${term}: ${rows.length} hits`);
    for (const d of rows) {
      const artists = (d.producers || []).map((p) => p.primary_name).join(' / ');
      const dates = (d.producers || []).map((p) => p.display_date).filter(Boolean).join(' / ');
      const hasMan = d.manifest?.url ? 'M' : '-';
      console.log(`   ${hasMan} ${(d.object_number || d.accession_number || '').slice(0, 12).padEnd(12)} ${artists.slice(0, 22).padEnd(22)} ${String(dates).slice(0, 16).padEnd(16)} ${(d.primary_name || '').slice(0, 46)}`);
      out.push({ q: term, objectNumber: d.object_number, accession: d.accession_number, title: d.primary_name, artists, dates, manifest: d.manifest?.url || '', medium: d.medium || '' });
    }
  } catch (e) { console.log(`\n== ${term} FAILED ${e.message}`); }
}
fs.mkdirSync('C:/Users/Administrator/Downloads/work/check/p1', { recursive: true });
fs.writeFileSync('C:/Users/Administrator/Downloads/work/check/p1/getty-candidates.json', JSON.stringify(out, null, 2));
console.log(`\n${out.length} rows`);
