<script setup lang="ts">
/**
 * 教材浏览抽屉：左侧在线预览教材原件（Office 自动转 PDF），
 * 右侧「教材信息 / 章节大纲」。音视频类教材未上传原件时，左侧降级为阅读视图（简介+章节）。
 */
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { textbookOutline, type OutlineResp } from '@/api/textbook'
import { textbookTickets, downloadHref, type TextbookTickets } from '@/api/media'
import { ATTR_LABELS, DIFFICULTY_LABELS, ROLE_LABELS } from '@/utils/format'
import FileViewer from './FileViewer.vue'

const props = defineProps<{ modelValue: boolean; textbookId?: number }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const data = ref<OutlineResp | null>(null)
const tickets = ref<TextbookTickets | null>(null)
const loading = ref(false)
const failed = ref('')

const DIM_COLORS: Record<string, string> = {
  dao: 'var(--c-primary)', fa: '#7c3aed', shu: '#059669', qi: '#ea580c', shi: '#0891b2', xin: '#db2777'
}

const tb = computed(() => data.value?.textbook)
const chapters = computed(() => data.value?.chapters ?? [])
const mainAttrName = computed(() => ATTR_LABELS[tb.value?.mainAttr ?? ''] || tb.value?.mainAttr)
const roleNames = computed(() => (data.value?.roles ?? []).map((r) => ROLE_LABELS[r] || r).join('、'))
const extLabel = computed(() =>
  (tickets.value?.ext || tb.value?.contentType || '教材').toUpperCase()
)
const totalMin = computed(() => {
  const d = chapters.value.reduce((s, c) => s + (c.duration ?? 0), 0)
  return d || tb.value?.duration || 0
})

async function load() {
  if (!props.textbookId) return
  loading.value = true
  failed.value = ''
  try {
    const [d, t] = await Promise.all([
      textbookOutline(props.textbookId),
      textbookTickets(props.textbookId).catch(() => null)
    ])
    data.value = d
    tickets.value = t
  } catch (e) {
    failed.value = (e as { message?: string }).message || '教材加载失败'
  } finally {
    loading.value = false
  }
}

watch(() => props.modelValue, (v) => v && load())

function doDownload() {
  if (tickets.value?.contentUrl) window.location.href = downloadHref(tickets.value.contentUrl)
}
function openNew() {
  if (tickets.value?.contentUrl) window.open(tickets.value.contentUrl, '_blank')
}
function copyLink() {
  if (!tickets.value?.contentUrl) return
  navigator.clipboard?.writeText(location.origin + tickets.value.contentUrl).then(
    () => ElMessage.success('预览链接已复制（2 小时内有效）'),
    () => ElMessage.warning('复制失败，可手动右键复制')
  )
}
</script>

