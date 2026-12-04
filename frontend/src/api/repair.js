/**
 * 设备报修相关接口（含 AI 智能诊断）
 * 后端 Controller: RepairController
 */
import request from '@/utils/request'

/**
 * 分页查询报修工单
 * GET /api/repairs
 * @param {Object} params { page, size, equipmentId, status, priority }
 * @returns {Object} { records: [], total, current, size }
 */
export function getRepairPage(params) {
  return request({ url: '/repairs', method: 'get', params })
}

/**
 * 获取工单详情
 * GET /api/repairs/:id
 * @param {Number} id
 */
export function getRepairDetail(id) {
  return request({ url: `/repairs/${id}`, method: 'get' })
}

/**
 * 发起报修
 * POST /api/repairs
 * @param {Object} data { equipmentId, title, description, priority, images }
 */
export function createRepair(data) {
  return request({ url: '/repairs', method: 'post', data })
}

/**
 * 更新工单状态
 * PUT /api/repairs/:id/status
 * @param {Number} id
 * @param {Object} data { status, remark } status: PENDING / PROCESSING / DONE / CLOSED
 */
export function updateRepairStatus(id, data) {
  return request({ url: `/repairs/${id}/status`, method: 'put', data })
}

/**
 * 维修员接单
 * POST /api/repairs/:id/assign
 * @param {Number} id
 */
export function assignRepair(id) {
  return request({ url: `/repairs/${id}/assign`, method: 'post' })
}

// 工单评价接口已于 v3.8.8 下线（前端入口一并移除）。
// 后端 POST /repairs/{id}/evaluate 仍保留但不再有调用方；
// 表字段 evaluate_score / evaluate_comment / evaluated 也没有删除，历史数据还在。
// 如要彻底清理，需同步删 Controller 端点、Service#evaluate 与表字段。

// ========== AI 智能诊断 ==========

/**
 * AI 智能故障诊断
 * POST /api/repairs/ai/diagnose
 * @param {Object} data { equipmentId, description: string, images?: [] }
 * @returns {Object} { possibleCauses: [], suggestions: [], summary: string }
 */
export function aiDiagnose(data) {
  return request({ url: '/repairs/ai/diagnose', method: 'post', data })
}
