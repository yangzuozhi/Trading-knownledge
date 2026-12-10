import { get, post } from '@/utils/request'

export interface ProcessTask {
  id: number
  materialId: number
  taskType: string
  resultJson: string | null
  status: string
  confirmor: number | null
}

export function listAgentTasks(taskType?: string) {
  return get<ProcessTask[]>('/agent-tasks', { taskType })
}

export function createAgentTask(materialId: number, taskType: string) {
  return post<{ taskId: number }>(`/agent-tasks/materials/${materialId}/${taskType}`)
}

export function confirmAgentTask(id: number) {
  return post<ProcessTask>(`/agent-tasks/${id}/confirm`)
}

export function rejectAgentTask(id: number) {
  return post<void>(`/agent-tasks/${id}/reject`)
}
