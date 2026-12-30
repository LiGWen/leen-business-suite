import assert from 'node:assert/strict'

// 两个标签页共用真实会话；退出后再读取，验证工作台不会继续展示上一账号的数据。
export async function apiCourse(chapter) {
  await chapter('iam-api', 'admin', '分辨业务拒绝与登录失效', async (_, cap, _state, _navigate, page) => {
    const name = '接口验证组'
    const input = page.getByRole('textbox', { name: '部门名称' })
    for (const [status, code] of [[200, 'OK'], [400, 'IAM_DEPARTMENT_EXISTS']]) {
      await input.fill(name)
      const pending = page.waitForResponse(r => r.url().endsWith('/api/admin/departments'))
      await page.locator('[data-add-department]').click()
      const response = await pending
      const result = await response.json()
      assert.equal(response.request().headers()['x-leen-api'], '2')
      assert.equal(response.status(), status)
      assert.equal(result.code, code)
      assert.equal(result.requestId, response.headers()['x-request-id'])
      if (status === 200) {
        assert.deepEqual(result.data, { ok: true })
        await page.getByText('部门已创建').waitFor()
        await cap('首次保存成功。再次提交相同名称，观察提示')
      } else {
        assert.equal(result.data, null)
        const alert = page.getByRole('alert').filter({ hasText: code }).first()
        await alert.waitFor()
        assert.ok((await alert.innerText()).includes(result.requestId))
        await cap('同名部门已存在，错误码指明原因；保留请求编号，账号仍在线')
      }
    }
    const other = await page.context().newPage()
    try {
      await other.goto(page.url())
      await other.getByRole('button', { name: '退出登录' }).click()
      await other.locator('[name="username"]').waitFor()
    } finally {
      await other.close()
    }
    await cap('另一个标签页已退出。点击右上角刷新数据')
    const pending = page.waitForResponse(r => r.url().endsWith('/api/admin/directory'))
    await page.getByRole('button', { name: '刷新数据' }).click()
    const response = await pending
    assert.equal(response.status(), 401)
    const failure = await response.json()
    assert.equal(failure.code, 'UNAUTHENTICATED')
    assert.equal(failure.requestId, response.headers()['x-request-id'])
    await page.locator('[name="username"]').waitFor()
    await page.getByText(/UNAUTHENTICATED/).waitFor()
    assert.equal(await page.locator('[data-module]').count(), 0)
    await cap('会话失效：旧工作台已清空。重新登录后先核对结果，再决定是否提交')
  })
}
