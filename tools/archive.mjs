import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

// 仅归档 Git 已跟踪的文件名、变更状态和提交信息。不收集环境、文件正文或账号信息。
process.chdir(fileURLToPath(new URL('..', import.meta.url)))
const git = (...args) => execFileSync('git', args, { encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 }).trimEnd()
const head = git('rev-parse', 'HEAD')
const prior = git('describe', '--tags', '--abbrev=0', '--match', 'v[0-9]*', 'HEAD^')
const before = process.env.CHANGE_BASE || ''
const base = /^[a-f0-9]{40}$/.test(before) && !/^0+$/.test(before) ? before : prior
const version = JSON.parse(readFileSync('web/package.json', 'utf8')).version
const migrations = 'backend/leen-app/src/main/resources/db/migration'
const changes = git('-c', 'core.quotePath=false', 'diff', '--name-status', '--no-renames', base, head, '--').split('\n').filter(Boolean)
const commits = git('log', '--reverse', '--format=%H %as %s', `${base}..${head}`).split('\n').filter(Boolean)
const archive = { version, head, base, prior, commits, changes, migrations: readdirSync(migrations).filter(f => f.endsWith('.sql')).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })) }
mkdirSync('target', { recursive: true })
writeFileSync('target/change-record.json', JSON.stringify(archive, null, 2) + '\n')
console.log(`Recorded ${commits.length} commits, ${changes.length} files, ${archive.migrations.length} migrations`)
assert.ok(readFileSync('CHANGELOG.md', 'utf8').includes(`v${version}`), '缺少当前版本记录')
if (changes.some(line => /\t(?:backend\/|web\/|tools\/|\.github\/|pom.xml|compose[^/]*\.yaml|Dockerfile|demo.ps1)/.test(line))) {
  assert.ok(changes.some(line => line.endsWith('\tCHANGELOG.md')), '本批次修改了代码或配置，请同步更新 CHANGELOG.md')
}
assert.equal(git('diff', '--no-renames', '--diff-filter=MD', '--name-only', prior, head, '--', migrations), '', '已发布迁移不可删除或修改')
