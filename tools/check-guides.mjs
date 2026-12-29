import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

// Check relative links with the same case sensitivity as GitHub's Linux runner.
process.chdir(fileURLToPath(new URL('..', import.meta.url)))
const guides = [
  'README.md',
  'CHANGELOG.md',
  ...readdirSync('docs')
    .filter((f) => f.endsWith('.md'))
    .map((f) => `docs/${f}`),
]
const videos = readdirSync('docs/videos').filter((f) => f.endsWith('.mp4'))
const readme = readFileSync('README.md', 'utf8')
for (const guide of guides) {
  const source = readFileSync(guide, 'utf8')
  for (const [, href] of source.matchAll(/\]\(([^)\s]+)\)/g)) {
    if (/^(?:https?:|#)/.test(href)) continue
    assert.ok(existsSync(resolve(dirname(guide), href.split('#')[0])), `${guide}: missing ${href}`)
  }
}
assert.ok(videos.length > 0, 'Missing walkthroughs')
for (const name of videos) {
  const path = `docs/videos/${name}`
  assert.ok(readme.includes(`(${path})`), `Video missing from README: ${path}`)
  assert.ok(statSync(path).size > 1024, `Empty video or LFS pointer: ${path}`)
}
if (process.argv.includes('--decode')) {
  const { default: ffmpeg } = await import('@ffmpeg-installer/ffmpeg')
  for (const name of videos) {
    execFileSync(
      ffmpeg.path,
      ['-v', 'error', '-xerror', '-i', `docs/videos/${name}`, '-map', '0:v:0', '-f', 'null', '-'],
      { stdio: 'inherit' },
    )
  }
}
console.log(
  `Verified ${guides.length} guides and ${videos.length} videos${process.argv.includes('--decode') ? ' including full decoding' : ''}`,
)
