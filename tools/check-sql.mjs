import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

// 快速检查资源归属。真正的 XML 解析、方法绑定与事务由 Spring 集成测试验证。
process.chdir(fileURLToPath(new URL('../backend/', import.meta.url)))
const fixtures = new Set()
const uses = new Set()
const mappers = new Set()
const mappings = new Set()
let generated = 0
let statements = 0
for (const module of readdirSync('.').filter(name => name.startsWith('leen-'))) {
  const src = `${module}/src`
  for (const relative of readdirSync(src, { recursive: true })) {
    const path = relative.replaceAll('\\', '/')
    const file = `${src}/${path}`
    if (path.endsWith('.sql')) {
      if (/^main\/resources\/db\/migration\/V\d+__.+\.sql$/.test(path) && module === 'leen-app') continue
      const fixture = /^test\/resources\/sql\/(test\/[a-z0-9-]+)\.sql$/.exec(path)
      assert.ok(fixture && module === 'leen-app', `生产 SQL 只能放在 Mapper XML 或 Flyway 迁移中: ${file}`)
      assert.ok(readFileSync(file, 'utf8').trim(), `空测试资源: ${file}`)
      fixtures.add(fixture[1])
    }
    if (/^main\/resources\/.+\.xml$/.test(path)) {
      const xml = readFileSync(file, 'utf8')
      const namespace = /<mapper\s+namespace="([\w.]+)"/.exec(xml)?.[1]
      if (!namespace && !path.startsWith('main/resources/mapper/')) continue
      assert.ok(namespace, `缺少 mapper namespace: ${file}`)
      assert.equal(path, `main/resources/mapper/${module.slice(5)}/${namespace.split('.').at(-1)}.xml`, file)
      assert.ok(!xml.includes('${'), `请使用 #{} 绑定参数: ${file}`)
      assert.ok(!mappings.has(namespace), `重复 namespace: ${namespace}`)
      mappings.add(namespace)
      statements += [...xml.matchAll(/<(select|insert|update|delete)\s/g)].length
    }
    if (!/^(main|test)\/java\/.+\.java$/.test(path)) continue
    const java = readFileSync(file, 'utf8')
    assert.ok(!/"(?:"")?\s*(?:select\s|insert\s+into\s|update\s+\w+\s+set\s|delete\s+from\s|(?:create|alter|drop)\s+(?:table|view|schema|index)\s|with\s+\w+\s+as\s*\()/i.test(java), `禁止内联 SQL: ${file}`)
    if (path.startsWith('main/')) {
      assert.doesNotMatch(java, /@(Select|Insert|Update|Delete)(?:Provider)?\b|\b(?:JdbcTemplate|JdbcClient|SqlFiles)\b|\.(?:last|apply|setSql)\s*\(/, file)
      if (/@Mapper\b/.test(java) && /import org\.apache\.ibatis\.annotations\.(Mapper|\*);/.test(java)) {
        const name = path.slice('main/java/'.length, -5).replaceAll('/', '.')
        assert.ok(name.startsWith(`com.leen.suite.${module.slice(5)}.`), `跨模块 Mapper: ${file}`)
        mappers.add(name)
        if (/extends\s+BaseMapper</.test(java)) generated++
      }
    } else if (!path.endsWith('/TestSql.java')) {
      for (const call of java.matchAll(/\bsql\(\s*([^)]*)\)/g)) {
        assert.match(call[1], /^"test\/[a-z0-9-]+"$/, `测试 SQL 资源键必须是常量: ${file}`)
        uses.add(JSON.parse(call[1]))
      }
    }
  }
}
for (const name of mappings) assert.ok(mappers.has(name), `找不到 Mapper 接口: ${name}`)
assert.deepEqual(uses, fixtures, '测试 SQL 引用与文件不一致')
assert.ok(generated > 0 && statements > 0, '未找到 MyBatis-Plus 实体或 Mapper 语句')
console.log(`Verified ${mappers.size} mappers (${generated} BaseMapper), ${statements} custom statements in ${mappings.size} XML files, ${fixtures.size} test fixtures`)
