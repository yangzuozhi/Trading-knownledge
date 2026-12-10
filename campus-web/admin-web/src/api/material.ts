import request, { get, post, put, del } from '@/utils/request'
import type { Page } from './auth'

export interface RawMaterial {
  id: number
  libraryId: number
  libraryName?: string
  libraryCode?: string
  title: string
  fileUrl: string
  fileType: string
  fileSize: number
  remark: string
  secretLevel: string
  auditStatus: string
  creator: number
  creatorName?: string
  createTime?: string
  /** 六维主维度 / 辅助维度 / 级别 / 分类状态 */
  mainAttr?: string
  subAttr?: string
  level?: string
  classifyStatus?: string
  classifyScore?: number
}

/** 素材库（素材的组织容器） */
export interface MaterialLibrary {
  id: number
  libCode: string
  name: string
  description: string
  category: string
  categoryName?: string
  ownerId: number
  ownerName?: string
  secretLevel: string
  creator: number
  createTime?: string
  materialCount: number
  totalSize: number
  pendingCount: number
  auditingCount: number
  passedCount: number
  rejectedCount: number
  lastUploadTime?: string
  typeDist?: { fileType: string; cnt: number }[]
}

export interface LibraryForm {
  name: string
  description?: string
  category?: string
  ownerId?: number
  secretLevel?: string
}

export function listLibraries(params?: { keyword?: string; category?: string; mine?: boolean }) {
  return get<MaterialLibrary[]>('/libraries', params)
}

export function libraryOptions() {
  return get<{ id: number; libCode: string; name: string; category: string; materialCount: number }[]>(
    '/libraries/options'
  )
}

export function libraryCategories() {
  return get<{ value: string; label: string }[]>('/libraries/categories')
}

export function libraryDetail(id: number) {
  return get<MaterialLibrary>(`/libraries/${id}`)
}

export function createLibrary(body: LibraryForm) {
  return post<{ libraryId: number }>('/libraries', body)
}

export function updateLibrary(id: number, body: LibraryForm) {
  return put<void>(`/libraries/${id}`, body)
}

export function deleteLibrary(id: number) {
  return del<void>(`/libraries/${id}`)
}

/** 删除素材（软删除）：审核者可删任意，上传者仅可删自己的 */
export function deleteMaterial(id: number) {
  return del<void>(`/materials/${id}`)
}

/** 批量移库：素材归档到另一个库 */
export function moveMaterials(targetLibraryId: number, materialIds: number[]) {
  return post<{ moved: number }>(`/libraries/${targetLibraryId}/move`, { materialIds })
}

/** 素材列表：按库浏览（libraryId 不传则返回全部可见素材） */
export function listMaterials(params: {
  libraryId?: number
  auditStatus?: string
  fileType?: string
  mainAttr?: string
  level?: string
  classifyStatus?: string
  keyword?: string
  page?: number
  size?: number
}) {
  return get<Page<RawMaterial>>('/materials', params)
}

export function mineMaterials(params: { auditStatus?: string; page?: number; size?: number }) {
  return get<Page<RawMaterial>>('/materials/mine', params)
}

export function materialDetail(id: number) {
  return get<RawMaterial>(`/materials/${id}`)
}

/** 分片上传：init -> part* -> complete（CHUNK 建议 5MB） */
/**
 * 分片大小 1MB：
 * - 公网 Cloudflare 免费隧道对源站有 ~100s 响应超时（524），分片越大越容易被掐断
 * - 1MB 在慢带宽下也能在超时窗口内传完；本地环境多几次请求开销可忽略
 */
export const CHUNK_SIZE = 1 * 1024 * 1024

export async function initUpload(fileName: string, size: number, signal?: AbortSignal) {
  return post<{ uploadId: string }>(
    `/materials/upload/init?fileName=${encodeURIComponent(fileName)}&size=${size}`,
    undefined,
    { signal }
  )
}

export async function uploadPart(uploadId: string, partNo: number, blob: Blob, signal?: AbortSignal) {
  const fd = new FormData()
  fd.append('file', blob, `part-${partNo}`)
  return request.post(`/materials/upload/${uploadId}/part/${partNo}`, fd, {
    headers: { 'Content-Type': 'multipart/form-data' },
    // 分片 5MB，公网隧道带宽有限：放开 30s 全局超时（取消仍由 signal 中断）
    timeout: 0,
    signal
  })
}

