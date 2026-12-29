import assert from 'node:assert/strict'

/** 真实提交两次，根据页面显示的请求编号核对后台的成功、失败及搜索结果。 */
export async function foundationCourse(chapter) {
  await chapter('iam-operations', 'admin', '从报错定位一次操作', async (_, cap, _state, _navigate, page) => {
    const input = page.getByRole('textbox', { name: '部门名称' })
    const submit = page.locator('[data-add-department]')
    await cap('新增「装配验证部」，再提交同名部门')
    let id
    for (const expected of [200, 400]) {
      await input.fill('装配验证部')
      const pending = page.waitForResponse(r => r.url().endsWith('/api/admin/departments'))
      await submit.click()
      const response = await pending
      assert.equal(response.status(), expected)
      id = response.headers()['x-request-id']
      assert.ok(id)
      if (expected === 200) await page.getByText('部门已创建').waitFor()
    }
    await page.getByText(new RegExp(`请求编号：${id}`)).first().waitFor()
    await cap('第二次被拒绝，记下错误提示中的请求编号')
    const panel = page.getByRole('region', { name: '操作日志' })
    await panel.scrollIntoViewIfNeeded()
    const inputQuery = panel.getByRole('searchbox')
    async function find(value) {
      await inputQuery.fill(value)
      const pending = page.waitForResponse(r => r.url().endsWith('/api/admin/operations/search'))
      await panel.getByRole('button', { name: '查询' }).click()
      assert.equal((await pending).status(), 200)
    }
    await find('department.create')
    const rows = panel.locator('tbody tr')
    await rows.first().getByText(id, { exact: true }).waitFor()
    assert.equal(await rows.first().locator('td').nth(3).innerText(), '400')
    assert.equal(await rows.nth(1).locator('td').nth(3).innerText(), '200')
    await cap('搜索 department.create：200 成功，400 表示重复被拒')
    await find(id)
    await rows.nth(1).waitFor({ state: 'detached' })
    assert.equal(await rows.count(), 1)
    await cap('按编号精确定位，核对账号、时间与耗时，不显示请求正文')
  })
}
