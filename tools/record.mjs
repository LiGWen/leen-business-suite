import { chromium } from 'playwright'
import ffmpeg from '@ffmpeg-installer/ffmpeg'
import { execFileSync, spawn } from 'node:child_process'
import { mkdirSync } from 'node:fs'
import { randomUUID } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { setTimeout as delay } from 'node:timers/promises'
import assert from 'node:assert/strict'

// Run against a new, ephemeral JVM. Never point the walkthrough at live data.
process.chdir(fileURLToPath(new URL('..', import.meta.url)))
const origin = 'http://127.0.0.1:18937'
const password = randomUUID()
const smoke = process.argv.includes('--smoke')
const wait = (ms) => delay(smoke ? Math.min(ms, 90) : ms)
const java = process.env.JAVA_HOME ? `${process.env.JAVA_HOME}/bin/java` : 'java'
const env = Object.fromEntries(
  Object.entries(process.env).filter(([k]) => !/^(LEEN_|DB_|SPRING_|TEST_DB_)/i.test(k)),
)
const server = spawn(
  java,
  [
    '-jar',
    'target/leen-suite-0.1.0.jar',
    '--server.address=127.0.0.1',
    '--server.port=18937',
    '--spring.datasource.url=jdbc:h2:mem:video;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE',
    '--spring.ai.model.chat=none',
  ],
  { env: { ...env, LEEN_DEMO_PASSWORD: password }, stdio: 'inherit' },
)
let browser
const files = []
try {
  for (let i = 0; i < 80; i++) {
    if (server.exitCode !== null) throw Error('Demo JVM stopped')
    if (
      await fetch(origin + '/actuator/health')
        .then((r) => r.ok)
        .catch(() => false)
    )
      break
    await delay(500)
  }
  browser = await chromium.launch({ channel: process.env.LEEN_BROWSER || 'chrome' })
  mkdirSync('docs/videos', { recursive: true })
  const size = { width: 1440, height: 900 }
  async function chapter(module, role, title, steps) {
    const ctx = await browser.newContext({
      viewport: size,
      locale: 'zh-CN',
      ...(smoke ? {} : { recordVideo: { dir: 'tools/raw', size } }),
    })
    const auth = await ctx.request.post(origin + '/api/login', {
      headers: { 'X-Leen': '1' },
      data: { username: role, password },
    })
    assert.equal(auth.status(), 200)
    const page = await ctx.newPage()
    page.setDefaultTimeout(5500)
    const errors = []
    page.on('pageerror', (e) => errors.push(e.message))
    const state = async () => (await ctx.request.get(origin + '/api/state')).json()
    const caption = async (text) => {
      await page.evaluate((label) => {
        let el = document.getElementById('guide-caption')
        if (!el) {
          el = document.createElement('div')
          el.id = 'guide-caption'
          el.style.cssText =
            'z-index:99999;pointer-events:none;position:fixed;bottom:16px;left:50%;transform:translateX(-50%);white-space:nowrap;padding:13px 25px;border-radius:10px;background:#092038f5;color:white;box-shadow:0 3px 14px #09203830;font:600 21px Microsoft YaHei,sans-serif;letter-spacing:.5px'
          document.body.append(el)
        }
        el.textContent = label
      }, `${module.toUpperCase()}  ·  ${text}`)
      await wait(1550)
    }
    async function go(action, text, fields = {}, kind) {
      const item = kind ? (await state()).records.find((r) => r.kind === kind) : null
      const sel = `[data-action="${action}"]` + (kind ? `[data-id="${item.id}"]` : '')
      const button = page.locator(sel).first()
      await button.scrollIntoViewIfNeeded()
      await caption(text)
      const response = page.waitForResponse(
        (r) => r.url().endsWith(action === 'ask' ? '/api/ask' : '/api/actions'),
        { timeout: 20000 },
      )
      response.catch(() => {})
      await button.click()
      for (const [k, v] of Object.entries(fields)) {
        await page.locator(`[name="${k}"]:visible`).last().fill(String(v))
        await wait(520)
      }
      await wait(850)
      const submit = page.locator('[data-submit]:visible').last()
      if (await submit.count()) await submit.click()
      const res = await response
      if (!res.ok()) throw Error(`${action} ${res.status()} ${await res.text()}`)
      await page.waitForTimeout(320)
      await wait(1350)
    }
    try {
      await page.goto(origin)
      await page.locator(`[data-module="${module}"]:visible`).first().click()
      await caption(title + '  /  ' + role)
      await wait(1050)
      await steps(go, caption, state)
      await wait(1750)
      assert.deepEqual(errors, [])
      console.log('OK', module)
      if (!smoke) {
        if (['bi', 'mes', 'qms', 'wms'].includes(module)) {
          await page.evaluate(() => document.getElementById('guide-caption')?.remove())
          await page.screenshot({ path: `docs/${module}.png`, fullPage: true })
        }
        files.push([module, await page.video().path()])
      }
    } catch (e) {
      console.error(module, errors, (await page.locator('body').innerText()).slice(-900))
      await page.screenshot({ path: 'target/failed.png' })
      throw e
    } finally {
      await ctx.close()
    }
  }
  await chapter('crm', 'sales', '客户关系：把商机转成订单', async (go, cap) => {
    await go('lead', '录入客户、产品、100 件需求和合同总额', {
      title: '云杉精工',
      detail: '精密传动轴',
      qty: 100,
      amount: 26000,
    })
    await go('win', '确认成交，生成待排产订单', {}, 'lead')
    await cap('跟进结束，订单移交生产')
  })
  await chapter('mes', 'factory', '生产执行：订单变工单', async (go, cap) => {
    await go('plan', '从订单排产，生成工单', {}, 'order')
    await go('start', '确认开工后才可以报工', {}, 'work')
    await go('report', '本次报工 100 件，送质量部门检验', { qty: 100 }, 'work')
    await cap('工单完工 ≠ 产品合格')
  })
  await chapter('qms', 'quality', '质量管理：检验与隔离', async (go, cap) => {
    await go('inspect', '填写合格数 98，记录余下 2 件的缺陷', { qty: 98, detail: '端面划痕' }, 'batch')
    await cap('98 件可入库，2 件隔离，不能发货')
    await go('scrap', '确认隔离品报废，保留追溯记录', {}, 'reject')
  })
  await chapter('wms', 'warehouse', '仓储管理：分批发货', async (go, cap, state) => {
    await go('receive', '只接收已检合格的 98 件', {}, 'lot')
    await go('ship', '先发 60 件，余额应为 38 件', { qty: 60 }, 'lot')
    assert.equal((await state()).metrics.stock, 38)
    await go('ship', '发完其余 38 件，检查库存归零', { qty: 38 }, 'lot')
    assert.equal((await state()).metrics.stock, 0)
    await cap('累计发货 98 件，未交付的 2 件仍需业务处理')
  })
  await chapter('eam', 'factory', '设备维护：故障到修复', async (go, cap) => {
    await go('repair', '记录故障设备与异常症状', { title: '数控车床 02', detail: '主轴振动异常' })
    await go('fix', '登记维修结果，关闭报修单', { detail: '更换轴承，空载试运行正常' }, 'repair')
    await cap('设备报修已关闭')
  })
  await chapter('oa', 'sales', '办公协同：申请费用', async (go, cap) => {
    await go('apply', '填写事由、用途和 320 元费用', { title: '客户回访', detail: '样品运输费', amount: 320 })
    await cap('申请人不能审批自己的费用单')
  })
  await chapter('hrm', 'office', '人力资源：入职与离职留档', async (go, cap) => {
    await go('hire', '录入虚构员工与岗位', { title: '林小舟（示例）', detail: '制造部 · 学徒' })
    await go('leave', '登记离职，保留员工原始记录', {}, 'employee')
    await cap('人事档案与登录账号是两套数据')
  })
  await chapter('srm', 'office', '采购管理：提交采购单', async (go, cap) => {
    await go('purchase', '填写供应商、物料、数量和总金额', {
      title: '星源供应（示例）',
      detail: '轴承',
      qty: 10,
      amount: 1200,
    })
    await cap('先审批，后到货；不可直接入成品仓')
  })
  await chapter('bip', 'manager', '企业平台：跨部门审批', async (go, cap) => {
    await go('approve', '经理审核销售提交的费用', { detail: '用途明确，同意' }, 'expense')
    await go('approve', '核对采购需求并批准', { detail: '预算已确认' }, 'purchase')
    await cap('回看审批状态与操作日志')
  })
  await chapter('srm', 'office', '采购管理：审批后到货', async (go, cap) => {
    await go('arrive', '核实物料后确认到货', {}, 'purchase')
    await cap('采购单已到货，不增加成品库存')
  })
  await chapter('bi', 'manager', '经营分析：核对交付结果', async (go, cap, state) => {
    const { metrics: m } = await state()
    assert.deepEqual(
      [m.orders, m.ordered, m.produced, m.passed, m.rejected, m.stock, m.shipped, m.pending, m.openRepairs],
      [1, 100, 100, 98, 2, 0, 98, 0, 0],
    )
    await go('ask', '本地问数：只用已检件数作为分母', { question: '当前合格率是多少？' })
    await cap('合格率 98%，隔离的 2 件未计入发货')
  })
  let srm = false
  for (const [name, path] of files) {
    const slug = name === 'srm' && srm ? 'srm-arrival' : name
    if (name === 'srm') srm = true
    execFileSync(ffmpeg.path, [
      '-loglevel',
      'error',
      '-y',
      '-i',
      path,
      '-an',
      '-c:v',
      'libx264',
      '-crf',
      '21',
      '-preset',
      'veryfast',
      '-pix_fmt',
      'yuv420p',
      '-movflags',
      '+faststart',
      `docs/videos/${slug}.mp4`,
    ])
  }
} finally {
  await browser?.close()
  server.kill()
}
