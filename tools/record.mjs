import { accessCourse } from './access-course.mjs'
import { apiCourse } from './api-course.mjs'
import { departmentCourse } from './departments.mjs'
import { checkLoginForm, directoryCourse } from './directory.mjs'
import { financeCourse } from './finance.mjs'
import { foundationCourse } from './foundation.mjs'
import { ledgerCourse } from './ledgers.mjs'
import { materialsCourse } from './materials.mjs'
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
const personalPassword = randomUUID()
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
    'backend/leen-app/target/leen-suite-0.12.0.jar',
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
  async function chapter(slug, role, title, steps) {
    const module = slug.split('-')[0]
    const ctx = await browser.newContext({
      viewport: size,
      locale: 'zh-CN',
      ...(smoke ? {} : { recordVideo: { dir: 'tools/raw', size } }),
    })
    const auth = await ctx.request.post(origin + '/api/login', {
      headers: { 'X-Leen': '1' },
      data: { username: role, password: ['sales.demo', 'team.demo'].includes(role) ? personalPassword : password },
    })
    assert.equal(auth.status(), 200)
    const page = await ctx.newPage()
    page.setDefaultTimeout(12000)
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
      const item = kind
        ? (await state()).records.find((r) => (typeof kind === 'function' ? kind(r) : r.kind === kind))
        : null
      assert.ok(!kind || item, 'Missing record for ' + action)
      const sel = `[data-action="${action}"]` + (kind ? `[data-id="${item.id}"]` : '')
      const button = page.locator(sel).first()
      await button.scrollIntoViewIfNeeded()
      await caption(text)
      const response = page.waitForResponse(
        (r) => r.url().endsWith('/api/' + (['ask', 'support'].includes(action) ? action : 'actions')),
        { timeout: 20000 },
      )
      response.catch(() => {})
      await button.click()
      for (const [k, v] of Object.entries(fields)) {
        const field = page.locator(`[name="${k}"]:visible`).last()
        if (await field.evaluate((el) => el.tagName === 'SELECT')) await field.selectOption(String(v))
        else await field.fill(String(v))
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
      const navigate = async (key) => page.locator(`[data-module="${key}"]:visible`).first().click()
      await steps(go, caption, state, navigate, page)
      await wait(1750)
      assert.deepEqual(errors, [])
      console.log('OK', slug)
      if (!smoke) {
        if (
          [
            'bi',
            'mes',
            'qms',
            'wms',
            'oms',
            'aps',
            'erp',
            'ai',
            'mrp-materials',
            'aps-materials',
            'fin-cost',
            'fin-books',
            'iam-directory',
            'crm-customers',
            'wms-movements',
          ].includes(slug)
        ) {
          await page.evaluate(() => document.getElementById('guide-caption')?.remove())
          await page.screenshot({ path: `docs/${slug}.png`, fullPage: true })
        }
        files.push([slug, await page.video().path()])
      }
    } catch (e) {
      console.error(module, errors, (await page.locator('body').innerText()).slice(0, 1050))
      console.error('Active controls:', await page.locator('main button').evaluateAll(nodes => nodes.slice(0, 24).map(node => [node.innerText, node.disabled, Object.keys(node.dataset)])))
      await page.screenshot({ path: 'backend/leen-app/target/failed.png' })
      throw e
    } finally {
      await ctx.close()
    }
  }
  async function baseCourse() {
    await chapter('crm', 'sales', '客户关系：把商机转成订单', async (go, cap) => {
      await go('lead', '录入客户、产品、100 件需求和合同总额', {
        title: '云杉精工',
        detail: '精密传动轴',
        qty: 100,
        amount: 26000,
      })
      await go('follow', '记录样品验收结果，再确认成交', { detail: '客户已确认样品规格，按图交付' }, 'lead')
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
      await go('apply', '填写事由、用途和 320 元费用', {
        title: '客户回访',
        detail: '样品运输费',
        amount: 320,
      })
      await cap('申请人不能审批自己的费用单')
    })
    await chapter('hrm', 'office', '人力资源：入职与离职留档', async (go, cap) => {
      await go('hire', '录入虚构员工与岗位', { title: '林小舟（示例）', detail: '制造部 · 学徒' })
      await go('transfer', '保留原岗位，追加调岗记录', { detail: '制造部 · 车工' }, 'employee')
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
    await chapter('mes-replace', 'factory', '补齐上一课的 2 件缺口', async (go, cap) => {
      await go('replace', '从报废单发起一次补产', {}, 'reject')
      await go('start', '新工单仍属于原订单', {}, 'work')
      await go('report', '再报工 2 件，移交质检', { qty: 2 }, 'work')
      await cap('累计报工 102 件，不等于接了新订单')
    })
    await chapter('qms-replace', 'quality', '补产批重新检验', async (go) => {
      await go('inspect', '本次 2 件全部合格', { qty: 2 }, 'batch')
    })
    await chapter('wms-replace', 'warehouse', '补发剩余 2 件', async (go, cap, state) => {
      await go('receive', '补产合格批入库', {}, 'lot')
      await go('ship', '发完最后 2 件', { qty: 2 }, 'lot')
      const { metrics: m } = await state()
      assert.deepEqual([m.ordered, m.produced, m.passed, m.shipped, m.stock], [100, 102, 100, 100, 0])
      await cap('已发 100 件，待运输签收')
    })
    await chapter('tms', 'warehouse', '按发货单派车，核对回执', async (go, cap, state) => {
      for (const qty of [60, 38, 2]) {
        await go(
          'dispatch',
          `派车承运 ${qty} 件，登记运单`,
          { title: '远帆物流（示例）', detail: 'YS-' + qty },
          (r) => r.kind === 'shipment' && r.qty === qty,
        )
        await go('sign', `核对 ${qty} 件回执，确认签收`, { detail: 'HZ-' + qty }, 'freight')
      }
      assert.equal((await state()).metrics.signed, 100)
      await cap('三笔签收合计 100 件，移交销售结单')
    })
    await chapter('oms', 'sales', '按原订单核对交付', async (go, cap, state) => {
      await go('closeOrder', '已发和签收均为 100 件，确认结单', {}, 'order')
      assert.equal((await state()).metrics.closed, 1)
      await cap('发货、签收、结单是三个独立动作')
    })
    await chapter('erp-pay', 'office', '采购到货后登记应付', async (go) => {
      await go('pay', '核对原采购单后付款 1200 元', { amount: 1200, detail: 'FK-001' }, 'purchase')
    })
    await chapter('erp', 'manager', '结单后分次登记回款', async (go, cap, state) => {
      await go('collect', '先收 10000 元，未结 16000 元', { amount: 10000, detail: 'SK-001' }, 'order')
      await go('collect', '收清尾款，原单余额归零', { amount: 16000, detail: 'SK-002' }, 'order')
      const { metrics: m } = await state()
      assert.deepEqual([m.receipts, m.payments], [2, 1])
      await cap('只登记凭据，不发起银行转账')
    })
    await chapter('plm', 'factory', '维护产品物料与工艺版本', async (go) => {
      await go('product', '录入与销售订单同名的产品', {
        title: '精密传动轴',
        detail: '45 钢棒料 × 1；粗车、精车、检验',
      })
      await go('publish', '发布 V1 供计划部门使用', {}, 'product')
    })
    await chapter('crm-repeat', 'sales', '为排程演示追加一笔订单', async (go) => {
      await go('lead', '同款产品，第二批订购 80 件', {
        title: '云杉精工',
        detail: '精密传动轴',
        qty: 80,
        amount: 20800,
      })
      await go('win', '本次不在生产执行中手工排产', {}, 'lead')
    })
    await chapter('aps', 'factory', '有限产能排程', async (go, cap, state) => {
      await go('line', '一线日产 20 件，需要 4 天', { title: '一线', detail: '机加车间', qty: 20 })
      await go('line', '二线日产 40 件，需要 2 天', { title: '二线', detail: '机加车间', qty: 40 })
      await go('schedule', '按最早完工日期选择产线', {}, 'order')
      assert.match((await state()).records.find((r) => r.kind === 'work').detail, /二线.*V1/)
      await cap('二线占用 2 天，工单已进入生产执行')
    })
    await chapter('iot', 'factory', '测点采样与设备报修', async (go, cap, state) => {
      await go('device', '登记温度上限 75 ℃', { title: '车床 02 主轴', detail: '温度（℃）', qty: 75 })
      await go('sample', '上报 68，正常', { qty: 68 }, 'device')
      await go('sample', '上报 81，触发超限告警', { qty: 81 }, 'device')
      assert.equal((await state()).metrics.openRepairs, 1)
      await cap('前往设备维护处理自动生成的报修单')
    })
    await chapter('bpm', 'admin', '配置费用与采购审批规则', async (go) => {
      await go('policy', '满 1000 元时由经理和管理员分两步审核', { amount: 1000, detail: '大额支出双审' })
    })
    await chapter('oa-dual', 'sales', '发起一笔达到门槛的费用', async (go) => {
      await go('apply', '金额恰好 1000 元，进入待初审', { title: '参展费', detail: '展位预订', amount: 1000 })
    })
    await chapter('bip-first', 'manager', '初审不能替代复核', async (go) => {
      await go('firstPass', '核对业务需求后交给管理员', { detail: '参展计划属实' }, 'expense')
    })
    await chapter('bip-final', 'admin', '完成第二步复核', async (go, cap, state) => {
      await go('finalPass', '核对年度预算并完成复核', { detail: '预算充足' }, 'expense')
      assert.equal((await state()).metrics.pending, 0)
      await cap('核对初审与复核的操作日志')
    })
    await chapter('ai', 'manager', '发布企业知识并验证引用', async (go, cap) => {
      await go('article', '撰写可公开给组织成员的问答', {
        title: '如何查询物流进度',
        detail: '进入运输管理，按运单号搜索，查看运输中或已签收状态。',
      })
      await go('release', '草稿不参与检索，先发布', {}, 'article')
      await go('support', '提问并查看回答中的来源编号', { question: '物流进度怎么查？' })
      await cap('本次是本地检索，未调用外部模型')
    })
    await chapter('ai-ticket', 'office', '知识未命中，提交人工工单', async (go) => {
      await go('support', '询问知识库尚未收录的问题', { question: '包装破损怎么办？' })
      await go('ticket', '把问题交给销售处理', { title: '包装破损', detail: '外箱变形，应怎样反馈？' })
    })
    await chapter('ai-reply', 'sales', '人工客服处理', async (go, cap, state) => {
      await go(
        'reply',
        '填写处理建议，关闭工单',
        { detail: '请保留外箱照片，联系承运商核实并通知销售。' },
        'ticket',
      )
      assert.equal((await state()).metrics.tickets, 0)
      await cap('申请人刷新后可点击单号查看完整答复')
    })
  }
  const onlyMaterials = process.argv.includes('--materials')
  const onlyFinance = process.argv.includes('--finance')
  const onlyDirectory = process.argv.includes('--directory')
  const onlyLedgers = process.argv.includes('--ledgers')
  const onlyFoundation = process.argv.includes('--foundation')
  const onlyDepartments = process.argv.includes('--departments')
  const onlyApi = process.argv.includes('--api')
  const onlyAccess = process.argv.includes('--access')
  const all = !onlyAccess && !onlyMaterials && !onlyFinance && !onlyDirectory && !onlyLedgers && !onlyFoundation && !onlyDepartments && !onlyApi
  if (all) await baseCourse()
  if (all || onlyMaterials) await materialsCourse(chapter)
  if (all || onlyFinance) await financeCourse(chapter)
  if (all || onlyDirectory) {
    if (smoke) await checkLoginForm(browser, origin, password)
    await directoryCourse(chapter, origin, personalPassword)
  }
  if (all || onlyLedgers) await ledgerCourse(chapter)
  if (all || onlyFoundation) await foundationCourse(chapter)
  if (all || onlyDepartments) await departmentCourse(chapter)
  if (all || onlyApi) await apiCourse(chapter)
  if (all || onlyAccess) await accessCourse(chapter, origin, personalPassword)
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
