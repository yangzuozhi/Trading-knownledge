<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type UploadFile, type UploadUserFile } from 'element-plus'
import { cancelUpload, libraryOptions, uploadFile } from '@/api/material'
import { formatSize } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const form = reactive({ remark: '', libraryId: undefined as number | undefined })
const libOpts = ref<{ id: number; libCode: string; name: string; materialCount: number }[]>([])
const fileList = ref<UploadUserFile[]>([])

type QStatus = 'WAIT' | 'UPLOADING' | 'PAUSED' | 'OK' | 'FAIL'

/** 上传队列项状态 */
interface QueueItem {
  uid: number
  name: string
  size: number
  title: string
  status: QStatus
  progress: number
  materialId?: number
  error?: string
  /** 断点上下文：已建会话的 uploadId + 已完成分片数（暂停/失败后可续传） */
  uploadId?: string
  donePart: number
  /** 当前分片请求的中断控制器 */
  ctrl?: AbortController
}
const queue = ref<QueueItem[]>([])
const uploading = ref(false)
const canceling = ref(false)
/** 用户主动暂停标记：pump 循环据此在分片边界退出 */
let pausedByUser = false

const ACCEPT = '.pdf,.ppt,.pptx,.doc,.docx,.xls,.xlsx,.csv,.png,.jpg,.jpeg,.gif,.webp,.bmp,.svg,.heic,.heif,.tif,.tiff,.ico,.avif,.mp3,.wav,.m4a,.aac,.mp4,.mov,.webm,.zip,.rar,.7z'
const MAX_SIZE = 2 * 1024 * 1024 * 1024

const currentLib = computed(() => libOpts.value.find((l) => l.id === form.libraryId))
const okCount = computed(() => queue.value.filter((q) => q.status === 'OK').length)
const failCount = computed(() => queue.value.filter((q) => q.status === 'FAIL').length)
const pausedCount = computed(() => queue.value.filter((q) => q.status === 'PAUSED').length)
const waitCount = computed(() => queue.value.filter((q) => q.status === 'WAIT').length)
/** 待处理 = 待上传 + 已暂停 */
const pendingCount = computed(() => waitCount.value + pausedCount.value)

const canStart = computed(() => !uploading.value && pendingCount.value > 0 && !!form.libraryId)
const canPause = computed(() => uploading.value)
const canResume = computed(() => !uploading.value && pausedCount.value > 0)
const canCancel = computed(() => !canceling.value && (uploading.value || pendingCount.value > 0))
const currentUploading = computed(() => queue.value.find((q) => q.status === 'UPLOADING'))

function onFileChange(file: UploadFile) {
  if (!file.raw) return
  if (file.raw.size > MAX_SIZE) {
    ElMessage.error(`「${file.raw.name}」超过 2GB，已跳过`)
    fileList.value = fileList.value.filter((f) => f.uid !== file.uid)
    return
  }
  if (queue.value.some((q) => q.uid === file.uid)) return
  queue.value.push({
    uid: file.uid,
    name: file.raw.name,
    size: file.raw.size,
    title: file.raw.name.replace(/\.[^.]+$/, ''),
    status: 'WAIT',
    progress: 0,
    donePart: 0
  })
}
function onRemove(file: UploadFile) {
  const item = queue.value.find((q) => q.uid === file.uid)
  if (item) releaseItem(item)
  queue.value = queue.value.filter((q) => q.uid !== file.uid)
}
function clearQueue() {
  if (uploading.value) return
  queue.value.forEach((q) => { if (q.status !== 'OK') releaseItem(q) })
  queue.value = []
  fileList.value = []
}

/** 从队列移除单项（同步文件列表） */
function removeItem(item: QueueItem) {
  releaseItem(item)
  queue.value = queue.value.filter((q) => q.uid !== item.uid)
  fileList.value = fileList.value.filter((f) => f.uid !== item.uid)
}

/** 释放单项：中断请求 + 通知服务端清理临时分片 */
function releaseItem(item: QueueItem) {
  item.ctrl?.abort()
  if (item.uploadId && item.status !== 'OK') {
    cancelUpload(item.uploadId).catch(() => {})
  }
  item.uploadId = undefined
  item.donePart = 0
}

function isAbortError(e: any) {
  return e?.name === 'AbortError' || e?.name === 'CanceledError' || e?.code === 'ERR_CANCELED'
}

/**
 * 上传单个文件。retried 用于兜底：服务端会话过期（如后端重启）时清断点全量重传一次。
 */
