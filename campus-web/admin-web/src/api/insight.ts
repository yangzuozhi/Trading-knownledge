import { get, post } from '@/utils/request'

/** 六维拆解：单维结果 */
export interface DimBreakdown {
  code: string
  name: string
  desc: string
  score: number
  involved: boolean
  hits: string[]
  what: string
  action: string
  deliverable: string
}

/** 素材简要信息 */
export interface InsightMaterial {
  id: number
  title: string
  fileType: string
  fileSize: number
  remark?: string
  auditStatus: string
  mainAttr?: string
  level?: string
  libraryId?: number
}

/** 学习 + 拆解结果 */
export interface MaterialInsight {
  id?: number
  materialId: number
  analyzed: boolean
  analyzeTime?: string
  engine?: string
  summary: string
  keyPoints: string[]
  audience: string
  useScene: string
  mainAttr: string
  auxAttrs: string[]
  level: string
  coverage: Record<string, number>
  dims: DimBreakdown[]
  tags: string[]
  teachable: number
  textbookHint: string
  readTime: number
  material: InsightMaterial
}

export interface DimStat {
  code: string
  name: string
  desc: string
  count: number
  percent: number
  avgScore: number
  weak: boolean
}

export interface InsightOverview {
  materialTotal: number
  analyzedTotal: number
  pendingTotal: number
  avgTeachable: number
  dimStat: DimStat[]
  levelCount: Record<string, number>
  topTeachable: MaterialInsight[]
  pending: InsightMaterial[]
  weakDims: DimStat[]
}

export function insightOverview(libraryId?: number) {
  return get<InsightOverview>('/insight/overview', { libraryId })
}

export function insightList(params: { libraryId?: number; minTeachable?: number; mainAttr?: string }) {
  return get<MaterialInsight[]>('/insight/materials', params)
}

export function insightAnalyze(materialId: number, force = false) {
  return post<MaterialInsight>(`/insight/materials/${materialId}?force=${force}`)
}

export function insightBatch(libraryId?: number, force = false) {
  return post<{ analyzed: number; skipped: number; total: number }>(
    `/insight/batch?force=${force}` + (libraryId ? `&libraryId=${libraryId}` : '')
  )
}

export function insightDetail(materialId: number) {
  return get<MaterialInsight>(`/insight/materials/${materialId}`)
}
