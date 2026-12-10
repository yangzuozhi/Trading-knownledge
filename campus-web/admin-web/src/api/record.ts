import { get, post, del } from '@/utils/request'

export interface RecordItem {
  id: number
  sessionNo: string
  title: string
  recordMode: string
  textbookId: number | null
  textbookTitle?: string
  libraryId: number | null
  libraryName?: string
  dhConfigId: number | null
  chunkCount: number
  duration: number
  status: 'RECORDING' | 'PAUSED' | 'UPLOADED' | 'FAILED'
  videoId: number | null
  videoStatus?: string
  playUrl?: string
  hasSubtitle?: number
  materialId?: number | null
  operatorName?: string
  createTime?: string
  script?: string
}

export interface DigitalHuman {
  id: number
  figureCode: string
  figureName: string
  layout: string
  scale: string
  actionMode: string
}

export interface RecordStat {
  totalSessions: number
  totalSeconds: number
  recording: number
  uploaded: number
  archived: number
}

export interface RecordWorkbench {
  records: RecordItem[]
  stat: RecordStat
  digitalHumans: DigitalHuman[]
}

export function recordWorkbench(params?: { mine?: boolean; status?: string }) {
  return get<RecordWorkbench>('/record/workbench', params)
}

export function startRecord(body: Record<string, unknown>) {
  return post<{ sessionId: number; sessionNo: string; tips: string }>('/record/start', body)
}

export function recordHeartbeat(id: number, body: { chunkCount?: number; duration?: number; state?: string }) {
  return post<void>(`/record/${id}/heartbeat`, body)
}

export function completeRecord(id: number, body: { rawUrl?: string; duration?: number }) {
  return post<{ videoId: number; next: string }>(`/record/${id}/complete`, body)
}

export function transcodeVideo(id: number) {
  return post<void>(`/record/video/${id}/transcode`)
}

export function archiveVideo(id: number) {
  return post<{ materialId: number; libraryId: number }>(`/record/video/${id}/archive`)
}

export function deleteRecord(id: number) {
  return del<void>(`/record/${id}`)
}

export interface MyVideo {
  id: number
  title: string
  recordMode: string
  auditStatus: string
  duration: number | null
  playUrl: string | null
}

export function myVideos() {
  return get<MyVideo[]>('/record/videos')
}
