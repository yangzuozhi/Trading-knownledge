import { get, post } from '@/utils/request'

export interface ChapterSug {
  title: string
  duration: number | null
}

export interface Suggestion {
  title: string
  description: string
  mainAttr: string
  auxAttrs: string[]
  difficulty: string
  roles: string[]
  duration: number | null
  chapters: ChapterSug[]
  engine: string
  sourceMaterialId: number
  textbookId?: number
}

export interface CreationTask {
  id: number
  materialId: number
  materialTitle: string
  fileType: string
  status: string
  result: Suggestion | null
}

/** 触发智能体创作：选素材 → 生成教材建议 */
export function compose(materialId: number) {
  return post<{ taskId: number }>('/creation/compose', { materialId })
}

/** 创作任务列表（含建议内容） */
export function listCreationTasks() {
  return get<CreationTask[]>('/creation/tasks')
}

/** 确认入库：按（可编辑的）建议创建教材草稿 */
export function confirmCreation(taskId: number, suggestion: Suggestion) {
  return post<{ textbookId: number }>(`/creation/${taskId}/confirm`, { suggestion })
}

/** 放弃建议 */
export function rejectCreation(taskId: number) {
  return post<void>(`/creation/${taskId}/reject`)
}

// ==================== 创作工坊：演说词 / 配音 / 讲解视频 ====================

import { del } from '@/utils/request'

/** 音色 */
export interface VoiceOpt {
  id: string
  name: string
  gender: string
  tag: string
  desc: string
}

/** 素材解析预览 */
export interface ParsePreview {
  materialId: number
  materialTitle: string
  sourceType: string
  docKind: string
  detected: string
  reason: string
  pageCount: number
  /** 视频素材：原片秒数 */
  duration?: number
  /** 视频素材：是否含音轨 */
  hasAudio?: boolean
  pages: { no: number; title: string; chars: number; bullets: string[] }[]
}

/** 创作作品 */
export interface CreationWork {
  id: number
  workNo: string
  materialId: number
  materialTitle: string
  title: string
  sourceType: string
  docKind?: string
  detected?: string
  renderMode: string
  scriptSource: string
  /** 识别说明（引擎回传） */
  reason?: string
  voice?: string
  rate?: string
  wantVideo: number
  wantAudio: number
  wantPpt: number
  status: string
  progress: number
  stageText?: string
  pageCount: number
  durationSec: number
  videoUrl?: string
  audioUrl?: string
  pptUrl?: string
  /** 视频解读：文字稿下载地址 */
  transcriptUrl?: string
  /** 视频解读：摘要 */
  summary?: string
  /** 视频解读：关键词（逗号分隔） */
  keywords?: string
  coverUrl?: string
  errorMsg?: string
  createTime: string
}

/** 作品分段：逐页演说词与配音 */
export interface CreationSegment {
  id: number
  workId: number
  pageNo: number
  title?: string
  script?: string
  audioUrl?: string
  imageUrl?: string
  durationMs: number
}

export interface CreateStudioPayload {
  materialId: number
  renderMode?: string
  scriptSource?: string
  voice?: string
  rate?: string
  wantVideo?: boolean
  wantAudio?: boolean
  wantPpt?: boolean
}

export function studioPreview(materialId: number) {
  return get<ParsePreview>(`/creation/preview/${materialId}`)
}

export function studioCreate(payload: CreateStudioPayload) {
  return post<CreationWork>('/creation/works', payload)
}

export function studioWorks(params: { page?: number; size?: number; keyword?: string; status?: string }) {
  return get<{ records: CreationWork[]; total: number; current: number; size: number }>(
    '/creation/works', params
  )
}

export function studioDetail(id: number) {
  return get<{ work: CreationWork; segments: CreationSegment[] }>(`/creation/works/${id}`)
}

export function studioDelete(id: number) {
  return del<void>(`/creation/works/${id}`)
}

export function studioRetry(id: number) {
  return post<CreationWork>(`/creation/works/${id}/retry`)
}

export function studioVoices() {
  return get<VoiceOpt[]>('/creation/voices')
}
