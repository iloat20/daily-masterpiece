#!/usr/bin/env node
/**
 * The review layer: turn the diff into the list of gates that must pass.
 *
 * Instead of asking a reviewer (human or agent) to remember the checklist, the
 * changed paths decide it. Every mapping names a command that already exists and
 * already fails for a real reason.
 *
 * Usage:
 *   node scripts/agent/review.mjs            # print the plan
 *   node scripts/agent/review.mjs --run      # run the plan, stop on first failure
 */

import { execFileSync, spawnSync } from 'node:child_process'
import { existsSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const run = process.argv.includes('--run')
const git = resolveGit()

function resolveGit() {
  for (const candidate of ['git', 'C:/Program Files/Git/cmd/git.exe']) {
    const probe = spawnSync(candidate, ['--version'], { cwd: ROOT })
    if (probe.status === 0) return candidate
  }
  console.error('review: git not found')
  process.exit(2)
}

function gitOut(args) {
  return execFileSync(git, args, { cwd: ROOT, encoding: 'utf8' }).trim()
}

const changed = new Set(
  [
    ...gitOut(['diff', '--name-only', 'HEAD']).split('\n'),
    ...gitOut(['ls-files', '--others', '--exclude-standard']).split('\n'),
  ]
    .map((line) => line.trim())
    .filter(Boolean),
)

if (changed.size === 0) {
  console.log('review: no changes against HEAD')
  process.exit(0)
}

const gradlew = process.platform === 'win32' ? '.\\gradlew.bat' : './gradlew'
const GATES = {
  checks: 'node scripts/agent/checks.mjs',
  audit: 'python scripts/agent/audit_agent_text.py',
  tests: `${gradlew} :app:testDebugUnitTest`,
  widget: `${gradlew} :app:testDebugUnitTest --tests "*Widget*"`,
  collections: `${gradlew} :app:testDebugUnitTest --tests "*CollectionDatasetTest" --tests "*BundledCoversTest"`,
  lint: `${gradlew} :app:lintDebug`,
  release: `${gradlew} :app:assembleRelease`,
}

const RULES = [
  { match: /^docs\/agent\/|^AGENT(S)?\.md$/, gates: ['audit', 'tests'] },
  { match: /^scripts\/agent\/|^scripts\/publish_content\.mjs$/, gates: ['checks'] },
  { match: /^app\/src\/main\/java\/.*widget\//, gates: ['checks', 'widget'] },
  { match: /^app\/src\/main\/java\/com\/dailymasterpiece\/app\/domain\//, gates: ['checks', 'tests'] },
  { match: /^app\/src\/main\/java\//, gates: ['checks', 'tests', 'lint'] },
  { match: /^app\/src\/test\//, gates: ['checks', 'tests'] },
  { match: /^app\/src\/main\/assets\//, gates: ['collections', 'tests'] },
  { match: /^app\/build\.gradle\.kts$|^gradle\//, gates: ['tests', 'lint', 'release'] },
  { match: /^releases\//, gates: ['release'] },
]

const required = []
for (const path of [...changed].sort()) {
  for (const rule of RULES) {
    if (rule.match.test(path)) {
      for (const gate of rule.gates) if (!required.includes(gate)) required.push(gate)
    }
  }
}
// 整包单测已经覆盖了子集，别让同一条命令跑两遍。
for (const subset of ['widget', 'collections']) {
  if (required.includes('tests') && required.includes(subset)) {
    required.splice(required.indexOf(subset), 1)
  }
}
if (required.length === 0) required.push('checks')

console.log(`review: ${changed.size} changed file(s)`)
for (const path of [...changed].sort().slice(0, 40)) console.log(`  ${path}`)
console.log(`\ngates: ${required.join(', ')}`)
for (const gate of required) console.log(`  ${GATES[gate]}`)

if (!run) process.exit(0)

for (const gate of required) {
  const command = GATES[gate]
  console.log(`\n▶ ${command}`)
  const result = spawnSync(command, { cwd: ROOT, stdio: 'inherit', shell: true })
  if (result.status !== 0) {
    console.error(`\nreview: ${gate} failed — fix it before claiming done`)
    process.exit(result.status ?? 1)
  }
}
console.log('\nreview: every gate passed')
