import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'
import { authState, clearSession } from '../stores/auth'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '',
  timeout: 30000
})

request.interceptors.request.use((config) => {
  if (authState.token) {
    config.headers.Authorization = `Bearer ${authState.token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload && typeof payload.code !== 'undefined') {
      if (payload.code === 200) {
        return payload.data
      }
      throw new Error(payload.message || '请求失败')
    }
    return payload
  },
  (error) => {
    if (error.response?.status === 401 || error.response?.status === 403) {
      clearSession()
      router.replace('/login')
      ElMessage.error('登录已失效，请重新登录')
      return Promise.reject(error)
    }
    ElMessage.error(error.response?.data?.message || error.message || '网络请求失败')
    return Promise.reject(error)
  }
)

export default request
