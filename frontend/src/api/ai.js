/**
 * AI 智能服务接口（独立于预约/报修模块的通用 AI 能力）
 * 后端 Controller: AiAssistantController
 */
import request from '@/utils/request'

/**
 * AI 智能问答（多轮对话）
 * POST /api/ai/chat
 * @param {Object} data { message: string, history: [{ role, content }] }
 * @returns {Object} { reply: string, suggestions: [] }
 */
export function aiChat(data, config = {}) {
  return request({ url: '/ai/chat', method: 'post', data, ...config })
}

/**
 * AI 润色预约理由
 * POST /api/ai/polish-purpose
 * @param {Object} data { rawText: string, targetLength?: number }
 * @returns {Object} { polishedText: string, aiPowered: boolean, changed: boolean, tips: string[] }
 */
export function aiPolishPurpose(data) {
  return request({ url: '/ai/polish-purpose', method: 'post', data })
}

/**
 * AI 智能资源推荐（按课程/项目需求匹配设备组合）
 * POST /api/ai/recommend-resources
 * @param {Object} data { requirement: string, categoryIds?: [] }
 * @returns {Object} { equipmentGroups: [], scheduleSuggestions: [] }
 */
export function aiRecommendResources(data) {
  return request({ url: '/ai/recommend-resources', method: 'post', data })
}

/**
 * AI 获取异常告警（预测 + 使用模式分析）
 * GET /api/ai/alerts
 * @returns {Object} { anomalies:[], summary, summaryText?, aiPowered, fromCache }
 */
export function getAiAlerts(params = {}) {
  return request({ url: '/ai/alerts', method: 'get', params })
}

/**
 * 获取预置问答（前端快捷按钮使用，本地直接渲染答案，不消耗 token）
 * GET /api/ai/presets
 * @returns {Array<{question:string,answer:string}>}
 */
export function getAiPresets() {
  return request({ url: '/ai/presets', method: 'get' })
}
