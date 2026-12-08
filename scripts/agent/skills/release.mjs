#!/usr/bin/env node
/**
 * Release provenance. A tag says which commit; this says which commit, which
 * versionCode, which toolchain, and which APK bytes were actually shipped —
 * enough to rebuild and compare without trusting a release note.
 *
 * Writes releases/build-info/v<version>.json. Run after assembleRelease.
 *
 * Usage: node scripts/agent/skills/release.mjs
 */

import { createHash } from 'node:crypto'
import { execFileSync, spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '../../..')
const GRADLE = join(ROOT, 'app/build.gradle.kts')
const WRAPPER = join(ROOT, 'gradle/wrapper/gradle-wrapper.properties')
const APK = join(ROOT, 'app/build/outputs/apk/release/app-arm64-v8a-release.apk')

function git() {
  for (const candidate of ['git', 'C:/Program Files/Git/cmd/git.exe']) {
    if (spawnSync(candidate, ['--version'], { cwd: ROOT }).status === 0) return candidate
  }
  throw new Error('git not found')
}

function sha256(path) {
  return createHash('sha256').update(readFileSync(path)).digest('hex')
}

const gradle = readFileSync(GRADLE, 'utf8')
const versionName = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1]
const versionCode = gradle.match(/versionCode\s*=\s*(\d+)/)?.[1]
if (!versionName || !versionCode) throw new Error('cannot read version from app/build.gradle.kts')

if (!existsSync(APK)) {
  console.error(`release: ${APK} is missing — run :app:assembleRelease first`)
  process.exit(1)
}

const gradleVersion = readFileSync(WRAPPER, 'utf8').match(/gradle-([\d.]+)-bin\.zip/)?.[1] ?? 'unknown'
const commit = execFileSync(git(), ['rev-parse', 'HEAD'], { cwd: ROOT, encoding: 'utf8' }).trim()
const dirty = execFileSync(git(), ['status', '--porcelain'], { cwd: ROOT, encoding: 'utf8' }).trim().length > 0

const record = {
  versionName,
  versionCode: Number(versionCode),
  commit,
  dirty,
  apk: {
    name: 'app-arm64-v8a-release.apk',
    bytes: readFileSync(APK).length,
    sha256: sha256(APK),
  },
  toolchain: {
    gradle: gradleVersion,
    jdk: process.env.JAVA_HOME ? 'JAVA_HOME set' : 'ambient',
    node: process.version,
  },
}

const dir = join(ROOT, 'releases/build-info')
mkdirSync(dir, { recursive: true })
const target = join(dir, `v${versionName}.json`)
writeFileSync(target, JSON.stringify(record, null, 2) + '\n')
console.log(`release: wrote ${target.replace(ROOT, '').replace(/\\/g, '/')}`)
console.log(`  ${versionName} (${versionCode}) ${record.apk.sha256.slice(0, 16)}…`)
if (dirty) console.warn('release: working tree was dirty — provenance may not match the tag')
