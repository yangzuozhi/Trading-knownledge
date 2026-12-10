<script setup lang="ts">
/**
 * 作品浏览抽屉：成片播放 / 逐段演说词 / 文字稿 / 讲义在线预览 / 产物下载。
 * 讲义（pptx）浏览器无法直出，走 /api/media/work/{id}/preview 转 PDF 后 iframe 预览。
 */
import { computed, ref, watch } from 'vue'
import { studioDetail, type CreationSegment, type CreationWork } from '@/api/creation'
import { workTickets, type WorkTickets } from '@/api/media'
import FileViewer from './FileViewer.vue'

const props = defineProps<{ modelValue: boolean; workId?: number }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const work = ref<CreationWork | null>(null)
const segments = ref<CreationSegment[]>([])
const tickets = ref<WorkTickets | null>(null)
const loading = ref(false)
const failed = ref('')
const tab = ref('media')
const segSrc = ref('')
const transcript = ref('')
const transcriptLoading = ref(false)

function typeLabel(t?: string) {
  return t === 'ppt' ? 'PPT' : t === 'doc' ? 'Word' : t === 'video' ? '视频' : 'PDF'
}

function fmtDur(sec?: number) {
  if (!sec) return '—'
  const m = Math.floor(sec / 60)
  const s = Math.round(sec % 60)
  return `${m}:${String(s).padStart(2, '0')}`
}

const tabs = computed(() => {
  const list: { name: string; label: string }[] = [{ name: 'media', label: '成片播放' }]
  if (segments.value.length) list.push({ name: 'segments', label: `逐段讲解 (${segments.value.length})` })
  if (work.value?.transcriptUrl) list.push({ name: 'transcript', label: '文字稿' })
  if (tickets.value?.convertible) list.push({ name: 'ppt', label: '讲义预览' })
  list.push({ name: 'files', label: '产物文件' })
  return list
})

const files = computed(() => {
  const w = work.value
  if (!w) return []
  return [
    { label: '讲解视频', hint: 'MP4 · 1920×1080', url: w.videoUrl },
    { label: '配音音频', hint: 'MP3', url: w.audioUrl },
    { label: '讲义 PPT', hint: 'PPTX', url: w.pptUrl },
    { label: '文字稿', hint: 'TXT', url: w.transcriptUrl },
    { label: '字幕文件', hint: 'SRT', url: w.transcriptUrl ? w.transcriptUrl.replace('.txt', '.srt') : '' }
  ].filter((f) => !!f.url)
})

async function load() {
  if (!props.workId) return
  loading.value = true
  failed.value = ''
  transcript.value = ''
  segSrc.value = ''
  try {
    const d = await studioDetail(props.workId)
    work.value = d.work
    segments.value = d.segments ?? []
    tab.value = 'media'
    if (d.work.pptUrl) {
      tickets.value = await workTickets(props.workId).catch(() => null)
    } else {
      tickets.value = null
    }
  } catch (e) {
    failed.value = (e as { message?: string }).message || '作品加载失败'
  } finally {
    loading.value = false
  }
}

async function loadTranscript() {
  if (transcript.value || transcriptLoading.value || !work.value?.transcriptUrl) return
  transcriptLoading.value = true
  try {
    const r = await fetch(work.value.transcriptUrl)
    transcript.value = r.ok ? await r.text() : '文字稿读取失败'
  } catch {
    transcript.value = '文字稿读取失败'
  } finally {
    transcriptLoading.value = false
  }
}

watch(
  () => props.modelValue,
  (v) => v && load()
)
watch(tab, (v) => {
  if (v === 'transcript') loadTranscript()
})
</script>

