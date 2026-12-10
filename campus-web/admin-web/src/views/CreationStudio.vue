<template>
  <div class="studio">
    <!-- 横幅 -->
    <div class="banner">
      <PageBack on-banner />
      <div class="b-left">
        <div class="b-title">🎙️ 创作工坊 · 素材一键成片</div>
        <div class="b-desc">
          文档（PPT / Word / PDF）→ 逐页演说词 → 配音 → 自动播放视频；视频 → 语音识别提炼为逐段文字稿与讲义 PPT。
          音频、PPT 均可单独导出。
        </div>
      </div>
      <div class="b-right">
        <el-button :icon="'VideoPlay'" @click="router.push('/studio/works')">作品库</el-button>
      </div>
    </div>

    <div class="cols">
      <!-- 左：素材池 -->
      <div class="col left">
        <div class="card">
          <div class="head">
            <span class="pt">① 选择素材</span>
            <el-tag size="small" effect="plain">PPT / Word / PDF / 视频</el-tag>
          </div>
          <div class="filters">
            <el-select v-model="libId" placeholder="全部素材库" clearable size="small" style="width: 150px" @change="loadMaterials">
              <el-option v-for="l in libs" :key="l.id" :label="l.name" :value="l.id" />
            </el-select>
            <el-select v-model="fileType" placeholder="全部类型" clearable size="small" style="width: 110px" @change="loadMaterials">
              <el-option label="PPT" value="ppt" />
              <el-option label="Word" value="doc" />
              <el-option label="PDF" value="pdf" />
              <el-option label="视频" value="video" />
            </el-select>
          </div>
          <el-input v-model="keyword" size="small" placeholder="搜索素材标题，回车检索" clearable
                    style="margin-bottom: 10px" @keydown.enter="loadMaterials" />
          <div v-loading="matLoading" class="mat-list">
            <div v-for="m in materials" :key="m.id" class="mat" :class="{ active: m.id === picked?.id }" @click="pick(m)">
              <div class="mat-top">
                <span class="ftag" :class="m.fileType">{{ typeLabel(m.fileType) }}</span>
                <span class="mat-title">{{ m.title }}</span>
              </div>
              <div class="mat-meta">
                <span>{{ formatSize(m.fileSize) }}</span>
                <span>·</span>
                <span>{{ m.auditStatus === 'PASSED' ? '已过审' : '待审核' }}</span>
              </div>
            </div>
            <el-empty v-if="!matLoading && !materials.length" description="没有符合条件的素材" :image-size="60" />
          </div>
        </div>
      </div>

      <!-- 右：识别 + 配置 + 进度 + 结果 -->
      <div class="col right">
        <!-- 识别结果 -->
        <div class="card" v-if="preview">
          <div class="head">
            <span class="pt">② 识别结果</span>
            <el-tag size="small" :type="preview.docKind === 'SLIDES' ? 'success' : preview.docKind === 'VIDEO' ? 'warning' : 'primary'" effect="light">
              {{ preview.docKind === 'SLIDES' ? '演示文稿 · 逐页讲解' : preview.docKind === 'VIDEO' ? '视频 · 语音识别提炼' : '文档 · 逐段讲解' }}
            </el-tag>
          </div>
          <div class="detect">
            <div class="d-main">{{ preview.detected }}</div>
            <div class="d-reason">{{ preview.reason }}</div>
            <el-alert v-if="isVideoSrc && preview.hasAudio === false"
                      type="warning" title="该视频没有音轨，无法提取语音文字" :closable="false" class="mt6" />
            <el-collapse class="pg-collapse" v-if="preview.pages.length">
              <el-collapse-item :title="`查看 ${preview.pageCount} 个讲解单元`">
                <div v-for="p in preview.pages" :key="p.no" class="pg-row">
                  <span class="pg-no">{{ p.no }}</span>
                  <span class="pg-title">{{ p.title || '(无标题)' }}</span>
                  <span class="pg-chars">{{ p.chars }} 字</span>
                </div>
              </el-collapse-item>
            </el-collapse>
          </div>
        </div>
        <div class="card empty-tip" v-else>
          <el-empty description="先在左侧选择一份 PPT / Word / PDF / 视频素材" :image-size="70" />
        </div>

        <!-- 配置 -->
        <div class="card" v-if="preview">
          <div class="head"><span class="pt">③ 创作配置</span></div>
          <div class="cfg">
            <div class="cfg-row">
              <span class="cfg-label">产物</span>
              <el-checkbox-group v-if="isVideoSrc" v-model="outputs" @change="onOutputsChange">
                <el-checkbox value="transcript">📄 逐段文字稿（自动生成）</el-checkbox>
                <el-checkbox value="ppt">📑 提炼讲义 PPT</el-checkbox>
              </el-checkbox-group>
              <el-checkbox-group v-else v-model="outputs" @change="onOutputsChange">
                <el-checkbox value="video">🎬 讲解视频（自动播放）</el-checkbox>
                <el-checkbox value="audio">🎧 整段音频</el-checkbox>
                <el-checkbox value="ppt">📑 讲义 PPT</el-checkbox>
              </el-checkbox-group>
            </div>
            <div class="cfg-row" v-if="isVideoSrc">
              <span class="cfg-label">识别引擎</span>
              <div class="asr-tip">Whisper 语音识别（中文优化）：抽取音轨 → 逐句转写 → 繁简归一与术语纠错 → 语义分段 → 提炼摘要、关键词与讲义大纲</div>
            </div>
            <template v-else>
            <div class="cfg-row">
              <span class="cfg-label">画面</span>
              <el-radio-group v-model="form.renderMode">
                <el-radio value="ORIGINAL">
                  保留原貌
                  <span class="radio-tip">原文档页面直接成片</span>
                </el-radio>
                <el-radio value="SLIDES">
                  重排讲义
                  <span class="radio-tip">生成 16:9 深色讲义 PPT</span>
                </el-radio>
              </el-radio-group>
            </div>
            <div class="cfg-row">
              <span class="cfg-label">演说词</span>
              <el-radio-group v-model="form.scriptSource">
                <el-radio value="GENERATED">
                  AI 逐页撰写
                  <span class="radio-tip">按要点生成一句口播</span>
                </el-radio>
                <el-radio value="ORIGINAL">
                  原文即演说词
                  <span class="radio-tip">Word/PDF 推荐整段朗读</span>
                </el-radio>
              </el-radio-group>
            </div>
            <div class="cfg-row">
              <span class="cfg-label">音色</span>
              <div class="voice-list">
                <div v-for="v in voices" :key="v.id" class="voice" :class="{ active: form.voice === v.id }" @click="form.voice = v.id">
                  <div class="v-name">{{ v.name }}</div>
                  <div class="v-tag">{{ v.tag }} · {{ v.desc }}</div>
                </div>
              </div>
            </div>
            <div class="cfg-row">
              <span class="cfg-label">语速</span>
              <el-radio-group v-model="form.rate">
                <el-radio value="-15%">慢速</el-radio>
                <el-radio value="-5%">平缓</el-radio>
                <el-radio value="+0%">标准</el-radio>
                <el-radio value="+10%">轻快</el-radio>
              </el-radio-group>
            </div>
            </template>
          </div>
          <div class="actions">
            <el-button type="primary" size="large" :icon="isVideoSrc ? 'Document' : 'VideoCamera'" :loading="running"
                       :disabled="isVideoSrc && preview.hasAudio === false" @click="start">
              {{ isVideoSrc ? '开始提炼' : '开始创作' }}
            </el-button>
            <span class="est" v-if="isVideoSrc">
              原片 {{ fmtDur(preview.duration ?? 0) }} · 识别约需 30~60 秒
            </span>
            <span class="est" v-else-if="preview">预计 {{ estSeconds }} 页画面 · 约 {{ Math.max(30, Math.round(estSeconds * 14)) }} 秒生成</span>
          </div>
        </div>

        <!-- 进度 / 结果 -->
        <div class="card" v-if="work">
          <div class="head">
            <span class="pt">④ 生成进度</span>
            <el-tag size="small" :type="statusType(work.status)" effect="light">{{ statusLabel(work.status) }}</el-tag>
          </div>
          <template v-if="work.status === 'RUNNING' || work.status === 'PENDING'">
            <el-progress :percentage="work.progress" :stroke-width="14" striped striped-flow />
            <div class="stage-text">{{ work.stageText || '处理中…' }}</div>
          </template>
          <template v-else-if="work.status === 'FAILED'">
            <el-alert type="error" :title="work.errorMsg || '创作失败'" show-icon :closable="false" />
            <el-button class="mt10" type="warning" plain :icon="'RefreshRight'" @click="retry">重试</el-button>
          </template>
          <template v-else-if="work.status === 'SUCCESS'">
            <!-- 视频解读结果 -->
            <div v-if="work.docKind === 'VIDEO'" class="vresult">
              <div class="vr-top">
                <img v-if="work.coverUrl" :src="work.coverUrl" class="vr-cover" />
                <div class="vr-side">
                  <div class="r-title">{{ work.title }}</div>
                  <div class="r-info">{{ work.detected || '视频解读' }} · 提炼 {{ work.pageCount }} 段 / 约 {{ fmtDur(work.durationSec) }}</div>
                  <div class="r-info" v-if="work.reason">{{ work.reason }}</div>
                  <div class="r-ops">
                    <a v-if="work.transcriptUrl" :href="work.transcriptUrl" download class="dl">下载文字稿 TXT</a>
                    <a v-if="work.transcriptUrl" :href="work.transcriptUrl.replace('.txt', '.srt')" download class="dl">下载字幕 SRT</a>
                    <a v-if="work.pptUrl" :href="work.pptUrl" download class="dl">下载提炼 PPT</a>
                    <el-button :icon="'RefreshRight'" text @click="restart">再提炼一份</el-button>
                  </div>
                </div>
              </div>
              <div class="vr-summary" v-if="work.summary">
                <div class="vs-label">内容摘要</div>
                <div class="vs-text">{{ work.summary }}</div>
                <div class="vs-kw" v-if="kwList.length">
                  <el-tag v-for="k in kwList" :key="k" size="small" effect="plain" type="warning" class="kw-tag">{{ k }}</el-tag>
                </div>
              </div>
            </div>

            <!-- 文档创作结果 -->
            <div v-else class="result">
              <video v-if="work.videoUrl" :src="work.videoUrl" controls class="player" :poster="work.coverUrl" />
              <div class="side-outputs">
                <div class="r-meta">
                  <div class="r-title">{{ work.title }}</div>
                  <div class="r-info">
                    {{ work.pageCount }} 个单元 · 成片约 {{ fmtDur(work.durationSec) }} ·
                    {{ work.docKind === 'SLIDES' ? '演示逐页讲解' : '文档逐段讲解' }}
                  </div>
                </div>
                <div class="r-ops">
                  <el-button v-if="work.audioUrl" type="primary" plain :icon="'Headset'" @click="playAudio">播放整段音频</el-button>
                  <a v-if="work.audioUrl" :href="work.audioUrl" download class="dl">下载音频 MP3</a>
                  <a v-if="work.videoUrl" :href="work.videoUrl" download class="dl">下载视频 MP4</a>
                  <a v-if="work.pptUrl" :href="work.pptUrl" download class="dl">下载讲义 PPT</a>
                  <el-button :icon="'RefreshRight'" text @click="restart">再创作一份</el-button>
                </div>
                <audio v-if="audioPlaying" :src="work.audioUrl" controls autoplay style="width: 100%" />
              </div>
            </div>

            <!-- 逐段内容 -->
            <div class="seg-head">
              <span class="pt">{{ work.docKind === 'VIDEO' ? `逐段文字稿（共 ${segments.length} 段）` : `逐单元演说词（共 ${segments.length} 段）` }}</span>
              <span class="seg-tip" v-if="work.docKind !== 'VIDEO'">点击右侧按钮可单独试听该段配音</span>
              <span class="seg-tip" v-else>时间戳为该段在原视频中的位置</span>
            </div>
            <div class="segs">
              <div v-for="s in segments" :key="s.id" class="seg">
                <img v-if="s.imageUrl" :src="s.imageUrl" class="seg-img" loading="lazy" />
                <div class="seg-body">
                  <div class="seg-title">
                    <span class="seg-no">{{ s.pageNo }}</span>
                    {{ s.title || `第 ${s.pageNo} 段` }}
                    <span class="seg-dur">{{ work.docKind === 'VIDEO' ? `时长 ${(s.durationMs / 1000).toFixed(1)}s` : `${(s.durationMs / 1000).toFixed(1)}s` }}</span>
                  </div>
                  <div class="seg-script">{{ s.script }}</div>
                </div>
                <el-button v-if="s.audioUrl" size="small" circle :icon="'VideoPlay'" class="seg-play" @click="playSeg(s)" />
              </div>
            </div>
            <audio v-if="segPlaying" :src="segPlaying" controls autoplay class="seg-audio" @ended="segPlaying = ''" />
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { formatSize } from '@/utils/format'
import { libraryOptions, listMaterials } from '@/api/material'
import {
  studioCreate, studioDetail, studioPreview, studioRetry, studioVoices,
  type CreationSegment, type CreationWork, type ParsePreview, type VoiceOpt
} from '@/api/creation'

