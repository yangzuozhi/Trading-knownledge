import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

const service: AxiosInstance = axios.create({ baseURL: '/api', timeout: 30000 })

service.interceptors.request.use((cfg) => {
  const token = localStorage.getItem('campus_token')
  if (token) cfg.headers.Authorization = `Bearer ${token}`
  return cfg
})

service.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      ElMessage.error(body.msg || '请求失败')
      if (body.code === 2001) {
        localStorage.removeItem('campus_token')
        router.push('/login')
      }
      return Promise.reject(new Error(body.msg))
    }
    return body?.data
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      localStorage.removeItem('campus_token')
      ElMessage.error('登录已过期，请重新登录')
      router.push('/login')
    } else if (status === 403) {
      ElMessage.error('该内容仅对学员开放，请用学员账号登录')
    } else {
      ElMessage.error(error.response?.data?.msg || error.message || '网络异常')
    }
    return Promise.reject(error)
  }
)

export function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  return service.get(url, { params }) as unknown as Promise<T>
}
export function post<T>(url: string, data?: unknown, cfg?: AxiosRequestConfig): Promise<T> {
  return service.post(url, data, cfg) as unknown as Promise<T>
}
export function del<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  return service.delete(url, { params }) as unknown as Promise<T>
}
export default service
