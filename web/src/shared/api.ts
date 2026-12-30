export type RequestApi = <T>(route: string, body?: unknown, method?: 'POST' | 'PUT') => Promise<T>
export type PageResult<T> = { records: T[]; more: boolean; page: number; size: number }
type Result<T> = { code: string; message: string; requestId: string; data: T }

/** 展示文案与稳定错误码分开，调用方无需匹配中文字符串。 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly requestId: string

  constructor(status: number, code: string, message: string, requestId = '') {
    const reason = `${message} [${code}]`
    super(requestId ? `${reason}（请求编号：${requestId}）` : reason)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.requestId = requestId
  }
}

/** 同源请求统一选择第二版；网络中断时写入可能已经提交，禁止自动重试。 */
export function createApi(
  onUnauthorized: (error: ApiError) => void,
  currentUser?: () => string | undefined,
): RequestApi {
  return async function request<T>(route: string, body?: unknown, method = 'POST'): Promise<T> {
    const headers = new Headers({ 'X-Leen-Api': '2', Accept: 'application/json' })
    const actor = currentUser?.()
    if (actor && route !== 'login') headers.set('X-Leen-Actor', actor)
    const options: RequestInit = { headers }
    if (body !== undefined) {
      headers.set('Content-Type', 'application/json')
      headers.set('X-Leen', '1')
      options.method = method
      options.body = JSON.stringify(body)
    }
    let response: Response
    try {
      response = await fetch('/api/' + route, options)
    } catch {
      throw new ApiError(0, 'NETWORK_ERROR', '网络连接中断，请刷新核对操作结果')
    }
    const raw: unknown = await response.json().catch(() => null)
    const result = raw && typeof raw === 'object' ? (raw as Partial<Result<T>>) : null
    const status = response.status
    const id =
      response.headers.get('X-Request-Id') || (typeof result?.requestId === 'string' ? result.requestId : '')
    if (response.ok && result?.code === 'OK' && result.data !== undefined && result.requestId === id && id) {
      return result.data
    }
    const fallback =
      status === 401
        ? '请重新登录'
        : status === 403
          ? '当前账号无权执行此操作'
          : '响应异常，请刷新核对操作结果'
    const error =
      typeof result?.code === 'string' && result.code !== 'OK' && typeof result.message === 'string'
        ? new ApiError(status, result.code, result.message, id)
        : new ApiError(status, 'INVALID_RESPONSE', fallback, id)
    if (status === 401 && route !== 'login') onUnauthorized(error)
    throw error
  }
}