const router = useRouter()

const libs = ref<{ id: number; name: string }[]>([])
const libId = ref<number | undefined>()
const fileType = ref('')
const keyword = ref('')
const matLoading = ref(false)
const materials = ref<{ id: number; title: string; fileType: string; fileSize: number; auditStatus: string }[]>([])
const picked = ref<{ id: number; title: string; fileType: string } | null>(null)

const preview = ref<ParsePreview | null>(null)
const previewing = ref(false)
const voices = ref<VoiceOpt[]>([])

const outputs = ref<string[]>(['video', 'audio'])
const form = reactive({
  renderMode: 'ORIGINAL' as string,
  scriptSource: 'GENERATED' as string,
  voice: 'zh-CN-YunxiNeural',
  rate: '+0%'
})

const work = ref<CreationWork | null>(null)
const segments = ref<CreationSegment[]>([])
const running = ref(false)
let pollTimer: number | null = null
const audioPlaying = ref(false)
const segPlaying = ref('')

const estSeconds = computed(() => preview.value?.pageCount ?? 0)

const kwList = computed(() =>
  (work.value?.keywords || '').split(',').map((k) => k.trim()).filter(Boolean).slice(0, 10)
)

function typeLabel(t: string) {
  return t === 'ppt' ? 'PPT' : t === 'doc' ? 'Word' : t === 'video' ? '视频' : t.toUpperCase()
}