<template>
  <el-drawer v-model="visible" size="84%" :with-header="false" class="tv-drawer" destroy-on-close>
    <div class="tv" v-loading="loading">
      <header class="tv-head">
        <div class="tv-title-wrap">
          <span class="tv-badge">{{ extLabel }}</span>
          <div>
            <div class="tv-title">{{ tb?.title || '教材浏览' }}</div>
            <div class="tv-sub">
              <span v-if="tb">#{{ tb.id }}</span>
              <span v-if="tb">· {{ mainAttrName }}</span>
              <span v-if="totalMin">· {{ totalMin }} 分钟</span>
              <span v-if="chapters.length">· {{ chapters.length }} 章</span>
              <span v-if="tickets?.source === 'material'" class="tv-src">· 原件来自来源素材</span>
            </div>
          </div>
        </div>
        <div class="tv-ops">
          <template v-if="tickets?.hasFile">
            <el-button size="small" :icon="'Download'" @click="doDownload">下载原件</el-button>
            <el-button size="small" :icon="'View'" @click="openNew">新窗口打开</el-button>
            <el-button size="small" :icon="'Link'" @click="copyLink">复制链接</el-button>
          </template>
          <el-button size="small" text :icon="'Close'" @click="visible = false" />
        </div>
      </header>

      <div v-if="failed" class="tv-error">
        <el-result icon="warning" title="无法浏览该教材" :sub-title="failed" />
      </div>

      <div v-else class="tv-body">
        <!-- 左：原件预览 / 阅读视图 -->
        <section class="tv-main">
          <FileViewer
            v-if="tickets?.hasFile"
            :src="tickets.contentUrl"
            :pdf-src="tickets.previewUrl"
            :ext="tickets.ext"
            :name="tb?.title"
            :loading="loading"
          />
          <!-- 无原件时的阅读视图 -->
          <div v-else class="tv-read">
            <div class="read-cover">
              <div class="read-kind">{{ tb?.contentType === 'video' ? '视频教材' : tb?.contentType === 'audio' ? '音频教材' : '教材' }}</div>
              <div class="read-title">{{ tb?.title }}</div>
              <div class="read-meta">{{ mainAttrName }} · {{ DIFFICULTY_LABELS[tb?.difficulty ?? ''] || tb?.difficulty }}</div>
            </div>
            <div class="read-desc">{{ tb?.description || '暂无简介' }}</div>
            <div class="read-hint">
              该教材暂未上传{{ tb?.contentType === 'video' ? '视频' : tb?.contentType === 'audio' ? '音频' : '' }}原件，
              可先浏览章节大纲；上传原件后将自动支持在线播放。
            </div>
          </div>
          <div v-if="tickets?.convertible" class="tv-tip">
            文档已自动转换为 PDF 版式预览，下载原件可保留字体与排版效果。
          </div>
        </section>

        <!-- 右：信息 / 大纲 -->
        <aside class="tv-side">
          <el-tabs model-value="info" class="tv-tabs">
            <el-tab-pane label="教材信息" name="info">
              <el-descriptions :column="1" size="small" border class="tv-desc">
                <el-descriptions-item label="教材编号">#{{ tb?.id }}</el-descriptions-item>
                <el-descriptions-item label="六维属性">
                  <el-tag v-for="a in data?.attrs ?? []" :key="a" size="small" effect="dark"
                          :style="{ background: DIM_COLORS[a], borderColor: DIM_COLORS[a] }"
                          class="tv-attr">
                    {{ ATTR_LABELS[a] || a }}
                  </el-tag>
                  <span v-if="!data?.attrs?.length" class="tv-muted">未分类</span>
                </el-descriptions-item>
                <el-descriptions-item label="难度">
                  {{ DIFFICULTY_LABELS[tb?.difficulty ?? ''] || tb?.difficulty || '—' }}
                </el-descriptions-item>
                <el-descriptions-item label="适配角色">
                  {{ roleNames || '—' }}
                </el-descriptions-item>
                <el-descriptions-item label="建议时长">
                  {{ tb?.duration ? `${tb.duration} 分钟` : '—' }}
                </el-descriptions-item>
                <el-descriptions-item label="查看权限">
                  {{ tb?.viewPermission === 'all' ? '全员可见'
                    : tb?.viewPermission === 'password' ? '密码访问'
                    : tb?.viewPermission === 'role' ? '按角色' : tb?.viewPermission }}
                </el-descriptions-item>
                <el-descriptions-item label="状态">
                  <el-tag size="small" :type="tb?.status === 1 ? 'success' : 'info'">
                    {{ tb?.status === 1 ? '已上线' : '草稿/下架' }}
                  </el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="来源素材">
                  <span v-if="tb?.sourceMaterialId">#{{ tb.sourceMaterialId }}</span>
                  <span v-else class="tv-muted">无</span>
                </el-descriptions-item>
                <el-descriptions-item label="简介">
                  <span class="tv-muted tv-clamp">{{ tb?.description || '—' }}</span>
                </el-descriptions-item>
              </el-descriptions>
            </el-tab-pane>

            <el-tab-pane :label="`章节大纲 (${chapters.length})`" name="outline">
              <div v-if="chapters.length" class="tv-chapters">
                <div v-for="(c, i) in chapters" :key="c.id ?? i" class="tv-ch">
                  <span class="ch-no">{{ String(i + 1).padStart(2, '0') }}</span>
                  <div class="ch-body">
                    <div class="ch-title">{{ c.title }}</div>
                    <div class="ch-sub">
                      <span v-if="c.duration">{{ c.duration }} 分钟</span>
                      <span v-else class="tv-muted">时长待定</span>
                    </div>
                  </div>
                </div>
                <div class="ch-total">
                  共 {{ chapters.length }} 章 · 合计约 {{ totalMin }} 分钟
                </div>
              </div>
              <el-empty v-else description="该教材还没有编排章节，可到备课中心继续备课" :image-size="80" />
            </el-tab-pane>
          </el-tabs>
        </aside>
      </div>
    </div>
  </el-drawer>
