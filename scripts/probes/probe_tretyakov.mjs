// Tretyakov browse dump (187 pages × 50 items). Cached to check/p1 so batches can be
// re-picked without refetching: only id/name/author/size/period/pictureBig are kept.
import fs from 'node:fs';
const UA = 'Mozilla/5.0 daily-masterpiece-dataset/5.0';
const OUT = 'C:/Users/Administrator/Downloads/work/check/p1/tretyakov-all.json';

async function page(n) {
  const url = `https://my.tretyakov.ru/api/v1/gallery/get/?pageNum=${n}`;
  for (let i = 0; i < 2; i++) {
    try {
      const r = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json' }, signal: AbortSignal.timeout(40000) });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const j = await r.json();
      return j?.data?.items || [];
    } catch (e) { if (i) throw e; await new Promise(s => setTimeout(s, 1500)); }
  }
}

const total = Number(process.argv[2] || 187);
const workers = 5;
const out = [];
let next = 1;
async function worker(id) {
  while (next <= total) {
    const n = next++;
    try {
      const items = await page(n);
      for (const it of items) out.push({
        id: it.id, name: it.name, period: it.period || '',
        author: (it.author || []).map(a => a.nameRaw).join(' / '),
        size: it.size ? `${it.size.width}x${it.size.height}` : '',
        big: it.pictureBig || '', thumb: it.pictureThumb || '',
      });
      if (n % 20 === 0) console.log(`… ${n}/${total} pages, ${out.length} items`);
    } catch (e) { console.log(`page ${n} FAILED ${e.message}`); }
  }
}
await Promise.all(Array.from({ length: workers }, (_, i) => worker(i)));
fs.mkdirSync('C:/Users/Administrator/Downloads/work/check/p1', { recursive: true });
fs.writeFileSync(OUT, JSON.stringify(out, null, 1));
console.log(`wrote ${out.length} items -> ${OUT}`);