<template>
  <el-drawer v-model="visible" size="82%" :with-header="false" class="wv-drawer" destroy-on-close>
    <div class="wv" v-loading="loading">
      <header class="wv-head">
        <div class="wv-title-wrap">
          <span class="wv-badge">{{ typeLabel(work?.sourceType) }}</span>
          <div>
            <div class="wv-title">{{ work?.title || '作品浏览' }}</div>
            <div class="wv-sub">
              <span v-if="work">{{ work.workNo }}</span>
              <span v-if="work">· {{ work.pageCount }} 个单元</span>
              <span v-if="work">· 成片 {{ fmtDur(work.durationSec) }}</span>
              <span v-if="work?.createTime">· {{ (work.createTime || '').replace('T', ' ').slice(0, 16) }}</span>
            </div>
          </div>
        </div>
        <div class="wv-ops">
          <a v-if="work?.videoUrl" :href="work.videoUrl" download class="wv-dl">下载视频</a>
          <el-button size="small" text :icon="'Close'" @click="visible = false" />
        </div>
      </header>

      <div v-if="failed" class="wv-error">
        <el-result icon="warning" title="无法浏览该作品" :sub-title="failed" />
      </div>

      <div v-else class="wv-body">
        <div class="wv-tabs">
          <el-radio-group v-model="tab" size="small">
            <el-radio-button v-for="t in tabs" :key="t.name" :value="t.name">{{ t.label }}</el-radio-button>
          </el-radio-group>
        </div>

        <!-- 成片 -->
        <div v-if="tab === 'media'" class="wv-pane">
          <video v-if="work?.videoUrl" :src="work.videoUrl" controls playsinline :poster="work.coverUrl"
                 class="wv-player" />
          <div v-else class="wv-cover-wrap">
            <img v-if="work?.coverUrl" :src="work.coverUrl" class="wv-cover" />
            <div v-else class="wv-cover-fallback">{{ typeLabel(work?.sourceType) }}</div>
            <div class="wv-cover-tip">
              {{ work?.audioUrl ? '该作品只生成了语音，可听下方音频或下载 MP3' : '该作品只生成了讲义，可在「讲义预览」中查看' }}
            </div>
          </div>
          <audio v-if="work?.audioUrl" :src="work.audioUrl" controls class="wv-audio" />
          <div class="wv-summary" v-if="work?.docKind === 'VIDEO' && work?.summary">
            <div class="ws-label">内容摘要</div>
            <div class="ws-text">{{ work.summary }}</div>
            <div class="ws-kw" v-if="work.keywords">
              <el-tag v-for="k in work.keywords.split(',').slice(0, 10)" :key="k" size="small" effect="plain">
                {{ k.trim() }}
              </el-tag>
            </div>
          </div>
        </div>

        <!-- 逐段讲解 -->
        <div v-else-if="tab === 'segments'" class="wv-pane">
          <div v-for="s in segments" :key="s.id" class="seg">
            <img v-if="s.imageUrl" :src="s.imageUrl" class="seg-img" loading="lazy" />
            <div class="seg-body">
              <div class="seg-title">
                <span class="seg-no">{{ s.pageNo }}</span>{{ s.title || `第 ${s.pageNo} 段` }}
                <span v-if="s.durationMs" class="seg-dur">{{ fmtDur(s.durationMs / 1000) }}</span>
              </div>
              <div class="seg-script">{{ s.script }}</div>
            </div>
            <el-button v-if="s.audioUrl" size="small" circle :icon="'VideoPlay'"
                       @click="segSrc = segSrc === s.audioUrl ? '' : (s.audioUrl || '')" />
          </div>
          <audio v-if="segSrc" :src="segSrc" controls autoplay class="wv-audio" @ended="segSrc = ''" />
        </div>

        <!-- 文字稿 -->
        <div v-else-if="tab === 'transcript'" class="wv-pane">
          <div v-if="transcriptLoading" class="wv-hint">正在读取文字稿…</div>
          <pre v-else class="wv-pre">{{ transcript }}</pre>
        </div>

        <!-- 讲义预览 -->
        <div v-else-if="tab === 'ppt'" class="wv-pane">
          <FileViewer :pdf-src="tickets?.previewUrl" :ext="'pdf'" :name="work?.title" :loading="loading" />
          <div class="wv-tip">讲义以 PDF 版式预览，下载 PPTX 可编辑原稿。</div>
        </div>

        <!-- 文件清单 -->
        <div v-else class="wv-pane">
          <div class="file-list">
            <div v-for="f in files" :key="f.label" class="file-row">
              <div>
                <div class="fr-label">{{ f.label }}</div>
                <div class="fr-hint">{{ f.hint }}</div>
              </div>
              <a :href="f.url" download class="wv-dl">下载</a>
            </div>
            <el-empty v-if="!files.length" description="该作品没有可下载产物" :image-size="90" />
          </div>
        </div>
      </div>
    </div>
  </el-drawer>