const isVideoSrc = computed(() => preview.value?.sourceType === 'video' || preview.value?.docKind === 'VIDEO')

function onOutputsChange() {
  if (!outputs.value.length) {
    outputs.value = isVideoSrc.value ? ['transcript'] : ['video']
  }
}

async function loadLibs() {
  try {
    libs.value = await libraryOptions()
  } catch {
    /* ignore */
  }
}

async function loadMaterials() {
  matLoading.value = true
  try {
    const r = await listMaterials({
      libraryId: libId.value,
      fileType: fileType.value || undefined,
      keyword: keyword.value || undefined,
      page: 1,
      size: 100
    })
    materials.value = (r.records ?? []).filter((m) => ['ppt', 'doc', 'pdf', 'video'].includes(String(m.fileType).toLowerCase()))
  } catch (e) {
    ElMessage.error((e as { msg?: string }).msg || '素材加载失败')
  } finally {
    matLoading.value = false
  }
}

async function pick(m: { id: number; title: string; fileType: string }) {
  picked.value = m
  preview.value = null
  work.value = null
  segments.value = []
  previewing.value = true
  try {
    preview.value = await studioPreview(m.id)
    // 视频素材：默认产出文字稿 + 提炼 PPT
    if (preview.value.docKind === 'VIDEO') {
      outputs.value = ['transcript', 'ppt']
      return
    }
    // 文档型默认原文口播，幻灯片型默认逐页生成
    form.scriptSource = preview.value.docKind === 'DOCUMENT' ? 'ORIGINAL' : 'GENERATED'
    if (preview.value.docKind === 'DOCUMENT' && preview.value.sourceType !== 'pdf') {
      form.renderMode = 'ORIGINAL'
    }
  } catch (e) {
    ElMessage.error((e as { msg?: string; message?: string }).msg || '解析失败：文件可能已损坏')
  } finally {
    previewing.value = false
  }
}

