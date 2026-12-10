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
    // 后端统一 R<T>: { code, msg, data }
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
    // 主动中断（暂停/取消上传）不弹错，由业务层处理
    if (axios.isCancel(error) || error?.code === 'ERR_CANCELED' || error?.name === 'AbortError') {
      return Promise.reject(error)
    }
    const status = error.response?.status
    // 公开页面（自助注册）不做登录跳转
    const isPublicPage = ['/register'].some((p) => location.hash.startsWith('#' + p))
    if (status === 401 && !isPublicPage) {
      localStorage.removeItem('campus_token')
      ElMessage.error('登录已过期，请重新登录')
      router.push('/login')
    } else if (status === 403) {
      ElMessage.error('无权访问该资源')
    } else {
      ElMessage.error(error.response?.data?.msg || error.message || '网络异常')
    }
    return Promise.reject(error)
  }
)

/** 响应拦截器已把 R<T> 拆包为 data，故此处显式断言返回类型 */
export function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  return service.get(url, { params }) as unknown as Promise<T>
}
export function post<T>(url: string, data?: unknown, cfg?: AxiosRequestConfig): Promise<T> {
  return service.post(url, data, cfg) as unknown as Promise<T>
}
export function put<T>(url: string, data?: unknown): Promise<T> {
  return service.put(url, data) as unknown as Promise<T>
}
export function del<T>(url: string): Promise<T> {
  return service.delete(url) as unknown as Promise<T>
}
export default service