async function uploadOne(item: QueueItem, retried = false): Promise<void> {
  if (!item.title.trim()) {
    item.status = 'FAIL'
    item.error = '标题不能为空'
    return
  }
  const raw = fileList.value.find((f) => f.uid === item.uid)?.raw as File | undefined
  if (!raw) {
    item.status = 'FAIL'
    item.error = '文件已失效，请重新选择'
    return
  }
  const ctrl = new AbortController()
  item.ctrl = ctrl
  item.status = 'UPLOADING'
  item.error = undefined
  try {
    const res = await uploadFile(
      raw,
      form.libraryId!,
      item.title.trim(),
      form.remark || undefined,
      (p) => { item.progress = p },
      {
        signal: ctrl.signal,
        resume: item.uploadId ? { uploadId: item.uploadId, donePart: item.donePart } : undefined,
        onPartDone: (uid, done) => { item.uploadId = uid; item.donePart = done }
      }
    )
    item.status = 'OK'
    item.materialId = res.materialId
    item.progress = 100
  } catch (e: any) {
    if (isAbortError(e)) {
      item.status = 'PAUSED'
      item.error = '已暂停'
    } else if (!retried && item.uploadId && String(e?.message || '').includes('会话')) {
      // 服务端上传会话已失效（如后端重启），清断点后整体重传一次
      item.uploadId = undefined
      item.donePart = 0
      item.progress = 0
      item.ctrl = undefined
      return uploadOne(item, true)
    } else {
      item.status = 'FAIL'
      item.error = e?.message || '上传失败'
    }
  } finally {
    item.ctrl = undefined
  }
}

/** 队列泵：串行推进，遇暂停/取消在边界退出 */
async function pump() {
  if (uploading.value) return
  if (!form.libraryId) {
    ElMessage.warning('请先选择归属素材库')
    return
  }
  uploading.value = true
  pausedByUser = false
  try {
    while (!pausedByUser) {
      const item = queue.value.find((q) => q.status === 'WAIT' || q.status === 'PAUSED')
      if (!item) break
      await uploadOne(item)
    }
  } finally {
    uploading.value = false
  }
  if (pausedByUser) return
  if (okCount.value > 0 && failCount.value === 0) {
    ElMessage.success(`全部完成：${okCount.value} 个素材已入库并提交审核`)
  } else if (failCount.value > 0) {
    ElMessage.warning(`完成 ${okCount.value} 个，失败 ${failCount.value} 个`)
  }
}

/** 暂停：中断当前分片请求，已上传分片保留，可断点续传 */
function pauseBatch() {
  if (!uploading.value) return
  pausedByUser = true
  queue.value.filter((q) => q.status === 'UPLOADING').forEach((q) => q.ctrl?.abort())
  ElMessage.info('已暂停，点击「继续上传」可从断点恢复')
}

/** 取消：中断整批上传并清理服务端临时分片，未完成项回到待上传 */
async function cancelBatch() {
  if (!uploading.value && pendingCount.value === 0) return
  try {
    await ElMessageBox.confirm(
      '取消将中断当前上传，并清理已上传的临时分片（未入库文件不保留），确定取消吗？',
      '取消上传',
      { type: 'warning', confirmButtonText: '确定取消', cancelButtonText: '继续上传' }
    )
  } catch {
    return // 用户放弃取消，保持当前上传状态
  }

  canceling.value = true
  pausedByUser = true
  queue.value.filter((q) => q.status === 'UPLOADING').forEach((q) => q.ctrl?.abort())
  // 等中断落地，再统一清理服务端临时分片
  await new Promise((r) => setTimeout(r, 400))
  const ids = queue.value
    .filter((q) => q.uploadId && q.status !== 'OK')
    .map((q) => q.uploadId as string)
  await Promise.allSettled(ids.map((id) => cancelUpload(id)))
  queue.value.forEach((q) => {
    if (q.status === 'UPLOADING' || q.status === 'PAUSED') {
      q.status = 'WAIT'
      q.progress = 0
      q.error = undefined
      q.uploadId = undefined
      q.donePart = 0
      q.ctrl = undefined
    }
  })
  uploading.value = false
  canceling.value = false
  ElMessage.warning('已取消，未完成文件已回到待上传队列')
}

/** 重试全部失败项 */
function retryFailed() {
  if (uploading.value) return
  queue.value.forEach((q) => {
    if (q.status === 'FAIL') {
      q.status = 'WAIT'
      q.progress = 0
      q.error = undefined
      q.uploadId = undefined
      q.donePart = 0
    }
  })
  pump()
}

function reset() {
  clearQueue()
  form.remark = ''
}

