// Discover + verify candidate paintings against Met (v1.1) and Wikimedia Commons.
// Prints one line per candidate with resolved metadata, Commons original url, dimensions, size, HTTP status, and a PASS/FAIL verdict.
// Usage: node scripts/discover.mjs
const MET = 'https://collectionapi.metmuseum.org/public/collection/v1';
const MET_SEARCH = 'https://collectionapi.metmuseum.org/public/collection/v1.1/search';
const COM_API = 'https://commons.wikimedia.org/w/api.php';
const UA = 'Mozilla/5.0 (daily-masterpiece-dataset/1.0)';

// candidates: [metSearchQuery, hintArtistEn]
const CANDIDATES = [
  ['Starry Night Over the Rhone Van Gogh', 'Vincent van Gogh'],
  ['The Bedroom Van Gogh Arles', 'Vincent van Gogh'],
  ['Self-Portrait Van Gogh', 'Vincent van Gogh'],
  ['The Pipes Magritte', 'René Magritte'],
  ['In the Boat at Giverny Monet', 'Claude Monet'],
  ['Waterloo Bridge Monet', 'Claude Monet'],
  ['Rouen Cathedral Monet', 'Claude Monet'],
  ['The Basin at Argenteuil Monet', 'Claude Monet'],
  ['Landscape with Olive Trees Cezanne', 'Paul Cézanne'],
  ['Still Life with Apples Cezanne', 'Paul Cézanne'],
  ['The Card Players Cezanne', 'Paul Cézanne'],
  ['A Sunday on La Grande Jatte Seurat', 'Georges Seurat'],
  ['Woman with a Parasol Monet', 'Claude Monet'],
  ['Olympia Manet', 'Édouard Manet'],
  ['The Fencer Cezanne', 'Paul Cézanne'],
  ['Portrait of Madame Cezanne', 'Paul Cézanne'],
  ['Madame Cezanne', 'Paul Cézanne'],
  ['Under the Wave off Kanagawa Hokusai', 'Katsushika Hokusai'],
  ['Fine Wind Clear Morning Hokusai', 'Katsushika Hokusai'],
  ['Bamboo and Rocks Wu Zhen', 'Wu Zhen'],
  ['Night-Shining White', 'Han Gan'],
  ['The River Feuds Ma Yuan', 'Ma Yuan'],
  ['Fisherman Tsai Chin', 'Tsai Chin'],
  ['Splashing Water Ni Yuan Lu', 'Ni Yuanlu'],
  ['Autumn Colors Shen Chou', 'Shen Zhou'],
  ['The Grand Canal Yu Ming', 'Yu Ming'],
];

async function j(url, opts = {}) {
  const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000), ...opts });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url.slice(0, 80)}`);
  return r.json();
}

async function metObject(q) {
  const s = await j(`${MET_SEARCH}?hasImages=true&q=${encodeURIComponent(q)}`);
  const ids = s.objectIDs || [];
  for (const id of ids.slice(0, 5)) {
    try {
      const o = await j(`${MET}/objects/${id}`);
      if (o.isPublicDomain && o.primaryImage && /painting|print|drawing|scroll/i.test(o.medium || '') ) return o;
    } catch (e) { /* skip */ }
  }
  return null;
}

async function commonsOriginal(title, artist) {
  const s = await j(`${COM_API}?action=query&list=search&srnamespace=6&srlimit=5&format=json&srsearch=${encodeURIComponent(title + ' ' + artist)}`);
  const hits = (s.query && s.query.search) || [];
  for (const h of hits) {
    const t = h.title;
    const info = await j(`${COM_API}?action=query&titles=${encodeURIComponent(t)}&prop=imageinfo&iiprop=size|url|mime&format=json`);
    const pages = info.query.pages;
    const p = Object.values(pages)[0];
    const ii = p.imageinfo && p.imageinfo[0];
    if (ii && ii.mime === 'image/jpeg' && ii.width >= 2000 && ii.height >= 1500) return ii;
  }
  return null;
}

async function head(url) {
  try { const r = await fetch(url, { method: 'HEAD', headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30000) }); return r.status; }
  catch (e) { return 'ERR'; }
}

(async () => {
  for (const [q, artist] of CANDIDATES) {
    let line = q.padEnd(38);
    try {
      const o = await metObject(q);
      if (!o) { console.log(line, 'MET: none publicDomain'); continue; }
      const co = await commonsOriginal(o.title, artist);
      if (!co) { console.log(line, `MET#${o.objectID} "${o.title}" — COMMONS: no high-res match`); continue; }
      const st = await head(co.url);
      console.log(line, `MET#${o.objectID} "${o.title}" | ${o.artistDisplayName} | ${o.objectDate} | ${o.medium} | ${o.department} | acc ${o.accessionNumber} || COMMONS ${co.width}x${co.height} ${(co.size/1048576).toFixed(1)}MB http${st} ${st===200?'PASS':'FAIL'} :: ${co.url}`);
    } catch (e) {
      console.log(line, 'ERR', e.message);
    }
  }
})();
