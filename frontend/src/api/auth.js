/**
 * 认证相关接口
 * 后端 Controller: AuthController
 */
import request from '@/utils/request'

/**
 * 用户登录
 * POST /api/auth/login
 * @param {Object} data { username, password }
 * @returns {Object} { token, user: { id, username, nickname, role, avatar } }
 */
export function login(data) {
  return request({ url: '/auth/login', method: 'post', data })
}

/**
 * 用户登出
 * POST /api/auth/logout
 */
export function logout() {
  return request({ url: '/auth/logout', method: 'post' })
}

/**
 * 用户注册
 * POST /api/auth/register
 * @param {Object} data { phone, password, nickname? }
 */
export function register(data) {
  return request({ url: '/auth/register', method: 'post', data })
}

/**
 * 忘记密码：验证身份 + 重置密码
 * POST /api/auth/forgot-password
 * @param {Object} data { username, phone, newPassword? }
 *   - 不带 newPassword → 仅验证账号+手机号是否匹配
 *   - 带 newPassword → 验证通过后重置密码
 */
export function verifyAndReset(data) {
  return request({ url: '/auth/forgot-password', method: 'post', data })
}

/**
 * 获取当前用户信息
 * GET /api/auth/profile
 * @returns {Object} { id, username, nickname, role, avatar, email, phone }
 */
export function getProfile() {
  return request({ url: '/auth/profile', method: 'get' })
}

/**
 * 更新当前用户资料（昵称、邮箱）
 * PUT /api/auth/profile
 * @param {Object} data { nickname?, email? }
 */
export function updateProfile(data) {
  return request({ url: '/auth/profile', method: 'put', data })
}
