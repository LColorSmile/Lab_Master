import { defineStore } from 'pinia'
import { ref } from 'vue'
import { login as loginApi, logout as logoutApi, getProfile } from '@/api/auth'
import { isValidUserInfo } from '@/constants/accounts'

// 启动时从 localStorage 恢复，同时校验合法性
// 防止有人手动往 localStorage 塞伪造的 userInfo 直接绕过登录
function safeLoad(key) {
  const raw = localStorage.getItem(key)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    localStorage.removeItem(key)
    return null
  }
}

const _rawToken = localStorage.getItem('token') || ''
const _rawUserInfo = safeLoad('userInfo')

// 如果 userInfo 不合法（被篡改 / 非白名单账号），主动清掉
let tokenValue = _rawToken
let userInfoValue = _rawUserInfo
if (_rawUserInfo && !isValidUserInfo(_rawUserInfo)) {
  console.warn('[userStore] 检测到非法 userInfo，已强制清理', _rawUserInfo)
  tokenValue = ''
  userInfoValue = null
  localStorage.removeItem('token')
  localStorage.removeItem('userInfo')
}

export const useUserStore = defineStore('user', () => {
  const token = ref(tokenValue)
  const userInfo = ref(userInfoValue)

  async function login(loginForm) {
    const res = await loginApi(loginForm)
    // 假设后端返回 { token, user }
    token.value = res.data?.token || res.token || ''
    userInfo.value = res.data?.user || res.user || null
    localStorage.setItem('token', token.value)
    localStorage.setItem('userInfo', JSON.stringify(userInfo.value))
    return res
  }

  async function logout() {
    try {
      await logoutApi()
    } catch (e) {
      // 忽略后端登出失败
    }
    resetState()
  }

  async function fetchProfile() {
    const res = await getProfile()
    userInfo.value = res.data || res
    localStorage.setItem('userInfo', JSON.stringify(userInfo.value))
    return userInfo.value
  }

  function resetState() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    localStorage.removeItem('userInfo')
  }

  return { token, userInfo, login, logout, fetchProfile, resetState }
})