async function start() {
  if (!picked.value || !preview.value) return
  running.value = true
  try {
    const w = await studioCreate({
      materialId: picked.value.id,
      renderMode: form.renderMode,
      scriptSource: form.scriptSource,
      voice: form.voice,
      rate: form.rate,
      wantVideo: !isVideoSrc.value && outputs.value.includes('video'),
      wantAudio: !isVideoSrc.value && outputs.value.includes('audio'),
      wantPpt: outputs.value.includes('ppt')
    })
    work.value = w
    startPolling(w.id)
    ElMessage.success('任务已提交，开始生成…')
  } catch (e) {
    ElMessage.error((e as { msg?: string; message?: string }).msg || '提交失败')
  } finally {
    running.value = false
  }
}

function startPolling(id: number) {
  stopPolling()
  pollTimer = window.setInterval(async () => {
    try {
      const d = await studioDetail(id)
      work.value = d.work
      segments.value = d.segments
      if (d.work.status === 'SUCCESS') {
        stopPolling()
        ElMessage.success('创作完成')
      } else if (d.work.status === 'FAILED') {
        stopPolling()
      }
    } catch {
      /* 轮询失败忽略 */
    }
  }, 2500)
}

function stopPolling() {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
}

async function retry() {
  if (!work.value) return
  const w = await studioRetry(work.value.id)
  work.value = w
  startPolling(w.id)
}

