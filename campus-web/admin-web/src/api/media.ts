import { get } from '@/utils/request'

/** 素材浏览票据：contentUrl 直连原件，previewUrl 为 Office 转 PDF 后的预览地址 */
export interface MaterialTickets {
  materialId: number
  fileName: string
  ext: string
  mime: string
  size?: number
  /** false 表示原件文件缺失（历史导入样本），仅有信息可看 */
  hasFile?: boolean
  reason?: string
  contentUrl?: string
  previewUrl?: string
  convertible: boolean
}

/** 作品讲义票据 */
export interface WorkTickets {
  workId: number
  pptUrl?: string
  ext: string
  convertible: boolean
  previewUrl?: string
}

export function materialTickets(id: number) {
  return get<MaterialTickets>(`/media/material/${id}/tickets`)
}

export function workTickets(id: number) {
  return get<WorkTickets>(`/media/work/${id}/tickets`)
}

/** 教材浏览票据：hasFile=false 表示该教材暂无可预览原件（音视频类未上传），前端降级为阅读视图 */
export interface TextbookTickets {
  textbookId: number
  title: string
  contentType: string
  hasFile: boolean
  fileName?: string
  ext?: string
  mime?: string
  /** self = 教材自己的原件；material = 回退到来源素材原件 */
  source?: 'self' | 'material'
  sourceMaterialId?: number | null
  contentUrl?: string
  previewUrl?: string
  convertible: boolean
  /** 无原件时的说明文案 */
  reason?: string
}

export function textbookTickets(id: number) {
  return get<TextbookTickets>(`/media/textbook/${id}/tickets`)
}

/** 原件下载地址（同一张票据，追加 dl=1 让服务端带 attachment 头） */
export function downloadHref(url: string) {
  return url + (url.includes('?') ? '&' : '?') + 'dl=1'
}

/** 教师课件浏览票据 */
export interface CoursewareTickets {
  coursewareId: number
  title: string
  fileName: string
  ext: string
  mime?: string
  size?: number
  hasFile: boolean
  reason?: string
  contentUrl?: string
  previewUrl?: string
  convertible: boolean
}

export function coursewareTickets(id: number) {
  return get<CoursewareTickets>(`/media/courseware/${id}/tickets`)
}