onMounted(async () => {
  libOpts.value = await libraryOptions()
  const qid = Number(route.query.libraryId)
  if (qid && libOpts.value.some((l) => l.id === qid)) form.libraryId = qid
  else if (libOpts.value.length === 1) form.libraryId = libOpts.value[0].id
})
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">素材上传</h3>
        <p class="page-desc">
          支持多文件批量上传：先归属素材库，一次选多个文件排队上传，可随时开始 / 暂停 / 继续 / 取消；
          PDF / PPT / 文档 / 图片 / 音频 / 视频，单文件最大 2GB，1MB 分片自动断点续传（公网带宽较慢时也能稳定传完）
        </p>
      </div>
      <el-button :icon="'FolderOpened'" @click="router.push('/libraries')">去素材库</el-button>
    </div>

    <el-row :gutter="20">
      <el-col :span="14">
        <el-form label-position="top">
          <!-- 第一步：选库 -->
          <el-form-item label="① 归属素材库" required>
            <div v-if="libOpts.length === 0" class="no-lib">
              <el-icon color="#f59e0b"><WarningFilled /></el-icon>
              <span>你还没有可用的素材库</span>
              <el-button type="primary" link @click="router.push('/libraries?create=1')">立即新建素材库</el-button>
            </div>
            <el-select v-else v-model="form.libraryId" placeholder="请选择素材库" style="width: 100%">
              <el-option v-for="l in libOpts" :key="l.id" :value="l.id"
                         :label="`${l.name}（${l.libCode}，已有 ${l.materialCount} 个素材）`" />
            </el-select>
            <div v-if="currentLib" class="lib-tip">
              批量素材将全部归档到「{{ currentLib.name }}」，可在素材库内按审核状态浏览
            </div>
          </el-form-item>

          <!-- 第二步：多选文件 -->
          <el-form-item label="② 选择文件（可多选）" required>
            <el-upload
              drag
              multiple
              :auto-upload="false"
              :accept="ACCEPT"
              v-model:file-list="fileList"
              :on-change="onFileChange"
              :on-remove="onRemove"
              style="width: 100%"
            >
              <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
              <div class="el-upload__text">将文件拖到此处，或<em>点击选择（支持 Ctrl 多选）</em></div>
              <template #tip>
                <div class="el-upload__tip">图片（PNG / JPG / GIF / WebP / BMP / SVG / HEIC 等）/ PDF / PPT / DOC / 音频 / 视频 / 压缩包，单文件 ≤ 2GB，可一次选择多个文件</div>
              </template>
            </el-upload>
          </el-form-item>

          <!-- 上传队列 -->
          <el-form-item v-if="queue.length" label="③ 上传队列与标题">
            <div class="queue">
              <div class="queue-head">
                <span>
                  共 {{ queue.length }} 个文件 · 待上传 {{ waitCount }}
                  <template v-if="pausedCount"> · 已暂停 {{ pausedCount }}</template>
                  <template v-if="okCount"> · 成功 {{ okCount }}</template>
                  <template v-if="failCount"> · 失败 {{ failCount }}</template>
                </span>
                <el-button size="small" text :disabled="uploading" @click="clearQueue">清空</el-button>
              </div>
              <div v-for="item in queue" :key="item.uid" class="queue-item">
                <el-icon class="q-icon"><Document /></el-icon>
                <div class="q-main">
                  <el-input v-model="item.title" size="small" maxlength="100"
                            placeholder="素材标题（默认文件名）" :disabled="item.status === 'UPLOADING' || item.status === 'OK'" />
                  <div class="q-meta">
                    <span>{{ formatSize(item.size) }}</span>
                    <el-tag v-if="item.status === 'WAIT'" size="small" type="info">待上传</el-tag>
                    <el-tag v-else-if="item.status === 'UPLOADING'" size="small" type="warning">
                      上传中 {{ item.progress }}%
                    </el-tag>
                    <el-tag v-else-if="item.status === 'PAUSED'" size="small" type="warning" effect="plain">
                      已暂停 {{ item.progress }}%
                    </el-tag>
                    <el-tag v-else-if="item.status === 'OK'" size="small" type="success">
                      已入库 #{{ item.materialId }}
                    </el-tag>
                    <el-tooltip v-else :content="item.error" placement="top">
                      <el-tag size="small" type="danger">失败</el-tag>
                    </el-tooltip>
                  </div>
                  <el-progress
                    v-if="item.status === 'UPLOADING' || item.status === 'PAUSED' || item.status === 'OK'"
                    :percentage="item.progress"
                    :stroke-width="6"
                    :show-text="false"
                    :status="item.status === 'PAUSED' ? 'warning' : undefined"
                  />
                </div>
                <el-button v-if="item.status === 'WAIT' || item.status === 'FAIL' || item.status === 'PAUSED'"
                           link type="danger" size="small" :disabled="uploading" @click="removeItem(item)">
                  移除
                </el-button>
              </div>
            </div>
          </el-form-item>

          <el-form-item label="备注说明（批量通用）">
            <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="300" show-word-limit
                      placeholder="补充来源、适用场景、讲师等信息，将应用到本次所有素材" />
          </el-form-item>

          <!-- 上传控制条 -->
          <el-form-item>
            <div class="ctrl-bar">
              <el-button type="primary" :disabled="!canStart" :loading="uploading" @click="pump">
                {{ uploading ? `上传中（${currentUploading?.title ?? ''}）` : `开始上传（${pendingCount} 个）` }}
              </el-button>
              <el-button type="warning" plain :disabled="!canPause" :icon="'VideoPause'" @click="pauseBatch">
                暂停
              </el-button>
              <el-button type="success" plain :disabled="!canResume" :icon="'VideoPlay'" @click="pump">
                继续上传
              </el-button>
              <el-button type="danger" plain :disabled="!canCancel" :icon="'CircleClose'" @click="cancelBatch">
                取消
              </el-button>
              <el-button v-if="failCount > 0" :disabled="uploading" @click="retryFailed">重试失败（{{ failCount }}）</el-button>
              <el-button :disabled="uploading" @click="reset">重置</el-button>
            </div>
            <div v-if="uploading" class="ctrl-hint">
              正在串行上传，可随时暂停（已上传分片保留，继续时从断点续传）或取消（清理临时分片）
            </div>
            <div v-else-if="pausedCount" class="ctrl-hint warn">
              有 {{ pausedCount }} 个文件已暂停，点击「继续上传」从断点恢复
            </div>
          </el-form-item>
        </el-form>
      </el-col>

      <el-col :span="10">
        <div class="tips">
          <h4>上传须知</h4>
          <ol>
            <li>先选 <b>素材库</b>，再一次选择多个文件，系统按队列<b>逐个分片上传</b>。</li>
            <li>支持 <b>开始 / 暂停 / 继续 / 取消</b>：暂停保留已上传分片，继续时从断点续传不重传。</li>
            <li>取消会清理服务端临时分片，未完成文件回到待上传队列，可重新开始。</li>
            <li>每个文件的标题默认取文件名，可在队列中单独修改。</li>
            <li>单个文件失败不影响队列中其他文件，可点「重试失败」或重置后重传。</li>
            <li>素材入对应库，状态为「待审核」，审核通过后可进入 <b>创作中心</b> 由智能体生成教材。</li>
          </ol>
          <el-divider />
          <div v-if="okCount" class="done-box">
            <el-icon color="#16a34a" :size="18"><CircleCheck /></el-icon>
            <div>
              <div class="done-title">已入库 {{ okCount }} 个素材</div>
              <div class="done-sub">已归档到「{{ currentLib?.name }}」，等待审核</div>
              <el-button type="primary" link style="padding: 0; margin-top: 4px"
                         @click="router.push(`/libraries/${form.libraryId}`)">
                查看本库素材列表 →
              </el-button>
            </div>
          </div>
          <el-empty v-else description="尚未提交" :image-size="70" />
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.queue { width: 100%; border: 1px solid var(--c-border); border-radius: 6px; }
.queue-head {
  display: flex; justify-content: space-between; align-items: center;
  padding: 6px 12px; background: #f8fafc; font-size: 12px; color: var(--c-text-sub);
  border-bottom: 1px solid var(--c-border);
}
.queue-item { display: flex; gap: 8px; padding: 8px 12px; align-items: flex-start; }
.queue-item + .queue-item { border-top: 1px dashed var(--c-border); }
.q-icon { margin-top: 6px; color: var(--c-primary); }
.q-main { flex: 1; }
.q-meta { display: flex; gap: 8px; align-items: center; margin: 4px 0 2px; font-size: 12px; color: var(--c-text-sub); }
.no-lib {
  display: flex; align-items: center; gap: 8px; font-size: 13px;
  background: #fffbeb; border: 1px dashed #fcd34d; border-radius: 6px;
  padding: 8px 12px; width: 100%;
}
.lib-tip { font-size: 12px; color: #16a34a; margin-top: 4px; }
.tips { background: #f8fafc; border: 1px solid var(--c-border); border-radius: var(--radius); padding: 16px; }
.tips h4 { margin: 0 0 10px; font-size: 14px; }
.tips ol { margin: 0; padding-left: 18px; font-size: 13px; color: var(--c-text-sub); line-height: 1.9; }
.done-box { display: flex; gap: 10px; align-items: flex-start; }
.done-title { font-size: 14px; font-weight: 600; }
.done-sub { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }
.ctrl-bar { display: flex; gap: 8px; flex-wrap: wrap; }
.ctrl-hint { width: 100%; font-size: 12px; color: var(--c-text-sub); margin-top: 6px; line-height: 1.6; }
.ctrl-hint.warn { color: #b45309; }
</style>
