import assert from 'node:assert/strict'

// Independent of the opening course; use unique product and material identifiers.
export async function materialsCourse(chapter) {
  const product = '微型齿轮箱'
  const code = 'BR-02'
  const balance = async (state) => (await state()).materials.find((r) => r.code === code)
  const currentWork = (r) => r.kind === 'work' && r.title === product
  await chapter('plm-materials', 'factory', '建立每台齿轮箱的用料清单', async (go, cap) => {
    await go('product', '先保存草稿，暂不发布', { title: product, detail: '装配、磨合与检验' })
    await go(
      'component',
      '每台需要两个轴承，编码统一为 BR-02',
      { title: code, detail: '微型轴承', qty: 2 },
      'product',
    )
    await go('publish', '核对用料数量，发布版本', {}, 'product')
    await cap('发布后无法修改这张清单，可另建新版')
  })
  await chapter('crm-materials', 'sales', '订购 10 台齿轮箱', async (go) => {
    await go('lead', '注意产品名称要与发布的版本一致', {
      title: '青禾装配（示例）',
      detail: product,
      qty: 10,
      amount: 3800,
    })
    await go('win', '确认成交，进入待排产', {}, 'lead')
  })
  await chapter('mrp-materials', 'office', '算清需求，再申请采购', async (go, cap, state) => {
    assert.equal((await balance(state)).shortage, 20)
    await cap('10 台 × 每台 2 件 = 20 件；采购在途不算库存')
    await go(
      'buyMaterial',
      '核对系统预填的 20 件，补充供应商和金额',
      { title: '北辰轴承（示例）', amount: 460 },
      (r) => r.kind === 'component' && r.title === code,
    )
    assert.equal((await state()).records.find((r) => r.kind === 'purchase').qty, 20)
    await cap('已生成采购单，需审批、到货、收料后才能使用')
  })
  await chapter('bi-materials', 'manager', '先问缺料，再审核采购', async (go, cap, state, navigate, page) => {
    await go('ask', '查看缺料数量和编码', { question: '当前缺料情况？' })
    assert.match(await page.locator('.note').innerText(), /BR-02 缺 20/)
    await navigate('bip')
    await go('approve', '核对 460 元原料采购申请', { detail: '同意备料' }, 'purchase')
    await cap('审批不增加库存')
  })
  await chapter('srm-materials', 'office', '供应商到货', async (go, cap, state) => {
    await go('arrive', '对已通过的原料采购确认到货', {}, 'purchase')
    assert.equal((await balance(state)).available, 0)
    await cap('待收料批已生成，仓库还需清点')
  })
  await chapter('wms-materials', 'warehouse', '原料与成品分账', async (go, cap, state) => {
    await go('receiveRaw', '清点 20 件原料，整批收料', {}, 'raw')
    assert.equal((await balance(state)).available, 20)
    await cap('缺口消失，原料可用 20 件，成品不变')
  })
  await chapter('aps-materials', 'factory', '排程和预留在同一事务中完成', async (go, cap, state) => {
    await go('line', '新增装配线，日产 10 台', { title: '装配线 A', detail: '装配车间', qty: 10 })
    await go('schedule', '排程同时预留全套用料', {}, 'order')
    const b = await balance(state)
    assert.deepEqual([b.demand, b.onHand, b.reserved, b.available], [0, 20, 20, 0])
    await cap('在库 20，预留 20，可用 0；领料后才能开工')
  })
  await chapter('wms-issue', 'warehouse', '仓库发料', async (go, cap, state) => {
    await go('issue', '按工单领用全部预留原料', {}, currentWork)
    assert.equal((await balance(state)).onHand, 0)
    await cap('预留与在库同时归零，工单进入待开工')
  })
  await chapter('mes-materials', 'factory', '领料后生产', async (go) => {
    await go('start', '核对版本与工单，开工', {}, currentWork)
    await go('report', '报工 10 台，交由质量部门检验', { qty: 10 }, currentWork)
  })
  await chapter('qms-rework', 'quality', '可修复的隔离品不必报废', async (go, cap) => {
    await go('inspect', '9 台合格，1 台需要调整间隙', { qty: 9, detail: '装配间隙超差' }, 'batch')
    await go('rework', '将 1 台隔离品转为返工工单', {}, 'reject')
    await cap('返工复用原件；报废补产则要重新备料')
  })
  await chapter('mes-rework', 'factory', '返工不重复领料', async (go, cap, state) => {
    await go('start', '直接开工处理原件', {}, currentWork)
    await go('report', '返工报工 1 台，重新送检', { qty: 1 }, currentWork)
    assert.equal((await balance(state)).onHand, 0)
    await cap('报工累计 11 台次，不等于订单数量')
  })
  await chapter('qms-recheck', 'quality', '返工后重新检验', async (go, cap, state) => {
    await go('inspect', '最后 1 台复检合格', { qty: 1 }, 'batch')
    const rows = (await state()).records.filter((r) => r.title === product)
    const units = (kind) => rows.filter((r) => r.kind === kind).reduce((s, r) => s + r.qty, 0)
    assert.deepEqual([units('batch'), units('lot'), units('reject')], [11, 10, 1])
    await cap('首检 9 台加复检 1 台，合计 10 台可入库')
  })
}
