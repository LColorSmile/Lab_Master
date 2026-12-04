/**
 * 系统管理接口（黑名单、预约规则、审计日志、数据导出）
 * 后端 Controller: BlacklistController / ReservationRuleController / AuditLogController / ExportController
 */
import request from '@/utils/request'

// ========== 黑名单管理 ==========

/**
 * 分页查询黑名单
 * GET /api/blacklist
 * @param {Object} params { page, size, type: USER|EQUIPMENT, status: ACTIVE|EXPIRED, userId }
 * @returns {Object} { records: [{ id, type, userId, equipmentId, targetName, reason, expireTime, status, createTime, createdByName }], total }
 */
export function getBlacklistPage(params) {
  return request({ url: '/blacklist', method: 'get', params })
}

/**
 * 可拉黑的用户列表（已排除生效中黑名单用户）
 * GET /api/blacklist/available-users
 * @returns {Array} [{ id, username, nickname, role, status }]
 */
export function getAvailableBlacklistUsers() {
  return request({ url: '/blacklist/available-users', method: 'get' })
}

/**
 * 新增黑名单
 * POST /api/blacklist
 * @param {Object} data { type: USER|EQUIPMENT, userId?, equipmentId?, reason, expireTime? }
 * expireTime 留空 = 永久生效，仅 SYS_ADMIN 手动移出
 */
export function createBlacklist(data) {
  return request({ url: '/blacklist', method: 'post', data })
}

/**
 * 删除/移出黑名单
 * DELETE /api/blacklist/:id
 * @param {Number} id
 */
export function deleteBlacklist(id) {
  return request({ url: `/blacklist/${id}`, method: 'delete' })
}

/**
 * 当前登录用户自己的「生效中」黑名单记录（登录弹窗提醒用）
 * GET /api/blacklist/my
 * @returns {Array} [{ id, type, userId, reason, expireTime, createTime, createdByName }]
 * expireTime 为空表示永久生效；无记录时返回空数组
 */
export function getMyBlacklist() {
  return request({ url: '/blacklist/my', method: 'get' })
}

// ========== 黑名单规则配置（v3.8） ==========

/**
 * 获取当前黑名单规则（签到/签退窗口、违约阈值、自动拉黑天数）
 * GET /api/blacklist-rules
 * @returns {Object} { checkinBeforeMinutes, checkinLateMinutes, checkoutWindowMinutes,
 *                     violationLimit, violationWindowDays, enableAutoBlacklist, autoBlacklistDays }
 */
export function getBlacklistRules() {
  return request({ url: '/blacklist-rules', method: 'get' })
}

/**
 * 更新黑名单规则（SYS_ADMIN 独占）
 * PUT /api/blacklist-rules
 * @param {Object} data
 */
export function updateBlacklistRules(data) {
  return request({ url: '/blacklist-rules', method: 'put', data })
}

// ========== 预约规则配置 ==========

/**
 * 获取当前预约规则
 * GET /api/reservation-rules
 * @returns {Object} { maxDailyPerUser, maxDurationHours, maxDaysInAdvance, minCancelHours,
 *                     enableAutoApprove, autoApproveMaxDuration, enableBatch,
 *                     minBatchItems, maxBatchItems, enablePurposePolish }
 */
export function getReservationRules() {
  return request({ url: '/reservation-rules', method: 'get' })
}

/**
 * 更新预约规则
 * PUT /api/reservation-rules
 * @param {Object} data
 */
export function updateReservationRules(data) {
  return request({ url: '/reservation-rules', method: 'put', data })
}

// ========== AI 知识库管理 ==========

export function getAiKnowledgePage(params) {
  return request({ url: '/ai-knowledge', method: 'get', params })
}

export function createAiKnowledge(data) {
  return request({ url: '/ai-knowledge', method: 'post', data })
}

export function updateAiKnowledge(id, data) {
  return request({ url: `/ai-knowledge/${id}`, method: 'put', data })
}

export function toggleAiKnowledge(id, enabled) {
  return request({ url: `/ai-knowledge/${id}/enabled`, method: 'put', data: { enabled } })
}

export function deleteAiKnowledge(id) {
  return request({ url: `/ai-knowledge/${id}`, method: 'delete' })
}

// ========== 审计日志 ==========

/**
 * 分页查询审计日志
 * GET /api/audit-logs
 * @param {Object} params { page, size, userId, action, targetType, targetId, startTime, endTime }
 * @returns {Object} { records: [], total }
 */
export function getAuditLogPage(params) {
  return request({ url: '/audit-logs', method: 'get', params })
}

// ========== 数据导出 ==========

/**
 * 导出统计数据 Excel
 * GET /api/export/statistics
 * @param {Object} params { days: number }
 */
export function exportStatistics(params) {
  return request({ url: '/export/statistics', method: 'get', params, responseType: 'blob' })
}

/**
 * 导出预约记录 Excel
 * GET /api/export/reservations
 * @param {Object} params { status, startTime, endTime }
 */
export function exportReservations(params) {
  return request({ url: '/export/reservations', method: 'get', params, responseType: 'blob' })
}

/**
 * 导出审计日志 Excel
 * GET /api/export/audit-logs
 * @param {Object} params { action, startTime, endTime }
 */
export function exportAuditLogs(params) {
  return request({ url: '/export/audit-logs', method: 'get', params, responseType: 'blob' })
}
