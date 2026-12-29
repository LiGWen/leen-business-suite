import { readFileSync, readdirSync } from 'node:fs'
import { dirname, join, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import ts from 'typescript'

// 构建前检查静态引用，包括打包时会消失的 import type。工作台可以装配各域，反向引用则拒绝。
const root = fileURLToPath(new URL('../src/', import.meta.url))
function layer(path) {
  const [folder, domain] = relative(root, path).split(sep)
  return folder === 'features' ? `features/${domain}` : folder
}

for (const name of readdirSync(root, { recursive: true })) {
  if (!/\.(ts|vue)$/.test(name)) continue
  const file = join(root, name)
  const owner = layer(file)
  if (owner !== 'shared' && !owner.startsWith('features/')) continue
  const source = readFileSync(file, 'utf8')
  const code = name.endsWith('.vue')
    ? Array.from(source.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g), (m) => m[1]).join('\n')
    : source
  for (const { fileName } of ts.preProcessFile(code).importedFiles) {
    if (!fileName.startsWith('.')) continue
    const target = layer(resolve(dirname(file), fileName))
    if (target !== 'shared' && target !== owner) {
      throw new Error(`${name} 不能直接引用 ${fileName}，请通过 app 装配或提取共享契约。`)
    }
  }
}
console.log('Vue 业务域依赖检查通过')
