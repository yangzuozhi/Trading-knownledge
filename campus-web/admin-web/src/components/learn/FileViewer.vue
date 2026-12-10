<script setup lang="ts">
/**
 * 通用文件预览器：按扩展名决定渲染方式。
 * 图片 <img> / 视频 <video> / 音频 <audio> / PDF（含 Office 转出的 PDF）<iframe> / 文本 <pre>。
 * 其余格式给下载引导，不做假预览。
 */
import { computed, ref, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    /** 原件直连地址（带票据） */
    src?: string
    /** 文档 PDF 预览地址（Office 转换后） */
    pdfSrc?: string
    /** 文件扩展名，如 pdf / pptx / mp4 */
    ext?: string
    name?: string
    /** 正在取票 / 转换 */
    loading?: boolean
  }>(),
  { src: '', pdfSrc: '', ext: '', name: '', loading: false }
)

const IMG = ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp', 'svg', 'avif']
const VIDEO = ['mp4', 'webm', 'mov', 'mkv', 'm4v', 'ogv']
const AUDIO = ['mp3', 'wav', 'm4a', 'aac', 'ogg', 'flac']
const TEXT = ['txt', 'md', 'srt', 'json', 'csv', 'log']
const OFFICE = ['ppt', 'pptx', 'doc', 'docx', 'xls', 'xlsx', 'odt', 'odp', 'ods', 'rtf', 'wps']

const kind = computed(() => {
  const e = (props.ext || '').toLowerCase()
  if (OFFICE.includes(e)) return 'office'
  if (IMG.includes(e)) return 'image'
  if (VIDEO.includes(e)) return 'video'
  if (AUDIO.includes(e)) return 'audio'
  if (e === 'pdf') return 'pdf'
  if (TEXT.includes(e)) return 'text'
  return 'unknown'
})

/** Office 有预览地址时降级为 PDF 渲染 */
const effective = computed(() => (kind.value === 'office' && props.pdfSrc ? 'pdf' : kind.value))

const textBody = ref('')
const textErr = ref('')
const textLoading = ref(false)

async function loadText() {
  textBody.value = ''
  textErr.value = ''
  if (!props.src || effective.value !== 'text') return
  textLoading.value = true
  try {
    const resp = await fetch(props.src)
    if (!resp.ok) throw new Error(String(resp.status))
    textBody.value = await resp.text()
    if (textBody.value.length > 200000) textBody.value = textBody.value.slice(0, 200000) + '\n\n…（内容过长，仅显示前 20 万字符）'
  } catch (e) {
    textErr.value = '文本加载失败：' + (e as Error).message
  } finally {
    textLoading.value = false
  }
}

watch(() => [props.src, props.ext, props.pdfSrc], loadText, { immediate: true })
</script>

<template>
  <div class="fv" v-loading="loading" element-loading-text="正在准备预览…">
    <!-- 图片 -->
    <div v-if="effective === 'image'" class="fv-stage">
      <img v-if="src" :src="src" :alt="name" class="fv-img" />
    </div>

    <!-- 视频 -->
    <div v-else-if="effective === 'video'" class="fv-stage dark">
      <video v-if="src" :src="src" controls playsinline preload="metadata" class="fv-media" />
    </div>

    <!-- 音频 -->
    <div v-else-if="effective === 'audio'" class="fv-audio">
      <div class="fv-audio-ico">♪</div>
      <div class="fv-audio-name">{{ name || '音频文件' }}</div>
      <audio v-if="src" :src="src" controls class="fv-audio-bar" />
    </div>

    <!-- PDF / Office 转 PDF -->
    <iframe v-else-if="effective === 'pdf'" :src="pdfSrc || src" class="fv-frame" :title="name" />

    <!-- 纯文本 -->
    <div v-else-if="effective === 'text'" class="fv-text">
      <div v-if="textLoading" class="fv-hint">正在读取文本…</div>
      <pre v-else-if="textBody" class="fv-pre">{{ textBody }}</pre>
      <div v-else class="fv-hint">{{ textErr || '暂无可显示内容' }}</div>
    </div>

    <!-- 无法预览 -->
    <div v-else class="fv-fallback">
      <div class="fv-fb-ico">{{ (ext || 'FILE').toUpperCase().slice(0, 4) }}</div>
      <div class="fv-fb-title">该格式暂不支持在线预览</div>
      <div class="fv-fb-desc">
        {{ name || '文件' }} 可下载后用本地软件打开；文档类（PPT / Word / Excel）通常会自动转成 PDF 预览，
        转换失败时请下载原件。
      </div>
    </div>
  </div>
</template>

<style scoped>
.fv { height: 100%; min-height: 320px; display: flex; flex-direction: column; }
.fv-stage {
  flex: 1; display: flex; align-items: center; justify-content: center;
  background: #f1f5f9; border-radius: 10px; overflow: auto; min-height: 320px;
}
.fv-stage.dark { background: #0b1220; }
.fv-img { max-width: 100%; max-height: 100%; object-fit: contain; display: block; }
.fv-media { width: 100%; max-height: 100%; background: #000; border-radius: 10px; }
.fv-frame { flex: 1; width: 100%; min-height: 60vh; border: 0; border-radius: 10px; background: #f8fafc; }

.fv-audio {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px;
  background: linear-gradient(135deg, #f8fafc, #eef2ff); border-radius: 10px; padding: 32px;
}
.fv-audio-ico {
  width: 72px; height: 72px; border-radius: 50%; display: grid; place-items: center;
  background: #e0e7ff; color: #4338ca; font-size: 30px;
}
.fv-audio-name { font-size: 13px; color: #475569; }
.fv-audio-bar { width: min(520px, 100%); }

.fv-text {
  flex: 1; overflow: auto; background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 16px 18px;
}
.fv-pre {
  margin: 0; white-space: pre-wrap; word-break: break-word;
  font-family: ui-monospace, Menlo, "SF Mono", Consolas, monospace;
  font-size: 12.8px; line-height: 1.9; color: #334155;
}
.fv-hint { color: #94a3b8; font-size: 13px; padding: 40px 0; text-align: center; }

.fv-fallback {
  flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px;
  background: #f8fafc; border: 1px dashed #dbe3ec; border-radius: 10px; padding: 40px 24px; text-align: center;
}
.fv-fb-ico {
  font-size: 15px; font-weight: 800; letter-spacing: 2px; color: #64748b;
  background: #e2e8f0; border-radius: 8px; padding: 10px 16px;
}
.fv-fb-title { font-size: 14px; font-weight: 700; color: #334155; }
.fv-fb-desc { font-size: 12.5px; color: #94a3b8; max-width: 420px; line-height: 1.8; }
</style>
