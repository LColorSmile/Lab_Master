/**
 * 数据统计相关接口
 * 后端 Controller: StatisticsController
 */
import request from '@/utils/request'

/**
 * 工作台概览数据
 * GET /api/statistics/overview
 * @returns {Object}
 * {
 *   equipmentTotal: number,        // 设备总数
 *   equipmentWorking: number,      // 在用数量
 *   equipmentFault: number,         // 故障数量
 *   reservationToday: number,       // 今日预约数
 *   reservationPending: number,    // 待审批预约
 *   repairOpen: number,            // 未完成报修
 *   repairMonth: number            // 本月报修
 * }
 */
export function getOverview() {
  return request({ url: '/statistics/overview', method: 'get' })
}

/**
 * 预约趋势（近 N 天）
 * GET /api/statistics/reservation-trend
 * @param {Object} params { days: number = 30 }
 * @returns {Object} { dates: [], counts: [] }
 */
export function getReservationTrend(params) {
  return request({ url: '/statistics/reservation-trend', method: 'get', params })
}

/**
 * 报修趋势
 * GET /api/statistics/repair-trend
 * @param {Object} params { days: number = 30 }
 * @returns {Object} { dates: [], counts: [] }
 */
export function getRepairTrend(params) {
  return request({ url: '/statistics/repair-trend', method: 'get', params })
}

/**
 * 设备分类占比
 * GET /api/statistics/equipment-category
 * @returns {Array} [{ name, value }]
 */
export function getEquipmentCategoryStats() {
  return request({ url: '/statistics/equipment-category', method: 'get' })
}

/**
 * 报修状态分布
 * GET /api/statistics/repair-status
 * @returns {Array} [{ name, value }]
 */
export function getRepairStatusStats() {
  return request({ url: '/statistics/repair-status', method: 'get' })
}

/**
 * 高频预约设备 Top10
 * GET /api/statistics/top-equipment
 * @returns {Array} [{ id, name, count }]
 */
export function getTopEquipment(params) {
  return request({ url: '/statistics/top-equipment', method: 'get', params })
}
