/**
 * 预约管理相关接口（含 AI 智能预约）
 * 后端 Controller: ReservationController
 */
import request from '@/utils/request'

/**
 * 分页查询预约记录
 * GET /api/reservations
 * @param {Object} params { page, size, equipmentId, status, startTime, endTime }
 * @returns {Object} { records: [], total, current, size }
 */
export function getReservationPage(params) {
  return request({ url: '/reservations', method: 'get', params })
}

/**
 * 获取我的预约
 * GET /api/reservations/my
 * @param {Object} params { page, size }
 */
export function getMyReservations(params) {
  return request({ url: '/reservations/my', method: 'get', params })
}

/**
 * 获取我的「预约通过」通知（登录后弹窗提醒用）
 * GET /api/reservations/my/notices
 * @returns {Array} [{ id, startTime, endTime, approvedTime, userName, equipmentName }]
 */
export function getMyApprovalNotices() {
  return request({ url: '/reservations/my/notices', method: 'get' })
}

/**
 * 发起预约
 * POST /api/reservations
 * @param {Object} data { equipmentId, startTime, endTime, purpose }
 */
export function createReservation(data) {
  return request({ url: '/reservations', method: 'post', data })
}

/**
 * 取消预约
 * POST /api/reservations/:id/cancel
 * @param {Number} id
 */
export function cancelReservation(id) {
  return request({ url: `/reservations/${id}/cancel`, method: 'post' })
}

/**
 * 审批预约（管理员）
 * POST /api/reservations/:id/approve
 * @param {Number} id
 * @param {Object} data { approved, remark }
 */
export function approveReservation(id, data) {
  return request({ url: `/reservations/${id}/approve`, method: 'post', data })
}

// ========== AI 智能预约 ==========

/**
 * AI 智能推荐设备 + 时间
 * POST /api/reservations/ai/suggest
 * @param {Object} data { requirement: string } 用户自然语言描述需求
 * @returns {Object} { equipmentSuggestions: [], timeSuggestions: [], summary: string }
 */
export function aiSuggest(data) {
  return request({ url: '/reservations/ai/suggest', method: 'post', data })
}

// ========== 批量预约 & 改签 ==========

/**
 * 课程/项目批量预约
 * POST /api/reservations/batch
 * @param {Object} data
 * {
 *   batchTitle: string,         // 批量预约标题（如：XX 课程第 3 周实验）
 *   reservations: [             // 多条预约
 *     { equipmentId, startTime, endTime, purpose }
 *   ]
 * }
 */
export function batchCreateReservation(data) {
  return request({ url: '/reservations/batch', method: 'post', data })
}

/**
 * 改签预约（修改时间/设备）
 * POST /api/reservations/:id/reschedule
 * @param {Number} id
 * @param {Object} data { newStartTime, newEndTime, reason }
 */
export function rescheduleReservation(id, data) {
  return request({ url: `/reservations/${id}/reschedule`, method: 'post', data })
}

export function getReservationGroup(id) {
  return request({ url: `/reservations/${id}/group`, method: 'get' })
}

export function rescheduleReservationGroup(id, data) {
  return request({ url: `/reservations/${id}/group/reschedule`, method: 'post', data })
}

// ========== 履约：签到 / 签退（v3.8） ==========

/**
 * 履约签到
 * POST /api/reservations/:id/check-in
 * 允许区间由黑名单规则决定：开始前 N 分钟 ~ 开始后 N 分钟
 * @param {Number} id
 */
export function checkInReservation(id) {
  return request({ url: `/reservations/${id}/check-in`, method: 'post' })
}

/**
 * 履约签退
 * POST /api/reservations/:id/check-out
 * 必须在结束时间后 N 分钟内完成，逾期由定时任务判定为违约
 * @param {Number} id
 */
export function checkOutReservation(id) {
  return request({ url: `/reservations/${id}/check-out`, method: 'post' })
}

// ========== 日历视图 ==========

/**
 * 获取预约日历数据（热力图/月视图）
 * GET /api/reservations/calendar
 * @param {Object} params { startDate, endDate, equipmentId? }
 * @returns {Array} [{ date, count, items: [] }]
 */
export function getReservationCalendar(params) {
  return request({ url: '/reservations/calendar', method: 'get', params })
}
