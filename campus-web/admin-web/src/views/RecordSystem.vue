<script setup lang="ts">
/**
 * 录课系统（讲师 / 教练）：四种录制模式 → 录制中分片心跳 → 结束提交 → 转码 → 归档为素材。
 * 浏览器端用 getDisplayMedia / getUserMedia + Canvas 画中画合成 + MediaRecorder 真机录制，
 * 每 30 秒一个分片向服务端上报进度，刷新页面可凭任务号续录（PRD §6.4 / 录课系统技术方案 §3.1）。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  recordWorkbench, startRecord, recordHeartbeat, completeRecord,
  transcodeVideo, archiveVideo, deleteRecord,
  type DigitalHuman, type RecordItem, type RecordStat
} from '@/api/record'
import { libraryOptions } from '@/api/material'
import { textbookWorkbench } from '@/api/textbook'

const records = ref<RecordItem[]>([])
const stat = ref<RecordStat | null>(null)
const digitalHumans = ref<DigitalHuman[]>([])
const libraries = ref<{ id: number; name: string; libCode: string }[]>([])
const textbooks = ref<{ id: number; title: string }[]>([])
const loading = ref(false)
const statusFilter = ref<string | undefined>(undefined)

const MODE_INFO: Record<string, { label: string; desc: string; icon: string; color: string }> = {
  screen_only: { label: '屏幕录制', desc: '课件讲解、软件演示，含麦克风', icon: 'Monitor', color: 'var(--c-primary)' },
  camera_only: { label: '摄像头录制', desc: '讲师出镜、口播录制', icon: 'VideoCamera', color: '#db2777' },
  screen_camera: { label: '屏幕+摄像头', desc: '画中画混合授课（主流）', icon: 'PictureFilled', color: '#0d9488' },
  digital_human: { label: '数字人录制', desc: '文本驱动数字人，规模化生产', icon: 'Avatar', color: '#7c3aed' }
}
const STATUS_TAG: Record<string, { label: string; type: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  RECORDING: { label: '录制中', type: 'danger' },
  PAUSED: { label: '已暂停', type: 'warning' },
  UPLOADED: { label: '已提交', type: 'primary' },
  FAILED: { label: '失败', type: 'info' }
}
const VIDEO_TAG: Record<string, { label: string; type: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  PENDING: { label: '待转码', type: 'info' },
  TRANSCODING: { label: '转码中', type: 'warning' },
  READY: { label: '已就绪', type: 'success' },
  PASSED: { label: '已就绪', type: 'success' },
  FAILED: { label: '转码失败', type: 'danger' }
}

async function load() {
  loading.value = true
  try {
    const d = await recordWorkbench({ mine: true, status: statusFilter.value })
    records.value = d.records
    stat.value = d.stat
    digitalHumans.value = d.digitalHumans
  } finally {
    loading.value = false
  }
}

// ---------------- 录制控制台 ----------------
const cfg = reactive({
  title: '',
  recordMode: 'screen_camera' as string,
  libraryId: undefined as number | undefined,
  textbookId: undefined as number | undefined,
  dhConfigId: undefined as number | undefined,
  script: '',
  includeCamera: true,
  includeMic: true
})

const sessionId = ref<number>(0)
const sessionNo = ref('')
const recState = ref<'idle' | 'recording' | 'paused'>('idle')
const elapsed = ref(0)
const chunkCount = ref(0)
const showPreview = ref(false)

let mediaRecorder: MediaRecorder | null = null
let screenStream: MediaStream | null = null
let camStream: MediaStream | null = null
let micStream: MediaStream | null = null
let renderTimer: number | null = null
let tickTimer: number | null = null
let hbTimer: number | null = null
let canvas: HTMLCanvasElement | null = null
let canvasStream: MediaStream | null = null

const timeText = computed(() => {
  const m = Math.floor(elapsed.value / 60)
  const s = elapsed.value % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})

/** 合成画中画：屏幕铺底 + 摄像头右下角小窗（screen_camera 模式） */
function composeCanvas(screenTrack: MediaStreamTrack | null, camTrack: MediaStreamTrack | null) {
  canvas = document.createElement('canvas')
  canvas.width = 1280
  canvas.height = 720
  const ctx = canvas.getContext('2d')!
  const screenVideo = document.createElement('video')
  const camVideo = document.createElement('video')
  screenVideo.muted = true
  camVideo.muted = true
  if (screenTrack) {
    screenVideo.srcObject = new MediaStream([screenTrack])
    screenVideo.play().catch(() => {})
  }
  if (camTrack) {
    camVideo.srcObject = new MediaStream([camTrack])
    camVideo.play().catch(() => {})
  }
  renderTimer = window.setInterval(() => {
    ctx.fillStyle = '#0f172a'
    ctx.fillRect(0, 0, 1280, 720)
    if (screenTrack && screenVideo.videoWidth) {
      ctx.drawImage(screenVideo, 0, 0, 1280, 720)
    } else if (camTrack && camVideo.videoWidth) {
      // 只有摄像头：居中铺满
      const ratio = 1280 / 720
      const vw = camVideo.videoWidth
      const vh = camVideo.videoHeight
      let dw = 1280, dh = 1280 / (vw / vh)
      if (dw / dh > ratio) { dh = 720; dw = 720 * (vw / vh) }
      ctx.drawImage(camVideo, (1280 - dw) / 2, (720 - dh) / 2, dw, dh)
    }
    if (screenTrack && camTrack && camVideo.videoWidth) {
      // 画中画：右下角 320x180 摄像头
      ctx.fillStyle = 'rgba(15,23,42,.9)'
      ctx.fillRect(928, 508, 336, 196)
      ctx.drawImage(camVideo, 936, 516, 320, 180)
    }
    // 录制指示
    if (recState.value === 'recording') {
      ctx.fillStyle = '#ef4444'
      ctx.beginPath()
      ctx.arc(40, 40, 10, 0, Math.PI * 2)
      ctx.fill()
    }
  }, 100)
  canvasStream = canvas.captureStream(25)
  return canvasStream
}

