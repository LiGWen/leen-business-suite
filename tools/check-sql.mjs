import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

process.chdir(fileURLToPath(new URL('../backend/', import.meta.url)))
const queries = new Map()
const uses = []
for (const module of readdirSync('.').filter(name => name.startsWith('leen-'))) {
  const src = `${module}/src`
  for (const relative of readdirSync(src, { recursive: true })) {
    const path = relative.replaceAll('\\', '/')
    const file = `${src}/${path}`
    const resource = /^(main|test)\/resources\/sql\/(.+)\.sql$/.exec(path)
    if (resource) {
      const [, scope, key] = resource
      assert.match(key, /^[a-z-]+\/[a-z0-9-]+$/, file)
      assert.ok(!queries.has(key), `SQL 键重复: ${key}`)
      assert.ok(readFileSync(file, 'utf8').trim(), `空 SQL: ${file}`)
      queries.set(key, { module, scope })
    }
    if (!/^(main|test)\/java\/.+\.java$/.test(path)) continue
    const java = readFileSync(file, 'utf8')
    assert.ok(!/"(?:"")?\s*(?:select\s|insert\s+into\s|update\s+\w+\s+set\s|delete\s+from\s|(?:create|alter|drop)\s+(?:table|view|schema|index)\s|with\s+\w+\s+as\s*\()/i.test(java), `请把 SQL 放进资源文件: ${file}`)
    if (path.endsWith('/SqlFiles.java')) continue
    for (const call of java.matchAll(/\bsql\(\s*([^)]*)\)/g)) {
      assert.match(call[1], /^"[a-z-]+\/[a-z0-9-]+"$/, `SQL 资源键必须是常量: ${file}`)
      uses.push({ key: JSON.parse(call[1]), module, scope: path.split('/')[0], file })
    }
  }
}
for (const use of uses) {
  const resource = queries.get(use.key)
  assert.ok(resource && resource.module === use.module && (resource.scope === 'main' || use.scope === 'test'), `缺失或跨模块 SQL: ${use.key} in ${use.file}`)
}
for (const key of queries.keys()) assert.ok(uses.some(use => use.key === key), `未引用的 SQL: ${key}`)
console.log(`Verified ${queries.size} SQL files and ${uses.length} references`)