function restart() {
  work.value = null
  segments.value = []
  preview.value = null
  picked.value = null
}

function playAudio() {
  audioPlaying.value = true
}

function playSeg(s: CreationSegment) {
  if (!s.audioUrl) return
  segPlaying.value = s.audioUrl
}

function fmtDur(sec: number) {
  const m = Math.floor(sec / 60)
  const s = Math.round(sec % 60)
  return m ? `${m} 分 ${s} 秒` : `${s} 秒`
}

function statusType(s: string) {
  return s === 'SUCCESS' ? 'success' : s === 'FAILED' ? 'danger' : s === 'RUNNING' ? 'warning' : 'info'
}

function statusLabel(s: string) {
  return { PENDING: '排队中', RUNNING: '生成中', SUCCESS: '已完成', FAILED: '失败' }[s] ?? s
}

onMounted(async () => {
  await loadLibs()
  await loadMaterials()
  try {
    voices.value = await studioVoices()
  } catch {
    /* ignore */
  }
})

onBeforeUnmount(stopPolling)
</script>

<style scoped>
.studio { display: flex; flex-direction: column; }

.banner {
  display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap;
  background: linear-gradient(120deg, #7c2d12, #ea580c 55%, #fdba74);
  color: #fff; border-radius: 12px; padding: 18px 22px; margin-bottom: 14px;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 12.5px; opacity: .93; margin-top: 6px; line-height: 1.7; max-width: 860px; }

.cols { display: grid; grid-template-columns: 340px 1fr; gap: 14px; align-items: start; }
.card { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 14px 18px; margin-bottom: 12px; }
.head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
.pt { font-weight: 700; color: #1e293b; font-size: 14px; }
.filters { display: flex; gap: 8px; margin-bottom: 10px; }

/* 素材池 */
.mat-list { display: flex; flex-direction: column; gap: 8px; max-height: 520px; overflow: auto; min-height: 120px; }
.mat { border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; cursor: pointer; transition: all .15s; }
.mat:hover { border-color: #fdba74; background: #fff7ed; }
.mat.active { border-color: #ea580c; background: #fff7ed; }
.mat-top { display: flex; align-items: center; gap: 8px; }
.ftag { flex: none; font-size: 11px; font-weight: 700; padding: 2px 7px; border-radius: 5px; color: #fff; }
.ftag.ppt { background: #dc2626; }
.ftag.doc { background: var(--c-primary); }
.ftag.pdf { background: #d97706; }
.ftag.video { background: #0d9488; }
.mat-title { font-size: 13px; font-weight: 600; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mat-meta { font-size: 11.5px; color: #94a3b8; margin-top: 5px; }

/* 识别结果 */
.detect { display: flex; flex-direction: column; gap: 6px; }
.d-main { font-size: 15px; font-weight: 700; color: #0f172a; }
.d-reason { font-size: 12.5px; color: #64748b; line-height: 1.7; }
.pg-collapse { border: none; }
.pg-collapse :deep(.el-collapse-item__header) { font-size: 12.5px; color: #64748b; height: 34px; }
.pg-row { display: flex; gap: 10px; align-items: center; padding: 5px 0; border-bottom: 1px dashed #f1f5f9; font-size: 12.5px; }
.pg-no { color: #ea580c; font-weight: 700; width: 26px; }
.pg-title { flex: 1; color: #334155; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pg-chars { color: #94a3b8; }

/* 配置 */
.cfg { display: flex; flex-direction: column; gap: 12px; }
.cfg-row { display: flex; gap: 12px; align-items: flex-start; }
.cfg-label { flex: none; width: 52px; font-size: 13px; font-weight: 600; color: #475569; line-height: 30px; }
.radio-tip { font-size: 11px; color: #94a3b8; margin-left: 4px; }
.voice-list { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; flex: 1; }
.voice { border: 1px solid #eef2f7; border-radius: 10px; padding: 8px 10px; cursor: pointer; transition: all .15s; }
.voice:hover { border-color: #fdba74; }
.voice.active { border-color: #ea580c; background: #fff7ed; }
.v-name { font-size: 12.5px; font-weight: 700; color: #1e293b; }
.v-tag { font-size: 11px; color: #94a3b8; margin-top: 3px; line-height: 1.5; }

.actions { display: flex; align-items: center; gap: 14px; margin-top: 14px; }
.est { font-size: 12px; color: #94a3b8; }

/* 进度与结果 */
.mt10 { margin-top: 10px; }
.stage-text { font-size: 12.5px; color: #64748b; margin-top: 10px; }
.result { display: flex; gap: 14px; margin-top: 4px; }
.player { width: 62%; max-width: 640px; aspect-ratio: 16/9; background: #0b1220; border-radius: 10px; }
.side-outputs { flex: 1; display: flex; flex-direction: column; gap: 10px; }
.r-title { font-size: 15px; font-weight: 700; color: #0f172a; }
.r-info { font-size: 12.5px; color: #64748b; margin-top: 4px; }
.r-ops { display: flex; flex-direction: column; gap: 8px; align-items: flex-start; }
.dl { font-size: 12.5px; color: #ea580c; text-decoration: none; }
.dl:hover { text-decoration: underline; }

.seg-head { display: flex; align-items: baseline; gap: 10px; margin-top: 16px; }
.seg-tip { font-size: 11.5px; color: #94a3b8; }
.segs { display: flex; flex-direction: column; gap: 8px; margin-top: 8px; max-height: 520px; overflow: auto; }
.seg { display: flex; gap: 12px; border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; align-items: center; position: relative; }
.seg-img { width: 128px; aspect-ratio: 16/9; object-fit: cover; border-radius: 8px; background: #0b1220; flex: none; }
.seg-body { flex: 1; min-width: 0; }
.seg-title { font-size: 13px; font-weight: 700; color: #1e293b; display: flex; align-items: center; gap: 8px; }
.seg-no { background: #fff7ed; color: #ea580c; border-radius: 5px; padding: 1px 7px; font-size: 11.5px; font-weight: 700; }
.seg-dur { font-size: 11px; color: #94a3b8; font-weight: 500; margin-left: auto; }
.seg-script { font-size: 12.5px; color: #475569; line-height: 1.8; margin-top: 6px; }
.seg-play { position: absolute; right: 12px; bottom: 10px; }
.seg-audio { width: 100%; margin-top: 10px; }

.empty-tip { min-height: 180px; display: grid; place-items: center; }

/* 视频解读结果 */
.vresult { display: flex; flex-direction: column; gap: 12px; }
.vr-top { display: flex; gap: 14px; }
.vr-cover { width: 280px; aspect-ratio: 16/9; object-fit: cover; border-radius: 10px; background: #0b1220; flex: none; }
.vr-side { flex: 1; display: flex; flex-direction: column; gap: 8px; min-width: 0; }
.vr-summary { background: #f8fafc; border: 1px solid #eef2f7; border-radius: 10px; padding: 12px 16px; }
.vs-label { font-size: 12px; font-weight: 700; color: #ea580c; margin-bottom: 6px; }
.vs-text { font-size: 13px; color: #334155; line-height: 1.9; }
.vs-kw { margin-top: 10px; display: flex; flex-wrap: wrap; gap: 6px; }
.kw-tag { --el-tag-border-color: #fed7aa; --el-tag-bg-color: #fff7ed; --el-tag-text-color: #c2410c; }
.mt6 { margin-top: 6px; }
.asr-tip { flex: 1; font-size: 12px; color: #64748b; line-height: 1.8; background: #f8fafc; border-radius: 8px; padding: 8px 12px; }
</style>
