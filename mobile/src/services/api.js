import { session, clearSession, requireLogin } from './session'

let defaultBase = 'http://127.0.0.1:8080/api'
// #ifdef H5
defaultBase = '/api'
// #endif
export const API_BASE = (import.meta.env.VITE_API_BASE_URL || defaultBase).replace(/\/$/, '')

// 统一处理 HTTP 错误和 HTTP 200 中的业务错误；写操作不自动重试。
export function request(path, { method = 'GET', data, public: isPublic = false, timeout = 20000 } = {}) {
  const sentToken = session.token
  return new Promise((resolve, reject) => {
    if (!isPublic && !sentToken) {
      requireLogin()
      reject(new Error('请先登录'))
      return
    }
    uni.request({
      url: API_BASE + path, method, data, timeout,
      header: { 'Content-Type': 'application/json', ...(!isPublic ? { Authorization: `Bearer ${sentToken}` } : {}) },
      success(res) {
        if (!isPublic && sentToken !== session.token) { reject(new Error('账号已切换，请重新加载')); return }
        const body = res.data
        if (res.statusCode === 401 || body?.code === 401) {
          if (!isPublic) { clearSession(); requireLogin() }
          reject(new Error(body?.message || '登录已过期，请重新登录'))
        } else if (res.statusCode >= 200 && res.statusCode < 300 && body?.code === 200) {
          resolve(body.data)
        } else {
          reject(new Error(body?.message || (res.statusCode === 403 ? '没有操作权限' : '请求失败，请稍后重试')))
        }
      },
      fail() { reject(new Error('无法连接服务，请检查网络和后端是否已启动')) }
    })
  })
}
export const get = (url, data) => request(url, { data })
export const post = (url, data) => request(url, { method: 'POST', data })
export const put = (url, data) => request(url, { method: 'PUT', data })
