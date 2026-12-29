export type RequestApi = <T>(route: string, body?: unknown, method?: 'POST' | 'PUT') => Promise<T>

/** 所有模块走同源会话。账号发生变更时，统一清空页面上的旧用户数据。 */
export function createApi(onUnauthorized: () => void): RequestApi {
  return async function request<T>(route: string, body?: unknown, method = 'POST'): Promise<T> {
    const response = await fetch(
      '/api/' + route,
      body === undefined
        ? {}
        : {
            method,
            headers: { 'Content-Type': 'application/json', 'X-Leen': '1' },
            body: JSON.stringify(body),
          },
    )
    if (response.status === 401) onUnauthorized()
    const json = await response.json().catch(() => ({}))
    if (!response.ok)
      throw Error(json.message || (response.status === 401 ? '请重新登录' : '请求失败，请刷新后重试'))
    return json
  }
}