</template>

<style scoped>
.wv { height: 100%; display: flex; flex-direction: column; background: #f8fafc; }
.wv-head {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  padding: 12px 18px; background: #fff; border-bottom: 1px solid #eef2f7;
}
.wv-title-wrap { display: flex; align-items: center; gap: 12px; min-width: 0; }
.wv-badge {
  flex: none; font-size: 11px; font-weight: 700; color: #0f766e; background: #ccfbf1;
  border-radius: 6px; padding: 6px 9px;
}
.wv-title { font-size: 15px; font-weight: 700; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 52vw; }
.wv-sub { font-size: 12px; color: #94a3b8; margin-top: 3px; display: flex; gap: 4px; flex-wrap: wrap; }
.wv-ops { display: flex; gap: 10px; align-items: center; flex: none; }

.wv-body { flex: 1; display: flex; flex-direction: column; gap: 12px; padding: 14px 18px 18px; min-height: 0; }
.wv-tabs { flex: none; }
.wv-pane { flex: 1; min-height: 0; overflow: auto; display: flex; flex-direction: column; gap: 10px; }
.wv-pane :deep(.fv) { flex: 1; }

.wv-player { width: 100%; max-height: 68vh; background: #0b1220; border-radius: 10px; }
.wv-cover-wrap { display: flex; flex-direction: column; gap: 8px; }
.wv-cover { width: 100%; max-height: 60vh; object-fit: contain; border-radius: 10px; background: #0b1220; }
.wv-cover-fallback {
  height: 240px; display: grid; place-items: center; border-radius: 10px;
  background: linear-gradient(135deg, #134e4a, #0d9488); color: #fff; font-size: 30px; font-weight: 800; letter-spacing: 4px;
}
.wv-cover-tip { font-size: 12.5px; color: #94a3b8; }
.wv-audio { width: 100%; }
.wv-summary { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 14px; }
.ws-label { font-size: 12px; font-weight: 700; color: #c2410c; margin-bottom: 4px; }
.ws-text { font-size: 12.5px; color: #334155; line-height: 1.85; }
.ws-kw { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }

.seg { display: flex; gap: 10px; background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; align-items: center; }
.seg-img { width: 128px; aspect-ratio: 16/9; object-fit: cover; border-radius: 8px; flex: none; background: #0b1220; }
.seg-body { flex: 1; min-width: 0; }
.seg-title { font-size: 13px; font-weight: 700; color: #1e293b; display: flex; gap: 8px; align-items: center; }
.seg-no { background: #f1f5f9; color: #0f766e; border-radius: 5px; padding: 1px 7px; font-size: 11.5px; }
.seg-dur { font-size: 11px; color: #94a3b8; font-weight: 500; }
.seg-script { font-size: 12.5px; color: #475569; line-height: 1.8; margin-top: 4px; }

.wv-pre {
  margin: 0; background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 16px 18px;
  white-space: pre-wrap; word-break: break-word; font-size: 13px; line-height: 2; color: #334155;
  font-family: inherit;
}
.wv-hint { color: #94a3b8; font-size: 13px; padding: 40px 0; text-align: center; }
.wv-tip { font-size: 12px; color: #94a3b8; }
.wv-dl {
  font-size: 12.5px; color: #ea580c; text-decoration: none;
  border: 1px solid #fdba74; padding: 4px 12px; border-radius: 6px;
}
.wv-dl:hover { background: #fff7ed; }

.file-list { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 4px 16px; }
.file-row { display: flex; align-items: center; justify-content: space-between; padding: 12px 0; border-bottom: 1px solid #f4f7fb; }
.file-row:last-child { border-bottom: none; }
.fr-label { font-size: 13px; font-weight: 600; color: #1e293b; }
.fr-hint { font-size: 11.5px; color: #94a3b8; margin-top: 2px; }
.wv-error { flex: 1; display: grid; place-items: center; }
</style>
