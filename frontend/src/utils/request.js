import axios from 'axios'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import router from '@/router'

const request = axios.create({
  baseURL: '/api',
  timeout: 60000
})

// 请求拦截器：自动注入 token
request.interceptors.request.use(
  (config) => {
    const userStore = useUserStore()
    if (userStore.token) {
      config.headers['Authorization'] = `Bearer ${userStore.token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// 响应拦截器：自动解包 Result.data + 统一错误处理
request.interceptors.response.use(
  (response) => {
    // 如果是 Blob/ArrayBuffer 类型（文件下载），返回完整 response（包含 headers）
    if (response.config.responseType === 'blob' || response.config.responseType === 'arraybuffer') {
      return response
    }
    const body = response.data
    // 后端统一返回 Result { code, message, data }，code === 200 表示成功
    if (body && body.code === 200) {
      return body.data
    }
    // 业务层错误（code !== 200），弹出提示并 reject
    ElMessage.error(body?.message || '请求失败')
    return Promise.reject(body)
  },
  (error) => {
    const status = error.response?.status
    const msg = error.response?.data?.message || error.message

    if (status === 401) {
      const userStore = useUserStore()
      userStore.resetState()
      ElMessage.error('登录已过期，请重新登录')
      router.push('/login')
    } else if (status === 403) {
      ElMessage.error('没有操作权限')
    } else if (status === 500) {
      ElMessage.error('服务器内部错误')
    } else {
      ElMessage.error(msg || '请求失败')
    }
    return Promise.reject(error)
  }
)

export default request
