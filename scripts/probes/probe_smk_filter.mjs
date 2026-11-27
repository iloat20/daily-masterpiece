import fs from 'node:fs';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/5.0)';
const base = 'https://api.smk.dk/api/v1/art/search/';
async function t(name, qs) {
  try {
    const r = await fetch(base + qs, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(25000) });
    const txt = await r.text();
    let j = null; try { j = JSON.parse(txt); } catch {}
    console.log(`\n== ${name} → HTTP ${r.status} ${j ? 'found=' + j.found + ' rows=' + (j.items||[]).length : txt.slice(0,120)}`);
    if (j?.items) for (const it of j.items.slice(0, 4)) console.log(`   ${it.object_number} | ${(it.artist||[]).join('/')} | ${(it.titles||[]).map(x=>x.title).join('/')} | ${it.image_iiif_id ? 'iiif' : 'no-iiif'}`);
  } catch (e) { console.log(`\n== ${name} ERR ${e.message}`); }
}
await t('keys star + has_image', '?keys=*&filters=%5Bhas_image%3Atrue%5D&rows=5');
await t('keys star + has_image + pd', '?keys=*&filters=%5Bhas_image%3Atrue%5D%5Bpublic_domain%3Atrue%5D&rows=5');
await t('artist facet', '?filters=%5Bartist%3AMartinus%20R%C3%B8rbye%5D&rows=5');
await t('artist facet 2', '?keys=*&filters=%5Bartist%3A%22Martinus%20R%C3%B8rbye%22%5D&rows=5');
await t('object_names facet', '?keys=*&filters=%5Bobject_names%3Amaleri%5D&rows=5');
await t('object_names facet 2', '?keys=*&filters=%5Bobject_names%3A%22maleri%22%5D&rows=5');
