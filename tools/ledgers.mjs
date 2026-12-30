import assert from 'node:assert/strict'

// 使用独立的客户和品名，在全量回归与单课录制中都用业务键查找单据。
export async function ledgerCourse(chapter) {
  const customer = '海岚机械（示例）'
  const product = '定位销套'
  const match = (kind) => (r) => r.kind === kind && (kind === 'order' ? r.detail : r.title) === product
  await chapter('crm-customers', 'sales', '两次跟进，只生成一份合同', async (go, cap, state, navigate, page) => {
    const lead = (r) => r.kind === 'lead' && r.title === customer && r.detail === product
    await go('lead', '新建首笔商机：10 件合计 800 元', { title: customer, detail: product, qty: 10, amount: 800 })
    await go('follow', '第一次跟进：确认尺寸', { detail: '图纸已确认' }, lead)
    await go('follow', '第二次跟进：约定交付批次', { detail: '首批发 6 件，余下 4 件待通知' }, lead)
    await go('win', '按原报价成交，转成一张订单', {}, lead)
    await go('lead', '同一客户再询价，第二笔暂不成交', { title: customer, detail: '止推垫片', qty: 5, amount: 150 })
    await page.getByLabel('搜索客户名称').fill('海岚')
    await page.getByRole('button', { name: '查询', exact: true }).click()
    const panel = page.getByRole('region', { name: '客户档案' })
    await panel.scrollIntoViewIfNeeded()
    await page.locator('.ledger[aria-busy=false] tbody tr:only-child').waitFor()
    // 基础销售岗可查合同汇总，新增的备注列应为空且没有编辑按钮。
    const cells = await panel.locator('tbody td').allTextContents()
    assert.deepEqual(cells.map((text) => text.trim()), ['sales', customer, '2', '1', '2', '1', '800', ''])
    assert.equal(await panel.locator('tbody button').count(), 0)
    await cap('2 笔商机、1 笔跟进中、跟进 2 次，只有 1 张合同')
    await cap('合同额仍是 800 元，不含未成交报价，也不重复计算')
  })
  await chapter('mes-ledger', 'factory', '从已成交订单生成工单', async (go, cap, state) => {
    await go('plan', '排产已成交的 10 件定位销套', {}, match('order'))
    const rows = (await state()).records
    assert.equal(rows.find(match('work')).parentId, rows.find(match('order')).id)
    await go('start', '核对工单来源与数量后开工', {}, match('work'))
    await go('report', '一次报工 10 件，等待检验', { qty: 10 }, match('work'))
    await cap('另一笔询价不生成订单，也不能排产')
  })
  await chapter('qms-ledger', 'quality', '检验放行与实物入库分开', async (go, cap) => {
    await go('inspect', '本批 10 件全部合格', { qty: 10 }, match('batch'))
    await cap('合格批还在待入库，仓库确认前没有入库流水')
  })
  await chapter('wms-movements', 'warehouse', '按来源核对成品收发', async (go, cap, state, navigate, page) => {
    await go('receive', '接收本批 10 件，产生一笔正流水', {}, match('lot'))
    await go('ship', '按约定先发 6 件，产生一笔负流水', { qty: 6 }, match('lot'))
    await page.getByLabel('搜索物料编码或产品').fill(product)
    await page.getByRole('button', { name: '查询', exact: true }).click()
    const panel = page.getByRole('region', { name: '库存流水' })
    await panel.scrollIntoViewIfNeeded()
    await page.locator('.ledger[aria-busy=false] tbody tr:nth-child(2):last-child').waitFor()
    assert.deepEqual(await panel.locator('tbody .badge').allTextContents(), ['-6', '+10'])
    await cap('按产品筛选：入库 10，发货 6，本次净增加 4 件')
    await panel.locator('tbody button').first().click()
    const trace = await page.getByRole('dialog').innerText()
    assert.match(trace, /订单 #[\s\S]*工单 #[\s\S]*检验批 #[\s\S]*合格批 #[\s\S]*发货单 #/)
    assert.ok(!trace.includes(customer))
    await cap('发货单可追到工单与订单，仓库看到的是客户代号')
    await page.getByRole('button', { name: '关闭', exact: true }).click()
    await cap('注意：流水中的经办人是实际收发账号，并非质检制单人')
  })
}
