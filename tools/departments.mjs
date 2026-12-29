import assert from 'node:assert/strict'

// 两个管理窗口读取同一版，再分别提交。不要将成功响应模拟成冲突。
export async function departmentCourse(chapter) {
  await chapter('iam-departments', 'admin', '部门更名、版本冲突与归档恢复', async (_, cap, _state, _navigate, page) => {
    const panel = page.getByRole('region', { name: '部门管理' })
    const input = panel.getByRole('textbox', { name: '部门名称' })
    const button = name => panel.getByRole('button', { name, exact: true })
    await input.fill('精加工组')
    await button('新增部门').click()
    const original = panel.getByRole('row').filter({ hasText: '精加工组' })
    await original.waitFor()
    const number = await original.locator('td').first().innerText()
    await cap('新部门从第 1 版开始，创建账号和时间由后台填写')
    await original.getByText('更名', { exact: true }).click()
    await input.fill('精加工二组')
    const other = await page.context().newPage()
    try {
      await other.goto(page.url())
      await other.locator('[data-module="iam"]').click()
      await other.getByRole('row').filter({ hasText: '精加工组' }).getByText('更名', { exact: true }).click()
      await other.locator('[name="department"]').fill('精加工一组')
      await other.getByRole('button', { name: '保存更名' }).click()
      await other.getByText('部门已更名', { exact: true }).waitFor()
    } finally {
      await other.close()
    }
    await cap('另一窗口已提交「精加工一组」，这里仍是第 1 版')
    const conflict = page.waitForResponse(r => r.request().method() === 'PUT' && r.url().includes('/api/admin/departments/'))
    await button('保存更名').click()
    assert.equal((await conflict).status(), 409)
    await page.getByText(/部门版本或状态已变更/).first().waitFor()
    await cap('旧版保存被拒绝。刷新核对，不覆盖另一窗口的更名')
    await page.reload()
    await page.locator('[data-module="iam"]').click()
    const row = panel.getByRole('row').filter({ hasText: '精加工一组' })
    const check = async version => {
      await row.getByRole('cell', { name: String(version), exact: true }).waitFor()
      assert.equal(await row.locator('td').first().innerText(), number)
    }
    await check(2)
    await cap('核对第 2 版。只有空部门可以归档，停用账号也要先转移')
    await row.getByText('归档', { exact: true }).click()
    await check(3)
    await cap('归档后保留原编号和名称，不再供账号选择')
    await row.getByText('恢复', { exact: true }).click()
    await check(4)
    await cap('恢复后编号不变，版本增至 4，可再次分配账号')
  })
}
