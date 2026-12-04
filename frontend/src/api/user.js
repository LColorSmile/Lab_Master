/**
 * 用户管理相关接口（SYS_ADMIN 专属）
 * 后端 Controller: UserController
 */
import request from '@/utils/request'

/**
 * 分页查询用户列表
 * GET /api/users
 * @param {Object} params { page, size, username, role, status }
 * @returns {Object} { records: [], total, current, size }
 */
export function getUserPage(params) {
  return request({ url: '/users', method: 'get', params })
}

/**
 * 新增用户
 * POST /api/users
 * @param {Object} data { username, password, nickname, role, email, phone }
 */
export function createUser(data) {
  return request({ url: '/users', method: 'post', data })
}

/**
 * 修改用户信息
 * PUT /api/users/:id
 * @param {Number} id
 * @param {Object} data { nickname, role, email, phone, status }
 */
export function updateUser(id, data) {
  return request({ url: `/users/${id}`, method: 'put', data })
}

/**
 * 删除用户
 * DELETE /api/users/:id
 * @param {Number} id
 */
export function deleteUser(id) {
  return request({ url: `/users/${id}`, method: 'delete' })
}

/**
 * 重置用户密码
 * PUT /api/users/:id/reset-password
 * @param {Number} id
 * @param {Object} data { newPassword }
 */
export function resetPassword(id, data) {
  return request({ url: `/users/${id}/reset-password`, method: 'put', data })
}

/**
 * 启用/禁用用户
 * PUT /api/users/:id/status
 * @param {Number} id
 * @param {Object} data { status: 'ACTIVE' | 'DISABLED' }
 */
export function updateUserStatus(id, data) {
  return request({ url: `/users/${id}/status`, method: 'put', data })
}
