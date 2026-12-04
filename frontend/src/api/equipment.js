/**
 * 设备管理相关接口
 * 后端 Controller: EquipmentController / EquipmentCategoryController
 */
import request from '@/utils/request'

// ========== 设备分类 ==========

/**
 * 获取分类列表（全部）
 * GET /api/equipment/categories
 * @returns {Array} [{ id, name, description, createTime }]
 */
export function getCategoryList() {
  return request({ url: '/equipment/categories', method: 'get' })
}

/**
 * 新增分类
 * POST /api/equipment/categories
 * @param {Object} data { name, description }
 */
export function createCategory(data) {
  return request({ url: '/equipment/categories', method: 'post', data })
}

/**
 * 修改分类
 * PUT /api/equipment/categories/:id
 * @param {Number} id
 * @param {Object} data { name, description }
 */
export function updateCategory(id, data) {
  return request({ url: `/equipment/categories/${id}`, method: 'put', data })
}

/**
 * 删除分类
 * DELETE /api/equipment/categories/:id
 * @param {Number} id
 */
export function deleteCategory(id) {
  return request({ url: `/equipment/categories/${id}`, method: 'delete' })
}

// ========== 设备 ==========

/**
 * 分页查询设备列表
 * GET /api/equipment
 * @param {Object} params { page, size, name, categoryId, status }
 * @returns {Object} { records: [], total, current, size }
 */
export function getEquipmentPage(params) {
  return request({ url: '/equipment', method: 'get', params })
}

/**
 * 获取全部设备（下拉选择用）
 * GET /api/equipment/all
 * @returns {Array} [{ id, name, model, categoryId, categoryName, status }]
 */
export function getEquipmentAll() {
  return request({ url: '/equipment/all', method: 'get' })
}

/**
 * 获取设备详情
 * GET /api/equipment/:id
 * @param {Number} id
 */
export function getEquipmentDetail(id) {
  return request({ url: `/equipment/${id}`, method: 'get' })
}

/**
 * 新增设备
 * POST /api/equipment
 * @param {Object} data
 */
export function createEquipment(data) {
  return request({ url: '/equipment', method: 'post', data })
}

/**
 * 修改设备
 * PUT /api/equipment/:id
 * @param {Number} id
 * @param {Object} data
 */
export function updateEquipment(id, data) {
  return request({ url: `/equipment/${id}`, method: 'put', data })
}

/**
 * 删除设备
 * DELETE /api/equipment/:id
 * @param {Number} id
 */
export function deleteEquipment(id) {
  return request({ url: `/equipment/${id}`, method: 'delete' })
}
