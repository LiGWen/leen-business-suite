import assert from 'node:assert/strict'
import { test } from 'node:test'
import { ApiError, createApi } from '../src/shared/api.ts'

function client(t, reply) {
  const clear = t.mock.fn()
  const fetch = t.mock.method(globalThis, 'fetch', reply)
  return { api: createApi(clear), fetch, clear }
}

function result(status, code, data = null) {
  return Response.json({ code, message: '提示', requestId: 'abc', data }, {
    status, headers: { 'X-Request-Id': 'abc' },
  })
}

test('GET 和 PUT 协商统一响应；只将业务数据交给组件', async t => {
  const { api, fetch } = client(t, () => result(200, 'OK', { ok: true }))
  assert.deepEqual(await api('me'), { ok: true })
  await api('admin/departments/1', { version: 1 }, 'PUT')
  const [get, put] = fetch.mock.calls.map(c => c.arguments[1])
  assert.equal(get.headers.get('X-Leen-Api'), '2')
  assert.equal(get.body, undefined)
  assert.equal(put.headers.get('X-Leen-Api'), '2')
  assert.equal(put.headers.get('X-Leen'), '1')
  assert.equal(put.method, 'PUT')
  assert.deepEqual(JSON.parse(put.body), { version: 1 })
})

test('会话过期触发清理，登录失败单独提示', async t => {
  const { api, clear } = client(t, () => result(401, 'UNAUTHENTICATED'))
  await assert.rejects(api('login', {}), { status: 401 })
  assert.equal(clear.mock.callCount(), 0)
  await assert.rejects(api('state'), { code: 'UNAUTHENTICATED', requestId: 'abc' })
  assert.equal(clear.mock.callCount(), 1)
})

test('权限不足不退出，保留机器码和请求编号', async t => {
  const { api, clear } = client(t, () => result(403, 'FORBIDDEN'))
  await assert.rejects(api('admin/directory'), error =>
    error instanceof ApiError && error.status === 403 && /FORBIDDEN.*请求编号：abc/.test(error.message))
  assert.equal(clear.mock.callCount(), 0)
})

test('代理错误页或不匹配的响应不能被当作成功', async t => {
  const { api } = client(t, () => new Response('<html>unexpected</html>'))
  await assert.rejects(api('me'), { code: 'INVALID_RESPONSE' })
})

test('响应编号不匹配时拒绝提交结果', async t => {
  const { api } = client(t, () => Response.json({ code: 'OK', data: {}, requestId: 'other' }, {
    headers: { 'X-Request-Id': 'actual' },
  }))
  await assert.rejects(api('actions', {}), { code: 'INVALID_RESPONSE', requestId: 'actual' })
})

test('网络中断不重放写操作', async t => {
  const { api, fetch } = client(t, () => { throw new TypeError('offline') })
  await assert.rejects(api('actions', {}), { code: 'NETWORK_ERROR' })
  assert.equal(fetch.mock.callCount(), 1)
})
