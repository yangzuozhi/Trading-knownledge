import { get, post, put } from '@/utils/request'
import type { Page } from './auth'

export interface Textbook {
  id: number
  title: string
  description: string | null
  contentType: string
  difficulty: string
  viewPermission: string
  accessPassword: string | null
  fileUrl: string | null
  duration: number | null
  sourceMaterialId: number | null
  mainAttr: string
  status: number
}

export interface TextbookDetail {
  textbook: Textbook
  roles: string[]
  attrs: string[]
}

export function pageTextbooks(params: {
  page?: number
  size?: number
  mainAttr?: string
  roleCode?: string
  difficulty?: string
  status?: number
}) {
  return get<Page<Textbook>>('/textbooks', params)
}

export function textbookDetail(id: number) {
  return get<TextbookDetail>(`/textbooks/${id}`)
}

export function editTextbook(
  id: number,
  payload: { patch: Partial<Textbook>; roles: string[]; auxAttrs: string[] }
) {
  return put<void>(`/textbooks/${id}`, payload)
}

export function publishTextbook(id: number) {
  return post<void>(`/textbooks/${id}/publish`)
}

export function offlineTextbook(id: number) {
  return post<void>(`/textbooks/${id}/offline`)
}

/** ---------------- 备课中心（教练/讲师备课视角） ---------------- */

export interface WorkbenchItem {
  id: number
  title: string
  description: string | null
  contentType: string
  difficulty: string
  mainAttr: string
  duration: number | null
  status: number
  creator: number
  creatorName?: string
  createTime?: string
  sourceMaterialId: number | null
  sourceMaterialTitle: string | null
  sourceLibraryName: string | null
  chapterCount: number
  roles: string[]
  attrs: string[]
}

export interface WorkbenchResp {
  records: WorkbenchItem[]
  total: number
  draftCount: number
  onlineCount: number
}

export interface ChapterItem {
  id?: number
  title: string
  duration: number | null
  contentUrl?: string | null
  sortNo?: number
}

export interface OutlineResp {
  textbook: Textbook
  roles: string[]
  attrs: string[]
  chapters: ChapterItem[]
}

export function textbookWorkbench(params: { mine?: boolean; status?: number; page?: number; size?: number }) {
  return get<WorkbenchResp>('/textbooks/workbench', params)
}

export function textbookOutline(id: number) {
  return get<OutlineResp>(`/textbooks/${id}/outline`)
}

export function saveLesson(
  id: number,
  body: {
    textbook: Partial<Textbook>
    roles: string[]
    auxAttrs: string[]
    chapters: { title: string; duration: number | null }[]
  }
) {
  return put<void>(`/textbooks/${id}/lesson`, body)
}
