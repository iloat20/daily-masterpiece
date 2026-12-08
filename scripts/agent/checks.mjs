#!/usr/bin/env node
/**
 * Static gates that Gradle's lint cannot express: banned patterns, source
 * hygiene, dead public code and the public-API baseline.
 *
 * Everything here is deterministic and offline; CI runs it before Gradle so a
 * cheap failure does not cost a full Android build.
 *
 * Usage:
 *   node scripts/agent/checks.mjs                 # check (default)
 *   node scripts/agent/checks.mjs --update        # rewrite the API baseline
 *   node scripts/agent/checks.mjs --only=dead-code
 */

import { existsSync, readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const MAIN = join(ROOT, 'app/src/main/java')
const TEST = join(ROOT, 'app/src/test/java')
const BASELINE = join(ROOT, 'docs/agent/api-baseline.txt')
const ALLOWLIST = join(ROOT, 'scripts/agent/allowlist/dead-code.txt')
const SKILLS = join(ROOT, 'scripts/agent/skills/manifest.json')

const args = process.argv.slice(2)
const update = args.includes('--update')
const only = args.find((a) => a.startsWith('--only='))?.split('=')[1] ?? null

const BANNED = [
  [/^\s*import\s+/, null],
  [/\bGlobalScope\b/, 'GlobalScope leaks work past the caller'],
  [/\brunBlocking\b/, 'runBlocking blocks the thread it runs on'],
  [/\bSystem\.out\b/, 'use android.util.Log, not stdout'],
  [/\bprintln\s*\(/, 'use android.util.Log, not println'],
  [/\.printStackTrace\s*\(/, 'log with a message, do not dump a stack'],
  [/\bTODO\s*\(/, 'ship the work or file it; TODO in main is dead intent'],
]

function walk(dir, out = []) {
  if (!existsSync(dir)) return out
  for (const entry of readdirSync(dir)) {
    const path = join(dir, entry)
    if (statSync(path).isDirectory()) walk(path, out)
    else if (path.endsWith('.kt')) out.push(path)
  }
  return out
}

const mainFiles = walk(MAIN)
const testFiles = walk(TEST)
const allFiles = [...mainFiles, ...testFiles]
const rel = (path) => relative(ROOT, path).split(sep).join('/')

function textOf(path) {
  return readFileSync(path, 'utf8')
}

function packageOf(path, root) {
  return relative(root, dirname(path)).split(sep).join('.')
}

const findings = []
function report(rule, path, line, message) {
  findings.push({ rule, where: path ? `${rel(path)}:${line}` : rel(ROOT), message })
}

// 1. banned patterns and hygiene -------------------------------------------
if (!only || only === 'patterns') {
  for (const path of allFiles) {
    textOf(path).split('\n').forEach((raw, index) => {
      const line = raw.replace(/\r$/, '')
      // 产品代码不得用 runBlocking/GlobalScope 这类逃生舱；测试里用它们是合理的。
      if (path.startsWith(MAIN)) {
        for (const [pattern, message] of BANNED) {
          if (!message) continue
          if (pattern.test(line)) report('patterns', path, index + 1, message)
        }
      }
      if (line.includes('\t')) report('hygiene', path, index + 1, 'tab in Kotlin source')
      if (/[ ]+$/.test(line)) report('hygiene', path, index + 1, 'trailing whitespace')
    })
  }
}

// 2. package must match the folder -----------------------------------------
if (!only || only === 'layout') {
  for (const path of allFiles) {
    const root = path.startsWith(MAIN) ? MAIN : TEST
    const expected = packageOf(path, root)
    const declared = textOf(path).match(/^package\s+(\S+)/m)?.[1]
    if (declared !== expected) {
      report('layout', path, 1, `package ${declared ?? '(missing)'} should be ${expected}`)
    }
  }
}

// 3. public declarations, dead code and API baseline -----------------------
const DECL = /^(?:public\s+)?(?:abstract\s+|open\s+|sealed\s+|data\s+|enum\s+|annotation\s+)*(class|object|interface|fun|val|var)\s+([A-Za-z_][A-Za-z0-9_]*)/

function publicDeclarations(files) {
  const out = []
  for (const path of files) {
    textOf(path).split('\n').forEach((raw, index) => {
      const line = raw.replace(/\r$/, '')
      if (line.startsWith(' ') || line.startsWith('\t')) return
      if (/^\s*(private|internal|protected)\b/.test(line)) return
      if (line.startsWith('@')) return
      const match = line.match(DECL)
      if (!match) return
      out.push({ path, line: index + 1, kind: match[1], name: match[2] })
    })
  }
  return out
}

const corpus = allFiles.map(textOf).join('\n')
const declarations = publicDeclarations(mainFiles)
const allow = existsSync(ALLOWLIST)
  ? readFileSync(ALLOWLIST, 'utf8').split('\n').map((l) => l.replace(/\r$/, '').trim()).filter((l) => l && !l.startsWith('#'))
  : []

if (!only || only === 'dead-code') {
  for (const decl of declarations) {
    if (decl.kind === 'fun' && decl.name === 'main') continue // entry points, not API
    if (allow.includes(`${rel(decl.path)}:${decl.name}`)) continue
    const hits = corpus.match(new RegExp(`\\b${decl.name}\\b`, 'g'))?.length ?? 0
    if (hits <= 1) report('dead-code', decl.path, decl.line, `${decl.kind} ${decl.name} has no other reader`)
  }
}

const surface = declarations
  .map((d) => `${rel(d.path)}:${d.kind}:${d.name}`)
  .sort()

if (update) {
  writeFileSync(BASELINE, `# Public API surface. Regenerate with: node scripts/agent/checks.mjs --update\n${surface.join('\n')}\n`)
  console.log(`api baseline: ${surface.length} declarations written to ${rel(BASELINE)}`)
} else if (!only || only === 'api') {
  const baseline = existsSync(BASELINE)
    ? readFileSync(BASELINE, 'utf8').split('\n').map((l) => l.replace(/\r$/, '')).filter((l) => l && !l.startsWith('#'))
    : []
  const added = surface.filter((line) => !baseline.includes(line))
  const removed = baseline.filter((line) => !surface.includes(line))
  if (added.length || removed.length) {
    const detail = [
      ...added.map((l) => `+ ${l}`),
      ...removed.map((l) => `- ${l}`),
    ].join('\n')
    report('api', null, 0, `public API changed:\n${detail}\nrun: node scripts/agent/checks.mjs --update`)
  }
}

// 4. skills manifest points at real, runnable files -------------------------
if ((!only || only === 'skills') && existsSync(SKILLS)) {
  const manifest = JSON.parse(readFileSync(SKILLS, 'utf8'))
  for (const skill of manifest.skills ?? []) {
    const entry = join(ROOT, 'scripts/agent', skill.entry)
    if (!existsSync(entry)) report('skills', null, 0, `skill ${skill.name} points at missing ${skill.entry}`)
  }
}

// report -------------------------------------------------------------------
if (findings.length) {
  const grouped = new Map()
  for (const finding of findings) {
    const list = grouped.get(finding.rule) ?? []
    list.push(finding)
    grouped.set(finding.rule, list)
  }
  for (const [rule, list] of grouped) {
    console.error(`\n${rule}: ${list.length}`)
    for (const finding of list.slice(0, 40)) console.error(`  ${finding.where}  ${finding.message}`)
    if (list.length > 40) console.error(`  … ${list.length - 40} more`)
  }
  console.error(`\nagent-checks: ${findings.length} finding(s)`)
  process.exit(1)
}
console.log(`agent-checks: clean (${allFiles.length} Kotlin files, ${declarations.length} public declarations)`)