</template>

<style scoped>
.tv { height: 100%; display: flex; flex-direction: column; background: #f8fafc; }
.tv-head {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  padding: 12px 18px; background: #fff; border-bottom: 1px solid #eef2f7;
}
.tv-title-wrap { display: flex; align-items: center; gap: 12px; min-width: 0; }
.tv-badge {
  flex: none; font-size: 11px; font-weight: 700; color: #9a3412; background: #ffedd5;
  border-radius: 6px; padding: 6px 9px; letter-spacing: 1px;
}
.tv-title { font-size: 15px; font-weight: 700; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 46vw; }
.tv-sub { font-size: 12px; color: #94a3b8; margin-top: 3px; display: flex; gap: 4px; flex-wrap: wrap; }
.tv-src { color: #ea580c; }
.tv-ops { display: flex; gap: 8px; align-items: center; flex: none; }

.tv-body { flex: 1; display: grid; grid-template-columns: minmax(0, 1fr) 360px; gap: 14px; padding: 14px 18px 18px; min-height: 0; }
.tv-main { min-width: 0; display: flex; flex-direction: column; gap: 8px; min-height: 0; }
.tv-main :deep(.fv) { flex: 1; }
.tv-tip { font-size: 12px; color: #94a3b8; }

/* 阅读视图（无原件时） */
.tv-read { flex: 1; overflow: auto; display: flex; flex-direction: column; gap: 16px; }
.read-cover {
  border-radius: 12px; padding: 42px 32px;
  background: linear-gradient(135deg, #134e4a, #0d9488); color: #fff;
}
.read-kind { font-size: 12px; letter-spacing: 3px; opacity: 0.75; }
.read-title { font-size: 26px; font-weight: 800; margin-top: 10px; }
.read-meta { font-size: 13px; margin-top: 10px; opacity: 0.85; }
.read-desc { font-size: 13.5px; color: #334155; line-height: 1.9; }
.read-hint {
  font-size: 12.5px; color: #94a3b8; background: #fff; border: 1px dashed #dbe3ec;
  border-radius: 10px; padding: 12px 16px; line-height: 1.8;
}

.tv-side { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 4px 14px 14px; overflow: auto; }
.tv-desc :deep(.el-descriptions__label) { width: 88px; color: #64748b; }
.tv-attr { margin-right: 5px; }
.tv-muted { color: #94a3b8; }
.tv-clamp { line-height: 1.8; }

.tv-chapters { display: flex; flex-direction: column; }
.tv-ch { display: flex; gap: 10px; padding: 11px 2px; border-bottom: 1px solid #f4f7fb; align-items: flex-start; }
.ch-no { font-size: 15px; font-weight: 800; color: #cbd5e1; flex: none; width: 30px; }
.ch-title { font-size: 13px; font-weight: 600; color: #1e293b; line-height: 1.5; }
.ch-sub { font-size: 11.5px; color: #94a3b8; margin-top: 3px; }
.ch-total { font-size: 12px; color: #94a3b8; padding: 12px 2px; }
.tv-error { flex: 1; display: grid; place-items: center; }

@media (max-width: 1180px) {
  .tv-body { grid-template-columns: 1fr; }
  .tv-side { max-height: 42vh; }
}
</style>