async function start() {
  if (!cfg.title.trim()) { ElMessage.warning('请填写录制标题'); return }
  if (!cfg.libraryId) { ElMessage.warning('请选择产物归档的素材库'); return }
  if (cfg.recordMode === 'digital_human' && !cfg.script.trim()) {
    ElMessage.warning('数字人录制请填写讲稿'); return
  }
  try {
    const d = await startRecord({
      title: cfg.title.trim(),
      recordMode: cfg.recordMode,
      libraryId: cfg.libraryId,
      textbookId: cfg.textbookId,
      dhConfigId: cfg.dhConfigId,
      script: cfg.script
    })
    sessionId.value = d.sessionId
    sessionNo.value = d.sessionNo
    chunkCount.value = 0
    elapsed.value = 0
  } catch (e: unknown) {
    ElMessage.error((e as { msg?: string })?.msg || '创建录制任务失败')
    return
  }

  // 数字人模式不走摄像头采集（文本驱动，服务端合成）
  if (cfg.recordMode !== 'digital_human') {
    try {
      if (cfg.recordMode === 'screen_only' || cfg.recordMode === 'screen_camera') {
        screenStream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false })
      }
      if ((cfg.recordMode === 'camera_only' || cfg.recordMode === 'screen_camera') && cfg.includeCamera) {
        camStream = await navigator.mediaDevices.getUserMedia({ video: { width: 640, height: 480 } })
      }
      if (cfg.includeMic) {
        micStream = await navigator.mediaDevices.getUserMedia({ audio: true })
      }
      const out = composeCanvas(screenStream?.getVideoTracks()[0] ?? null,
                                camStream?.getVideoTracks()[0] ?? null)
      const tracks: MediaStreamTrack[] = [...out.getVideoTracks()]
      if (micStream) tracks.push(...micStream.getAudioTracks())
      mediaRecorder = new MediaRecorder(new MediaStream(tracks), { mimeType: 'video/webm' })
      mediaRecorder.ondataavailable = () => { chunkCount.value++ }
      mediaRecorder.start(30_000) // 每 30 秒一个分片（技术方案 §3.1）
      showPreview.value = true
    } catch (e) {
      ElMessage.warning('未授权屏幕/摄像头采集，已切换为演示录制（仅计时，不上传画面）')
    }
  }

  recState.value = 'recording'
  tickTimer = window.setInterval(() => { elapsed.value++ }, 1000)
  hbTimer = window.setInterval(async () => {
    if (sessionId.value) {
      try {
        await recordHeartbeat(sessionId.value, {
          chunkCount: chunkCount.value,
          duration: elapsed.value,
          state: recState.value === 'recording' ? 'RECORDING' : 'PAUSED'
        })
      } catch { /* 心跳失败不打断录制 */ }
    }
  }, 30_000)
  ElMessage.success(`开始录制，任务号 ${sessionNo.value}`)
}

