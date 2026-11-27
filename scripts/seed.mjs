// One entry point for the seed pipeline. Wraps the existing scripts instead of
// re-implementing them, so there is exactly one implementation of each step:
//
//   node scripts/seed.mjs build      [--dry-run] [--report]   rebuild from canon
//   node scripts/seed.mjs verify     [--fast|--full]          dataset + sources + tests
//   node scripts/seed.mjs rebalance  [--dry-run] [--report]   legacy SMK rebalance
//   node scripts/seed.mjs add <batch> [--dry-run] [--report]  apply a swap batch
//   node scripts/seed.mjs batches                             list swap batches
//   node scripts/seed.mjs new <batch>                         scaffold a batch + list slots
import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SEED = path.join(ROOT, 'app/src/main/assets/seed_paintings.json');
const SWAP_DIR = path.join(ROOT, 'scripts/swaps');

const run = (script, args) => {
  const r = spawnSync(process.execPath, [path.join(ROOT, 'scripts', script), ...args], { cwd: ROOT, stdio: 'inherit' });
  process.exit(r.status ?? 1);
};

const argv = process.argv.slice(2);
const cmd = argv[0];
const rest = argv.slice(1);
const flags = (allowed) => rest.filter((a) => allowed.includes(a));

const USAGE = `usage: node scripts/seed.mjs <command>

  build      [--dry-run] [--report]      rebuild 365 from scripts/seed_canon.mjs
  verify     [--fast|--full]             data invariants (+ sources, + unit tests)
  rebalance  [--dry-run] [--report]      the 2.10 SMK rebalance (kept for history)
  add <batch> [--dry-run] [--report]     apply scripts/swaps/<batch>.mjs
  batches                                list batches and their swap counts
  new <batch>                            scaffold <batch>.mjs, print retire-able slots

Dataset rule: 365 stays 365. Never append — swap a redundant slot instead.`;

if (!cmd || cmd === '-h' || cmd === '--help') {
  console.log(USAGE);
  process.exit(cmd ? 0 : 1);
}

if (cmd === 'build') run('build_curated_seed.mjs', flags(['--dry-run', '--report']));
if (cmd === 'rebalance') run('rebalance_seed.mjs', flags(['--dry-run', '--report']));

if (cmd === 'verify') {
  if (rest.includes('--fast')) run('verify_all.mjs', ['--fast']);
  if (rest.includes('--full')) run('verify_all.mjs', []);
  run('verify_seed.mjs', []);
}

if (cmd === 'batches') {
  const files = fs.existsSync(SWAP_DIR) ? fs.readdirSync(SWAP_DIR).filter((f) => f.endsWith('.mjs')) : [];
  if (!files.length) { console.log('no batches yet'); process.exit(0); }
  for (const f of files) {
    const src = fs.readFileSync(path.join(SWAP_DIR, f), 'utf8');
    const n = (src.match(/^\s{2}\{ id:/gm) || []).length;
    console.log(`  ${f.replace(/\.mjs$/, '').padEnd(16)} ${String(n).padStart(2)} swaps`);
  }
  process.exit(0);
}

if (cmd === 'add') {
  const batch = rest.find((a) => !a.startsWith('--'));
  if (!batch) { console.error('add needs a batch name: node scripts/seed.mjs add p1-va'); process.exit(1); }
  if (!fs.existsSync(path.join(SWAP_DIR, `${batch}.mjs`))) {
    console.error(`no scripts/swaps/${batch}.mjs — scaffold one with: node scripts/seed.mjs new ${batch}`);
    process.exit(1);
  }
  run('apply_swaps.mjs', ['--batch', batch, ...flags(['--dry-run', '--report'])]);
}

if (cmd === 'new') {
  const batch = rest.find((a) => !a.startsWith('--'));
  if (!batch) { console.error('new needs a batch name'); process.exit(1); }
  const target = path.join(SWAP_DIR, `${batch}.mjs`);
  if (fs.existsSync(target)) { console.error(`${target} already exists; edit it instead`); process.exit(1); }
  fs.mkdirSync(SWAP_DIR, { recursive: true });

  const seed = JSON.parse(fs.readFileSync(SEED, 'utf8'));
  const byArtist = new Map();
  for (const p of seed) byArtist.set(p.artist, (byArtist.get(p.artist) || 0) + 1);
  // A slot is safe to retire when the painter still appears somewhere else.
  const slots = seed.filter((p) => p.museum === '华盛顿国家美术馆' && byArtist.get(p.artist) > 1);
  slots.sort((a, b) => byArtist.get(b.artist) - byArtist.get(a.artist) || a.id - b.id);

  const header = `// ${batch} — fill SWAPS with incoming works, one per retired slot.
// Each retiring slot must leave its painter with at least one work in the year.
// Verify first: node scripts/seed.mjs add ${batch} --dry-run --report

export const SWAPS = [
  // { id: 123, o: { title: '', titleEn: '', artist: '', artistEn: '', year: '',
  //   medium: '布面油画', size: '', museum: '', department: '绘画部', accession: '',
  //   category: '油画', commonsUrl: '', imageWidth: 0, imageHeight: 0, imageBytes: 0,
  //   movement: '', movementNote: '', description: '' } },
];
`;
  fs.writeFileSync(target, header);
  console.log(`scaffolded ${path.relative(ROOT, target)}`);
  console.log(`\nretire-able NGA slots (painter survives elsewhere): ${slots.length}`);
  for (const s of slots.slice(0, 25)) {
    console.log(`  ${String(s.id).padEnd(4)} ${s.artist}《${s.title}》  (painter has ${byArtist.get(s.artist)} works)`);
  }
  if (slots.length > 25) console.log(`  … ${slots.length - 25} more`);
  process.exit(0);
}

console.error(`unknown command: ${cmd}\n`);
console.log(USAGE);
process.exit(1);
