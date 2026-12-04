import { reactive } from 'vue'

const KEY = 'lab-mobile-session'
const saved = uni.getStorageSync(KEY) || {}
export const session = reactive({ token: saved.token || '', user: saved.user || null, visible: true, online: true })
let redirecting = false
export function saveSession(data) {
  session.token = data.token
  session.user = data.user
  uni.setStorageSync(KEY, { token: session.token, user: session.user })
}
export function clearSession() {
  session.token = ''
  session.user = null
  uni.removeStorageSync(KEY)
  uni.$emit('session-cleared')
}
export function requireLogin() {
  if (session.token) return true
  if (!redirecting) {
    redirecting = true
    uni.reLaunch({ url: '/pages/login/index', complete: () => { redirecting = false } })
  }
  return false
}
export function updateUser(user) { saveSession({ token: session.token, user }) }