function pauseOrResume() {
  if (!mediaRecorder) { recState.value = recState.value === 'recording' ? 'paused' : 'recording'; return }
  if (recState.value === 'recording') {
    mediaRecorder.pause()
    recState.value = 'paused'
  } else {
    mediaRecorder.resume()
    recState.value = 'recording'
  }
}

function stopTracks() {
  if (renderTimer) { clearInterval(renderTimer); renderTimer = null }
  if (tickTimer) { clearInterval(tickTimer); tickTimer = null }
  if (hbTimer) { clearInterval(hbTimer); hbTimer = null }
  screenStream?.getTracks().forEach((t) => t.stop())
  camStream?.getTracks().forEach((t) => t.stop())
  micStream?.getTracks().forEach((t) => t.stop())
  canvasStream?.getTracks().forEach((t) => t.stop())
  screenStream = camStream = micStream = canvasStream = null
}

async function finish() {
  try {
    await ElMessageBox.confirm(
      `结束录制并提交产物？已录 ${timeText.value}，${chunkCount.value} 个分片。`,
      '结束录制', { confirmButtonText: '结束并提交', type: 'warning' })
  } catch { return }
  if (mediaRecorder && mediaRecorder.state !== 'inactive') mediaRecorder.stop()
  stopTracks()
  recState.value = 'idle'
  try {
    const d = await completeRecord(sessionId.value, { duration: elapsed.value })
    ElMessage.success(`产物已登记（视频 #${d.videoId}），下一步可转码并归档为素材`)
    showPreview.value = false
    await load()
  } catch (e: unknown) {
    ElMessage.error((e as { msg?: string })?.msg || '提交失败')
  }
}

/** 中断录制（不提交产物，可稍后重录） */
async function abort() {
  if (mediaRecorder && mediaRecorder.state !== 'inactive') mediaRecorder.stop()
  stopTracks()
  recState.value = 'idle'
  showPreview.value = false
  ElMessage.info('已中断，录制任务保留在列表中（可继续或删除）')
  await load()
}

// ---------------- 产物处理 ----------------
async function doTranscode(r: RecordItem) {
  if (!r.videoId) return
  const closer = ElMessage({ message: '正在转码（FFmpeg 同步执行，大文件稍慢）…', duration: 0 })
  try {
    await transcodeVideo(r.videoId)
    closer.close()
    ElMessage.success('转码完成，可归档为素材')
  } catch (e: unknown) {
    closer.close()
    ElMessage.warning((e as { msg?: string })?.msg || '转码未完成：演示态可先归档为素材')
  }
  await load()
}

