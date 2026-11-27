// Shared Yale Lux / IIIF parsing helpers for the offline seed builders.
//
// Why this file exists: a Yale IIIF manifest carries two different rights
// shapes. The top-level `metadata` array holds "Copyright Statement: Public
// Domain", while "Image Use Rights" (the statement that actually licenses the
// pixels) lives one level down on the canvas image —
// items[].images[].metadata. Looking only at the top level silently rejects
// every work, which is what made the October Turner hang fall back to
// Cleveland even on machines whose node fetch reached Lux just fine.

export const YALE_SERVICE_RE =
  /https:\/\/images\.collections\.yale\.edu\/iiif\/2\/[a-z0-9:.-]+/;
export const YALE_OPEN_RE = /No Copyright|CC0|Public Domain/i;

/**
 * Find the "Image Use Rights" value anywhere in a manifest, or accept a
 * top-level CC0 / Public Domain Mark rights URI when the label is missing.
 * Returns '' when nothing open can be established, so callers stay strict.
 */
export function yaleStatement(man) {
  let statement = '';
  const walk = (v) => {
    if (!v || typeof v !== 'object' || statement) return;
    if (Array.isArray(v)) {
      for (const x of v) walk(x);
      return;
    }
    const label = v.label?.en;
    if (Array.isArray(label) && label.join(' ').toLowerCase().includes('image use rights')) {
      const value = v.value?.en;
      if (Array.isArray(value)) statement = value.join(' ');
      return;
    }
    for (const key of Object.keys(v)) walk(v[key]);
  };
  walk(man);
  if (statement) return statement;
  const uri = typeof man.rights === 'string' ? man.rights : '';
  return /creativecommons\.org\/publicdomain\/(zero|mark)/i.test(uri) ? 'CC0' : '';
}
