#!/usr/bin/env node
/**
 * Declarative source rewriter. Every rule is a pure (text) => text transform and
 * must be idempotent: running it twice changes nothing. Rules are added only when
 * there is a migration to perform, never as a demo.
 *
 * Kotlin files here may be CRLF or LF; each rule keeps whichever the file already
 * used, so a formatting pass never turns into a whole-file diff.
 *
 * Usage:
 *   node scripts/agent/codemod.mjs             # dry run, exits 1 if anything would change
 *   node scripts/agent/codemod.mjs --write     # apply
 *   node scripts/agent/codemod.mjs --only=final-newline
 */

import { readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const write = process.argv.includes('--write')
const only = process.argv.find((a) => a.startsWith('--only='))?.split('=')[1] ?? null

function walk(dir, out = []) {
  for (const entry of readdirSync(dir)) {
    const path = join(dir, entry)
    if (statSync(path).isDirectory()) walk(path, out)
    else if (path.endsWith('.kt')) out.push(path)
  }
  return out
}

const files = [join(ROOT, 'app/src/main/java'), join(ROOT, 'app/src/test/java')].flatMap((d) => walk(d))

/** Split into lines, keeping the file's own line ending. */
function lines(text) {
  const eol = text.includes('\r\n') ? '\r\n' : '\n'
  const parts = text.split(/\r?\n/)
  if (parts.length && parts[parts.length - 1] === '') parts.pop()
  return { eol, parts }
}

const RULES = {
  'trim-trailing-whitespace': (text) => {
    const { eol, parts } = lines(text)
    return parts.map((line) => line.replace(/[ \t]+$/, '')).join(eol) + eol
  },
  'tabs-to-spaces': (text) => {
    const { eol, parts } = lines(text)
    return parts.map((line) => line.replace(/\t/g, '    ')).join(eol) + eol
  },
  'final-newline': (text) => {
    const { eol, parts } = lines(text)
    return parts.join(eol) + eol
  },
}

let changed = 0
for (const path of files) {
  const before = readFileSync(path, 'utf8')
  let after = before
  for (const [name, rule] of Object.entries(RULES)) {
    if (only && only !== name) continue
    after = rule(after)
  }
  if (after !== before) {
    changed++
    console.log(`${write ? 'rewrite' : 'would rewrite'} ${relative(ROOT, path).split(sep).join('/')}`)
    if (write) writeFileSync(path, after)
  }
}
console.log(write ? `codemod: ${changed} file(s) rewritten` : `codemod: ${changed} file(s) need rewriting`)
process.exit(write || changed === 0 ? 0 : 1)
