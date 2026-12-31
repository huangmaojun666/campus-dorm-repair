import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import type { components } from './openapi'

export type ApiErrorPayload = components['schemas']['ApiError']
export type FieldError = components['schemas']['FieldError']

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 不自动附加 CSRF 请求头（仅公开读接口使用）。 */
    skipCsrf?: boolean
    /** 401 时不触发全局重新登录跳转。 */
    skipAuthRedirect?: boolean
    csrfRetried?: boolean
  }
}

/** 与后端 ApiError 同构的失败对象；Mock 也抛出它，界面处理方式一致。 */
export class ApiFailure extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: FieldError[]

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiFailure'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

export const api = axios.create({ baseURL: '/api/v1', withCredentials: true, timeout: 15000 })

const WRITE_METHODS = new Set(['post', 'put', 'patch', 'delete'])
type CsrfToken = components['schemas']['CsrfTokenResponse']

let csrf: CsrfToken | null = null
let csrfPending: Promise<CsrfToken | null> | null = null

/** 取得当前会话的 CSRF 头名与令牌，并缓存到下次重置。 */
export async function fetchCsrf(force = false): Promise<CsrfToken | null> {
  if (!force && csrf) return csrf
  if (!csrfPending) {
    csrfPending = api
      .get<CsrfToken>('/auth/csrf', { skipAuthRedirect: true })
      .then((response) => {
        csrf = response.data
        return csrf
      })
      .catch(() => null)
      .finally(() => {
        csrfPending = null
      })
  }
  return csrfPending
}

export function resetCsrf(): void {
  csrf = null
}

type UnauthorizedListener = () => void
const unauthorizedListeners = new Set<UnauthorizedListener>()

/** 受保护接口返回 401 时通知应用清理会话并引导重新登录。 */
export function onUnauthorized(listener: UnauthorizedListener): () => void {
  unauthorizedListeners.add(listener)
  return () => {
    unauthorizedListeners.delete(listener)
  }
}

function notifyUnauthorized(): void {
  unauthorizedListeners.forEach((listener) => listener())
}

api.interceptors.request.use(async (config: InternalAxiosRequestConfig) => {
  const method = (config.method ?? 'get').toLowerCase()
  if (WRITE_METHODS.has(method) && !config.skipCsrf) {
    const token = await fetchCsrf()
    if (token) config.headers.set(token.headerName, token.token)
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiErrorPayload>) => {
    const config = error.config as InternalAxiosRequestConfig | undefined
    const payload = error.response?.data
    if (error.response?.status === 403 && payload?.code === 'CSRF_INVALID' && config && !config.csrfRetried) {
      config.csrfRetried = true
      resetCsrf()
      const token = await fetchCsrf(true)
      if (token) {
        config.headers.set(token.headerName, token.token)
        return api.request(config)
      }
    }
    if (error.response?.status === 401 && config && !config.skipAuthRedirect) {
      notifyUnauthorized()
    }
    return Promise.reject(error)
  },
)

/** 把 Axios 错误或 Mock 失败对象统一转换为 ApiFailure。 */
export function toApiFailure(error: unknown): ApiFailure | null {
  if (error instanceof ApiFailure) return error
  if (axios.isAxiosError(error)) {
    const payload = error.response?.data as ApiErrorPayload | undefined
    const status = error.response?.status ?? 0
    if (payload && typeof payload === 'object' && 'code' in payload) {
      return new ApiFailure(status, payload.code, payload.message ?? '', payload.fieldErrors ?? [])
    }
    if (status === 0) return new ApiFailure(0, 'NETWORK_ERROR', '')
    return new ApiFailure(status, `HTTP_${status}`, '')
  }
  return null
}

const ERROR_TEXT: Record<string, string> = {
  VALIDATION_ERROR: '请检查填写内容',
  MALFORMED_REQUEST: '请求格式不正确',
  UNAUTHENTICATED: '登录已失效，请重新登录',
  FORBIDDEN: '没有权限执行该操作',
  CSRF_INVALID: '页面已过期，请刷新后重试',
  RESOURCE_NOT_FOUND: '资源不存在或不可见',
  VERSION_CONFLICT: '工单已更新，请刷新后重试',
  ROUND_CONFLICT: '工单轮次已变化，请刷新后重试',
  INVALID_STATE: '当前状态不允许该操作',
  DUPLICATE_SUBMISSION: '请勿重复提交',
  DUPLICATE_LOCATION: '编号已存在',
  ALREADY_RATED: '该工单已评价',
  PAYLOAD_TOO_LARGE: '照片超过 5 MiB',
  UNSUPPORTED_MEDIA_TYPE: '仅支持 JPG 或 PNG 图片',
  NOT_IMPLEMENTED: '服务暂未开放',
  NETWORK_ERROR: '网络异常，请检查连接',
  HTTP_401: '登录已失效，请重新登录',
  HTTP_403: '没有权限执行该操作',
  HTTP_404: '资源不存在或不可见',
  HTTP_409: '工单状态已变化，请刷新后重试',
  HTTP_413: '照片超过 5 MiB',
  HTTP_415: '仅支持 JPG 或 PNG 图片',
  HTTP_500: '服务暂时不可用',
  HTTP_501: '服务暂未开放',
}

/** 把失败转换为界面可直接展示的简短文字。 */
export function toErrorMessage(error: unknown, fallback = '操作失败，请稍后重试'): string {
  const failure = toApiFailure(error)
  if (!failure) return fallback
  return ERROR_TEXT[failure.code] ?? (failure.message || fallback)
}

/** 提取字段错误，键为接口字段名。 */
export function fieldErrorsOf(error: unknown): Record<string, string> {
  const failure = toApiFailure(error)
  const result: Record<string, string> = {}
  if (!failure) return result
  for (const item of failure.fieldErrors) {
    if (item.field && !result[item.field]) result[item.field] = ERROR_TEXT[item.message] ?? item.message
  }
  return result
}

/** 是否属于「工单已变化，需要刷新」的冲突。 */
export function isConflict(error: unknown): boolean {
  const failure = toApiFailure(error)
  if (!failure) return false
  return failure.status === 409 || failure.code === 'VERSION_CONFLICT' || failure.code === 'ROUND_CONFLICT'
}