export async function completeUpload(
  uploadId: string,
  libraryId: number,
  title: string,
  remark?: string,
  signal?: AbortSignal
) {
  return post<{ materialId: number }>(
    `/materials/upload/${uploadId}/complete?libraryId=${libraryId}` +
      `&title=${encodeURIComponent(title)}` +
      (remark ? `&remark=${encodeURIComponent(remark)}` : ''),
    undefined,
    { signal }
  )
}

/** 取消上传：通知服务端清理临时分片（前端「取消」按钮） */
export function cancelUpload(uploadId: string) {
  return del<void>(`/materials/upload/${uploadId}`)
}

/** 上传任务控制项：中断信号 / 断点续传上下文 */
export interface UploadTaskOpts {
  /** 用于暂停、取消：abort 后当前分片请求立即中断 */
  signal?: AbortSignal
  /** 断点续传：复用已有 uploadId，从 donePart 之后继续 */
  resume?: { uploadId: string; donePart: number }
  /** 每完成一个分片回调，用于记录断点 */
  onPartDone?: (uploadId: string, donePart: number) => void
}

/**
 * 全流程分片上传，onProgress 回调 0-100。
 * 支持中断（暂停/取消）与断点续传：中断后已上传分片不重传。
 */
export async function uploadFile(
  file: File,
  libraryId: number,
  title: string,
  remark: string | undefined,
  onProgress: (p: number) => void,
  opts: UploadTaskOpts = {}
) {
  const { signal, resume, onPartDone } = opts
  const uploadId = resume?.uploadId ?? (await initUpload(file.name, file.size, signal)).uploadId
  const total = Math.max(1, Math.ceil(file.size / CHUNK_SIZE))
  let done = Math.min(resume?.donePart ?? 0, total)
  if (done > 0) onProgress(Math.round((done / total) * 95))
  for (let i = done; i < total; i++) {
    if (signal?.aborted) throw new DOMException('上传已取消', 'AbortError')
    const blob = file.slice(i * CHUNK_SIZE, Math.min((i + 1) * CHUNK_SIZE, file.size))
    await uploadPart(uploadId, i + 1, blob, signal)
    done = i + 1
    onPartDone?.(uploadId, done)
    onProgress(Math.round((done / total) * 95))
  }
  if (signal?.aborted) throw new DOMException('上传已取消', 'AbortError')
  const res = await completeUpload(uploadId, libraryId, title, remark, signal)
  onProgress(100)
  return res
}

// ---------------- 六维分类（道法术器势心 × 初级/中级/高级） ----------------
export interface DimOption { code: string; name: string; desc: string }

export interface ClassifyTaxonomy {
  dimensions: DimOption[]
  levels: { code: string; name: string; desc: string }[]
}

export interface MatrixDim extends DimOption {
  levels: { code: string; name: string; count: number }[]
  total: number
  percent: number
}

export interface ClassifyMatrix {
  total: number
  unclassified: number
  dimensions: MatrixDim[]
  levelTotals: { code: string; name: string; count: number }[]
}

export function classifyTaxonomy() {
  return get<ClassifyTaxonomy>('/materials/classify/taxonomy')
}

export function classifyMatrix(libraryId?: number) {
  return get<ClassifyMatrix>('/materials/classify/matrix', { libraryId })
}

/** 批量自动分类：onlyNone=true 仅处理未分类 */
export function classifyBatch(params: { libraryId?: number; onlyNone?: boolean; overwriteManual?: boolean }) {
  return post<{ total: number; classified: number; skippedManual: number }>(
    `/materials/classify/batch?onlyNone=${params.onlyNone ?? true}` +
      `&overwriteManual=${params.overwriteManual ?? false}` +
      (params.libraryId ? `&libraryId=${params.libraryId}` : '')
  )
}

/** 单条重新自动分类 */
export function classifyOne(id: number) {
  return post<{ id: number; mainAttr: string; mainAttrName: string; level: string; levelName: string; score: number }>(
    `/materials/classify/${id}/auto`
  )
}

/** 人工校正分类 */
export function manualClassify(id: number, body: { mainAttr: string; subAttr?: string; level: string }) {
  return put<void>(`/materials/classify/${id}`, body)
}
