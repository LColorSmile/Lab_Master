import request from '@/utils/request'

export function askAdminAssistant(question, days) {
  return request({ url: '/admin-assistant/ask', method: 'post', data: { question, days }, timeout: 60000 })
}

export function getAdminAssistantCandidates() {
  return request({ url: '/admin-assistant/candidates', method: 'get' })
}

export function confirmCandidateBlacklist(userId) {
  return request({ url: `/admin-assistant/candidates/${userId}/blacklist`, method: 'post' })
}
