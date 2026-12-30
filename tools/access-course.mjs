import assert from 'node:assert/strict'

// 临时账号只在录制用内存库创建，密码由调用方随机生成，不通过画面或字幕传递。
export async function accessCourse(chapter, origin, password) {
  const name = 'team.demo'
  const tab = (page, key) => page.locator(`[data-admin="${key}"]`).click()
  const field = (page, key) => page.locator(`[name="${key}"]`)
  const done = async (page, selector, text) => {
    await page.locator(selector).click()
    await page.getByRole('status').filter({ hasText: text }).first().waitFor()
  }
  await chapter('iam-roles', 'admin', '部门、任职和多角色授权', async (_, cap, _state, _navigate, page) => {
    const client = page.context().request
    for (const unit of ['营销中心', '渠道组']) {
      await field(page, 'department').fill(unit)
      const saved = page.waitForResponse(r => r.url().endsWith('/api/admin/departments'))
      await page.locator('[data-add-department]').click()
      assert.equal((await saved).status(), 200)
      await page.getByText(unit, { exact: true }).first().waitFor()
    }
    const directory = await (await client.get(origin + '/api/admin/directory')).json()
    const departmentId = directory.departments.find(d => d.name === '渠道组').id
    const created = await client.post(origin + '/api/admin/users', {
      headers: { 'X-Leen': '1' }, data: { username: name, password, role: 'viewer', departmentId },
    })
    assert.equal(created.status(), 200)
    await tab(page, 'people')
    await page.locator('[data-unit="渠道组"]').click()
    await field(page, 'parent').selectOption({ label: '营销中心' })
    await done(page, '[data-move]', '部门层级已更新')
    await cap('渠道组归入营销中心。组织岗位描述职责，不直接增加权限')
    await field(page, 'postCode').fill('consultant')
    await field(page, 'postLabel').fill('渠道顾问')
    await done(page, '[data-save-post]', '岗位已保存')
    await field(page, 'profileUser').selectOption(name)
    await field(page, 'displayName').fill('小林（演示）')
    await field(page, 'personPost').selectOption('consultant')
    await done(page, '[data-save-profile]', '个人资料已更新')
    await cap('给个人账号关联岗位。密码重置会使旧会话失效')
    for (const [code, label, scope, grants] of [
      ['channel', '渠道业务', 'SELF', ['menu:crm', 'action:lead', 'ledger:customers', 'button:memoAdd','button:memoEdit','button:memoDelete','button:exportCustomers']],
      ['team_oa', '本部门费用查询', 'DEPARTMENT', ['menu:oa']],
    ]) {
      await tab(page, 'roles')
      await field(page, 'roleCode').fill(code)
      await field(page, 'roleLabel').fill(label)
      await field(page, 'scope').selectOption(scope)
      for (const grant of grants) await page.locator(`[data-grant="${grant}"]`).check()
      await cap(scope === 'SELF' ? '仅本人：可建商机和维护备注，不授予成交按钮' : '本部门：只能查看费用，不勾选提交按钮')
      await done(page, '[data-save-role]', '角色已保存')
      await tab(page, 'assign')
    }
    await field(page, 'roleUser').selectOption(name)
    await field(page, 'customAccess').selectOption({ label: '自定义角色' })
    for (const role of ['channel', 'team_oa']) await page.locator(`[data-role="${role}"]`).check()
    await cap('勾选两个角色，各自的数据范围只作用于对应资源')
    await done(page, '[data-save-assignment]', '用户授权已保存')
    await tab(page, 'menus')
    await page.getByLabel('上级目录').fill('渠道运营')
    await page.getByLabel('显示名称').fill('渠道商机')
    await page.getByLabel('内部路径').fill('/channel')
    await done(page, '.admin-content button.primary', '菜单已更新')
    await cap('改名和内部路径只影响导航，不会改变授权')
  })
  await chapter('crm-grants', name, '按角色显示菜单和行操作', async (go, cap, _state, navigate, page) => {
    assert.equal(await page.locator('[data-module]').count(), 2)
    assert.equal(new URL(page.url()).hash, '#/channel')
    await go('lead', '录入个人商机，核对客户档案与可用按钮', {title:'晨星仪器',detail:'定位环',qty:3,amount:1200})
    assert.equal(await page.locator('[data-action="win"]').count(), 0)
    for (const [button, text] of [['新增备注','等待寄样'],['修改备注','已寄样，周五回访']]) {
      await page.getByRole('button',{name:button}).click()
      await field(page,'memo').fill(text)
      await page.getByRole('button',{name:'保存备注'}).click()
      await page.getByText(text, {exact:false}).first().waitFor()
      await cap(button + '：备注不修改商机原始报价')
    }
    const download = page.waitForEvent('download')
    await page.locator('[data-export-customers]').click()
    const file = await download
    assert.equal(await file.failure(), null)
    assert.match(file.suggestedFilename(), /\.csv$/)
    await cap('只导出当前页有权导出的客户，不包含其他销售的档案')
    page.once('dialog', d => d.accept())
    await page.getByRole('button',{name:'删除备注'}).click()
    await page.getByRole('button',{name:'新增备注'}).waitFor()
    await navigate('oa')
    assert.equal(await page.locator('[data-action="apply"]').count(), 0)
    await cap('办公协同只有查询权限，因此没有发起申请按钮')
  })
  await chapter('iam-options', 'admin', '参数、字典、撤权与审计', async (_, cap, _state, _navigate, page) => {
    await tab(page, 'settings')
    await field(page,'optionGroup').selectOption('expense')
    await page.locator('[data-new-option]').click()
    await field(page,'optionCode').fill('sample')
    await field(page,'optionLabel').fill('样品寄送')
    await done(page,'[data-save-option]', '配置已保存')
    await cap('新增报销事由。申请表提供建议，历史单据不会被改写')
    await field(page,'optionGroup').selectOption('param')
    await page.locator('[data-option="param:expenseLimit"]').click()
    await field(page,'optionLabel').fill('500')
    await done(page,'[data-save-option]', '配置已保存')
    await done(page,'[data-refresh-options]', '已刷新参数')
    await cap('单笔费用上限为 500 元，保存自动生效，也可手动刷新缓存')
    await tab(page,'assign')
    await field(page,'roleUser').selectOption(name)
    await page.locator('[data-role="channel"]').uncheck()
    await done(page, '[data-save-assignment]', '用户授权已保存')
    await cap('撤回渠道业务，保留费用查询；原会话下次请求须重新登录')
    await tab(page,'history')
    const row = page.locator('.history').first()
    await row.waitFor()
    assert.match(await row.innerText(), /team\.demo/)
    assert.match(await row.innerText(), /变更后：\[team_oa\]/)
    await cap('核对授权人、时间和变更前后角色。密码不会进入权限历史')
  })
}
