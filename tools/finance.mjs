import assert from 'node:assert/strict'

export async function financeCourse(chapter) {
  const product = '双联阀组'
  const code = 'SEAL-04'
  const part = (r) => r.kind === 'component' && r.title === code
  const work = (r) => r.kind === 'work' && r.title === product
  const order = (r) => r.kind === 'order' && r.detail === product
  const purchase = (r) => r.kind === 'purchase' && r.title === '清泉密封（示例）'
  const balance = async (state) => (await state()).materials.find((m) => m.code === code)
  let before
  await chapter('plm-valve', 'factory', '先发布阀芯子件', async (go) => {
    await go('product', '新建阀芯组件草稿', { title: '阀芯组件', detail: '清洗后装配密封圈' })
    await go('component', '每套阀芯用 2 个密封圈', { title: code, detail: '密封圈', qty: 2 }, 'product')
    await go('publish', '发布子件，记录版本号', {}, 'product')
  })
  await chapter('plm-nested', 'factory', '成品既引用子件，也直接用料', async (go, cap, state) => {
    const sub = (await state()).records.find((r) => r.kind === 'product' && r.title === '阀芯组件')
    await go('product', '新建成品双联阀组', { title: product, detail: '总装及试压' })
    await go('assembly', '每台需要 2 套阀芯，固定引用刚才发布的版本', { title: sub.id, qty: 2 }, 'product')
    await go('component', '总装再用 1 个同编码密封圈', { title: code, detail: '密封圈', qty: 1 }, 'product')
    await go('publish', '核对两行明细再发布', {}, 'product')
    await cap('单台用量 = 2 套 × 2 个 + 1 个 = 5 个')
  })
  await chapter('crm-cost', 'sales', '新建 4 台阀组的合同', async (go) => {
    await go('lead', '合同总额 1500 元，不是单价', { title: '松林装备（示例）', detail: product, qty: 4, amount: 1500 })
    await go('win', '成交后先算需求，不要直接排产', {}, 'lead')
  })
  await chapter('mrp-cost', 'office', '核对合并需求与采购成本', async (go, cap, state) => {
    assert.equal((await balance(state)).shortage, 20)
    await cap('4 台合计缺 20 个，两层用料只需一次采购')
    await go('buyMaterial', '多备 5 个，采购 25 个共 500 元', { title: '清泉密封（示例）', qty: 25, amount: 500 }, part)
  })
  await chapter('bip-cost', 'manager', '审批备料申请', async (go, cap, state) => {
    before = (await state()).finance
    await go('approve', '核对 25 个和 500 元', { detail: '同意备 5 个余量' }, purchase)
    await cap('通过审批尚未形成采购应付')
  })
  await chapter('srm-cost', 'office', '到货确认与部分付款', async (go, cap, state, navigate) => {
    await go('arrive', '到货确认采购应付 500 元', {}, purchase)
    await navigate('erp')
    await go('pay', '登记付款 300 元，尚欠 200 元', { amount: 300, detail: 'FK-04' }, purchase)
    await cap('付款并不增加可用库存')
  })
  await chapter('wms-cost', 'warehouse', '收料后才有可用库存', async (go, cap, state) => {
    await go('receiveRaw', '清点 25 个密封圈并入库', {}, 'raw')
    assert.equal((await balance(state)).available, 25)
    await cap('所需 20 个已经齐套，可以排产')
  })
  await chapter('mes-cost', 'factory', '手工排产也按多级用料预留', async (go, cap, state) => {
    await go('plan', '排产本单 4 台', {}, order)
    assert.equal((await balance(state)).reserved, 20)
    await cap('等待仓库领用 20 个密封圈')
  })
  await chapter('wms-value', 'warehouse', '核对预留并领料', async (go, cap, state) => {
    await go('issue', '两层用料合并为一行，确认领料', {}, work)
    assert.equal((await balance(state)).onHand, 5)
    await cap('库存剩 5 个，实际领用 20 个')
  })
  await chapter('mes-finish', 'factory', '完工后才能登记加工费', async (go) => {
    await go('start', '按工单开工', {}, work)
    await go('report', '报工 4 台，工单完工', { qty: 4 }, work)
  })
  await chapter('fin-cost', 'manager', '结单前登记加工费', async (go, cap, state) => {
    await cap('已领 20 个 × 20 元，领料成本 400 元')
    await go('processing', '录入本工单加工费合计 150 元', { amount: 150, detail: '装配工时单 JG-04' }, work)
    const f = (await state()).finance
    assert.equal(f.rawValue - before.rawValue, 100)
    assert.equal(f.orders[0].total, 550)
    assert.equal(f.orders[0].gross, null)
    await cap('合计 550 元，尚未结单，毛利暂不显示')
  })
  await chapter('qms-cost', 'quality', '试压与检验', async (go) => {
    await go('inspect', '4 台全部合格', { qty: 4 }, 'batch')
  })
  await chapter('wms-deliver', 'warehouse', '入库、发货、运输和签收', async (go, cap, state, navigate) => {
    await go('receive', '合格品入库', {}, 'lot')
    await go('ship', '全部发货 4 台', { qty: 4 }, 'lot')
    await navigate('tms')
    await go('dispatch', '登记承运商与运单', { title: '清风运输（示例）', detail: 'YD-04' }, 'shipment')
    await go('sign', '核实回执并确认签收', { detail: 'HZ-04' }, 'freight')
  })
  await chapter('oms-cost', 'sales', '全单签收后结单', async (go, cap) => {
    await go('closeOrder', '先确认经理已登记成本，再结单', {}, order)
    await cap('结单确认收入与应收，不等于回款')
  })
  await chapter('erp-cost', 'manager', '分次回款不改变毛利', async (go, cap, state) => {
    await go('collect', '本次回款 900 元，尚欠 600 元', { amount: 900, detail: 'SK-04' }, order)
    const f = (await state()).finance
    assert.deepEqual([f.receivable - before.receivable, f.payable - before.payable, f.cashChange - before.cashChange], [600, 200, 600])
    assert.equal(f.orders[0].gross, 950)
    await cap('查看成本与财务，区分回款与毛利')
  })
  await chapter('fin-books', 'manager', '核对订单毛利与借贷发生额', async (go, cap, state, navigate, page) => {
    const select = async (name) => page.getByRole('button', { name, exact: true }).click()
    const books = (await state()).finance
    const postings = books.entries.slice(0, books.entries.length - before.entries.length)
    assert.equal(postings.length, 8)
    assert.equal(postings.reduce((total, entry) => total + entry.amount, 0), 4800)
    assert.match(await page.locator('.materials').innerText(), /950\.00/)
    await cap('估算毛利 1500 − 550 = 950 元，回款只有 900 元')
    await select('业务分录')
    await cap('确认收入与销售回款是两笔分录，点击来源可追溯')
    await select('科目发生额')
    await cap('核对借贷累计，采购应付不含应计加工费')
    await select('业务分录')
  })
}
