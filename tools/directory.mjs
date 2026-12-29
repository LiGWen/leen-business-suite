import assert from 'node:assert/strict'

// 课程为避免录入凭据而预先登录；另在不录屏的隔离窗口验证实际登录、换岗和退出。
export async function checkLoginForm(browser, origin, password) {
  const context = await browser.newContext()
  try {
    const page = await context.newPage()
    page.setDefaultTimeout(6000)
    await page.goto(origin)
    for (const [username, home] of [
      ['admin', 'crm'],
      ['factory', 'mes'],
    ]) {
      await page.locator('[name="username"]').fill(username)
      await page.locator('[name="password"]').fill(password)
      await page.getByRole('button', { name: '进入工作台' }).click()
      await page.locator(`[data-module="${home}"][aria-current="page"]`).waitFor()
      assert.equal(await page.locator('[data-module="iam"]').count(), username === 'admin' ? 1 : 0)
      await page.getByRole('button', { name: '退出登录' }).click()
      await page.locator('[name="username"]').waitFor()
    }
    console.log('Login form and logout verified')
  } finally {
    await context.close()
  }
}

// 账号仅存在于录制用内存库。由请求上下文登录，密码不会出现在截图、字幕或录屏中。
export async function directoryCourse(chapter, origin, password) {
  const username = 'sales.demo'
  await chapter(
    'iam-directory',
    'admin',
    '建立部门并核对管理日志',
    async (go, cap, state, navigate, page) => {
      const input = page.locator('input[name="department"]')
      await input.fill('华南销售部')
      await cap('先建立部门。人事档案不会自动获得登录权限')
      await page.locator('[data-add-department]').click()
      await page.getByText('部门已创建', { exact: true }).waitFor()
      await cap('内置账号由部署配置管理，个人账号从这里创建')
      await page.locator('[data-new-user]').click()
      await page.locator('[name="member"]').fill(username)
      await page.locator('[name="role"]').selectOption('sales')
      await cap('选择销售岗位，密码由演示程序在本机随机生成')
      await page.locator('[name="initial"]').fill(password)
      await page.locator('[data-save-user]').click()
      await page.locator(`[data-edit-user="${username}"]`).waitFor()
      await cap('确认岗位、部门和账号状态。下方可查最近操作')
    },
  )
  await chapter('crm-personal', username, '个人账号办理商机', async (go, cap, state, navigate, page) => {
    assert.equal(await page.locator('[data-module="iam"], [data-module="fin"]').count(), 0)
    await go('lead', '用个人账号录入意向订单', {
      title: '南山机电（示例）',
      detail: '微型阀体',
      qty: 2,
      amount: 300,
    })
    assert.equal((await state()).records.find((row) => row.kind === 'lead').owner, username)
    await cap('经办人是个人账号，不是共享的销售岗位名')
    await navigate('bip')
    await cap('核对本人操作日志，其他同岗销售看不到这条商机')
  })
  await chapter('iam-access', 'admin', '停用个人账号', async (go, cap, state, navigate, page) => {
    const client = page.context().request
    const snapshot = async () => (await client.get(origin + '/api/admin/directory')).json()
    await page.locator(`[data-edit-user="${username}"]`).click()
    await page.locator('[name="enabled"]').selectOption({ label: '停用' })
    await cap('停用保留历史经办人，旧会话下次访问时失效')
    await page.locator('[data-save-user]').click()
    await page.getByText('停用', { exact: true }).waitFor()
    assert.equal((await snapshot()).users.find((user) => user.username === username).enabled, false)
    await cap('确认账号已停用，查阅登录与变更日志')
  })
}