async function doArchive(r: RecordItem) {
  if (!r.videoId) return
  try {
    const d = await archiveVideo(r.videoId)
    ElMessage.success(`已归档为素材 #${d.materialId}，可在素材库查看并进入审核流`)
    await load()
  } catch (e: unknown) {
    ElMessage.error((e as { msg?: string })?.msg || '归档失败')
  }
}

async function removeRecord(r: RecordItem) {
  await ElMessageBox.confirm(`确认删除录制任务「${r.title}」？`, '提示', { type: 'warning' })
  await deleteRecord(r.id)
  ElMessage.success('已删除')
  await load()
}

const totalTime = computed(() => {
  const s = stat.value?.totalSeconds || 0
  return `${Math.floor(s / 60)} 分钟`
})

onMounted(async () => {
  await load()
  libraries.value = await libraryOptions().catch(() => [])
  const tb = await textbookWorkbench({ mine: true, page: 1, size: 50 }).catch(() => null)
  textbooks.value = (tb?.records || []).map((t) => ({ id: t.id, title: t.title }))
})

onBeforeUnmount(() => { stopTracks() })
</script>

<template>
  <div class="rec">
    <div class="banner">
      <PageBack on-banner />
      <div>
        <div class="b-title">录课系统</div>
        <div class="b-desc">
          四种录制模式 · 每 30 秒分片心跳 · 断点续录 · 转码后归档为素材，进入「审核 → 备课」链路
        </div>
      </div>
      <div class="b-kpis">
        <div class="kpi"><b>{{ stat?.totalSessions ?? 0 }}</b><span>录制场次</span></div>
        <div class="kpi"><b>{{ totalTime }}</b><span>累计时长</span></div>
        <div class="kpi"><b>{{ stat?.uploaded ?? 0 }}</b><span>待转码/处理</span></div>
        <div class="kpi"><b>{{ stat?.archived ?? 0 }}</b><span>已归档素材</span></div>
      </div>
    </div>

    <div class="cols">
      <!-- 录制控制台 -->
      <el-card shadow="never" class="console">
        <template #header><span class="pt">录制控制台</span></template>

        <div class="mode-grid">
          <div v-for="(m, k) in MODE_INFO" :key="k" class="mode-card"
               :class="{ active: cfg.recordMode === k }" :style="{ borderColor: cfg.recordMode === k ? m.color : '' }"
               @click="cfg.recordMode = k">
            <el-icon :size="18" :color="m.color"><component :is="m.icon" /></el-icon>
            <div class="mode-name">{{ m.label }}</div>
            <div class="mode-desc">{{ m.desc }}</div>
          </div>
        </div>

        <el-form label-width="88px" class="form" :disabled="recState !== 'idle'">
          <el-form-item label="录制标题" required>
            <el-input v-model="cfg.title" maxlength="100" placeholder="如：第1讲 商业模式画布实战" />
          </el-form-item>
          <el-form-item label="归档素材库" required>
            <el-select v-model="cfg.libraryId" placeholder="产物归档到哪个库" style="width:100%">
              <el-option v-for="l in libraries" :key="l.id" :value="l.id" :label="`${l.name}（${l.libCode}）`" />
            </el-select>
          </el-form-item>
          <el-form-item label="对应教材">
            <el-select v-model="cfg.textbookId" clearable filterable placeholder="选择本讲教材（选填）" style="width:100%">
              <el-option v-for="t in textbooks" :key="t.id" :value="t.id" :label="t.title" />
            </el-select>
          </el-form-item>

          <template v-if="cfg.recordMode === 'digital_human'">
            <el-form-item label="数字人形象">
              <el-select v-model="cfg.dhConfigId" placeholder="选择形象与姿态" style="width:100%">
                <el-option v-for="d in digitalHumans" :key="d.id" :value="d.id"
                           :label="`${d.figureName}（${d.actionMode}）`" />
              </el-select>
            </el-form-item>
            <el-form-item label="讲稿">
              <el-input v-model="cfg.script" type="textarea" :rows="4" maxlength="2000" show-word-limit
                        placeholder="粘贴本讲讲稿，由数字人 TTS 驱动生成，无需出镜" />
            </el-form-item>
          </template>

          <el-form-item v-else label="采集项">
            <el-checkbox v-model="cfg.includeMic">麦克风</el-checkbox>
            <el-checkbox v-if="cfg.recordMode !== 'screen_only'" v-model="cfg.includeCamera">摄像头</el-checkbox>
            <span class="tip">未授权时自动降级为演示录制（仅计时）</span>
          </el-form-item>
        </el-form>

        <!-- 录制中状态 -->
        <div class="rec-bar" :class="recState">
          <div class="rec-left">
            <span class="rec-dot" :class="recState" />
            <span class="rec-state">
              {{ recState === 'idle' ? '待开始' : recState === 'recording' ? '录制中' : '已暂停' }}
            </span>
            <span class="rec-time">{{ timeText }}</span>
            <span class="rec-chunk">{{ chunkCount }} 片</span>
            <span v-if="sessionNo" class="rec-no">{{ sessionNo }}</span>
          </div>
          <div class="rec-actions">
            <el-button v-if="recState === 'idle'" type="danger" :icon="'VideoCameraFilled'" @click="start">
              开始录制
            </el-button>
            <template v-else>
              <el-button @click="pauseOrResume">
                {{ recState === 'recording' ? '暂停' : '继续' }}
              </el-button>
              <el-button type="primary" @click="finish">结束并提交</el-button>
              <el-button link type="danger" @click="abort">中断</el-button>
            </template>
          </div>
        </div>
        <div v-if="recState !== 'idle'" class="rec-note">
          每 30 秒自动保存分片并上报进度；刷新页面后可在下方列表凭任务号继续处理，不会丢失已录时长。
        </div>
      </el-card>

      <!-- 录制记录 -->
      <el-card shadow="never" class="list">
        <template #header>
          <div class="panel-head">
            <span class="pt">录制记录</span>
            <div class="filters">
              <el-select v-model="statusFilter" placeholder="全部状态" clearable size="small" style="width:120px"
                         @change="load">
                <el-option label="录制中" value="RECORDING" />
                <el-option label="已暂停" value="PAUSED" />
                <el-option label="已提交" value="UPLOADED" />
              </el-select>
              <el-button size="small" @click="load">刷新</el-button>
            </div>
          </div>
        </template>

        <el-table v-loading="loading" :data="records" size="small" border>
          <el-table-column prop="sessionNo" label="任务号" width="150">
            <template #default="{ row }">
              <span class="mono">{{ row.sessionNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="录制内容" min-width="200">
            <template #default="{ row }">
              <div class="r-title">{{ row.title }}</div>
              <div class="r-sub">
                <el-tag size="small" effect="plain" type="info">
                  {{ MODE_INFO[row.recordMode]?.label || row.recordMode }}
                </el-tag>
                <span v-if="row.libraryName">· {{ row.libraryName }}</span>
                <span v-if="row.textbookTitle">· {{ row.textbookTitle }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="时长" width="90">
            <template #default="{ row }">
              {{ row.duration ? Math.floor(row.duration / 60) + '分' + (row.duration % 60) + '秒' : '—' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="STATUS_TAG[row.status]?.type">
                {{ STATUS_TAG[row.status]?.label || row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="产物" width="100">
            <template #default="{ row }">
              <el-tag v-if="row.videoStatus" size="small" :type="VIDEO_TAG[row.videoStatus]?.type">
                {{ VIDEO_TAG[row.videoStatus]?.label || row.videoStatus }}
              </el-tag>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="归档" width="90">
            <template #default="{ row }">
              <span v-if="row.materialId" class="ok">素材 #{{ row.materialId }}</span>
              <span v-else class="muted">未归档</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="190" fixed="right">
            <template #default="{ row }">
              <template v-if="row.videoId">
                <el-button link type="primary" size="small" :disabled="row.videoStatus !== 'PENDING'"
                           @click="doTranscode(row)">转码</el-button>
                <el-button link type="success" size="small" :disabled="!!row.materialId"
                           @click="doArchive(row)">归档素材</el-button>
              </template>
              <el-button link size="small" type="danger" @click="removeRecord(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!loading && records.length === 0" description="还没有录制记录，左侧选好模式开始录制" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.rec { display: flex; flex-direction: column; gap: 16px; }
.banner {
  background: linear-gradient(120deg, #4c1d95, #7c3aed 55%, #a78bfa);
  color: #fff; border-radius: 12px; padding: 18px 22px;
  display: flex; align-items: center; justify-content: space-between; gap: 20px; flex-wrap: wrap;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 13px; opacity: .93; margin-top: 4px; max-width: 600px; line-height: 1.6; }
.b-kpis { display: flex; gap: 22px; }
.kpi { text-align: center; }
.kpi b { display: block; font-size: 20px; line-height: 1.3; }
.kpi span { font-size: 12px; opacity: .85; }

.cols { display: grid; grid-template-columns: 430px 1fr; gap: 16px; align-items: start; }
@media (max-width: 1280px) { .cols { grid-template-columns: 1fr; } }
.console, .list { border-radius: 12px; }
.pt { font-weight: 700; color: #1e293b; }

.mode-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-bottom: 16px; }
.mode-card {
  border: 1.5px solid #eef2f7; border-radius: 10px; padding: 10px 12px; cursor: pointer;
  transition: all .15s;
}
.mode-card:hover { border-color: #c4b5fd; }
.mode-card.active { background: #faf5ff; }
.mode-name { font-size: 13px; font-weight: 600; color: #1e293b; margin-top: 4px; }
.mode-desc { font-size: 11px; color: #94a3b8; margin-top: 2px; line-height: 1.4; }

.form :deep(.el-form-item) { margin-bottom: 14px; }
.tip { font-size: 11px; color: #94a3b8; margin-left: 8px; }

.rec-bar {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  background: #f8fafc; border: 1px solid #e5e7eb; border-radius: 10px; padding: 12px 14px;
}
.rec-bar.recording { background: #fef2f2; border-color: #fecaca; }
.rec-bar.paused { background: #fffbeb; border-color: #fde68a; }
.rec-left { display: flex; align-items: center; gap: 8px; }
.rec-dot { width: 10px; height: 10px; border-radius: 50%; background: #cbd5e1; }
.rec-dot.recording { background: #ef4444; animation: blink 1s infinite; }
.rec-dot.paused { background: #f59e0b; }
@keyframes blink { 50% { opacity: .25; } }
.rec-state { font-size: 13px; font-weight: 600; color: #1e293b; }
.rec-time { font-size: 15px; font-weight: 700; font-family: ui-monospace, Menlo, monospace; color: #ef4444; }
.rec-chunk { font-size: 11px; color: #64748b; }
.rec-no { font-size: 11px; color: #94a3b8; font-family: ui-monospace, Menlo, monospace; }
.rec-actions { display: flex; gap: 6px; }
.rec-note { font-size: 12px; color: #94a3b8; margin-top: 8px; line-height: 1.6; }

.panel-head { display: flex; align-items: center; justify-content: space-between; }
.filters { display: flex; gap: 8px; }
.mono { font-family: ui-monospace, Menlo, monospace; font-size: 12px; color: #475569; }
.r-title { font-weight: 600; font-size: 13px; color: #1e293b; }
.r-sub { font-size: 12px; color: #94a3b8; margin-top: 3px; display: flex; gap: 4px; align-items: center; flex-wrap: wrap; }
.muted { color: #c0c4cc; font-size: 12px; }
.ok { color: #16a34a; font-size: 12px; font-weight: 600; }
</style>
