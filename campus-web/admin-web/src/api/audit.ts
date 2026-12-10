import { get, post } from '@/utils/request'

export interface AuditLogItem {
  id: number
  biz_type: string
  biz_id: number
  action: string
  reason: string | null
  auditor: number
  create_time: string
}

export function auditQueue(limit = 50) {
  return get<Record<string, unknown>[]>('/audit/queue', { limit })
}

export function claimAudit(id: number) {
  return post<void>(`/audit/material/${id}/claim`)
}

export function passAudit(id: number) {
  return post<void>(`/audit/material/${id}/pass`)
}

export function rejectAudit(id: number, reason: string) {
  return post<void>(`/audit/material/${id}/reject?reason=${encodeURIComponent(reason)}`)
}

export function resubmit(id: number) {
  return post<void>(`/audit/material/${id}/resubmit`)
}

export function auditHistory(id: number) {
  return get<AuditLogItem[]>(`/audit/material/${id}/history`)
}
