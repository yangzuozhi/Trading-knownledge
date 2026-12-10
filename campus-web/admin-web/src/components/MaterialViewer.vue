<script setup lang="ts">
/**
 * 素材浏览抽屉：左侧在线预览原件（Office 自动转 PDF），右侧「素材信息 / AI 学习拆解」。
 * 素材原件在 MinIO 私有桶，地址由后端签发短期票据（见 api/media.ts）。
 */
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { materialDetail, type RawMaterial } from '@/api/material'
import { materialTickets, downloadHref, type MaterialTickets } from '@/api/media'
import { insightAnalyze, type MaterialInsight } from '@/api/insight'
import { ATTR_LABELS, AUDIT_LABELS, DIFFICULTY_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'
import FileViewer from './FileViewer.vue'

const props = defineProps<{ modelValue: boolean; materialId?: number }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const material = ref<RawMaterial | null>(null)
const tickets = ref<MaterialTickets | null>(null)
const loading = ref(false)
const failed = ref('')
const tab = ref<'info' | 'ai'>('info')

const insight = ref<MaterialInsight | null>(null)
const insightLoading = ref(false)
const insightErr = ref('')

const DIM_COLORS: Record<string, string> = {
  dao: 'var(--c-primary)', fa: '#7c3aed', shu: '#059669', qi: '#ea580c', shi: '#0891b2', xin: '#db2777'
}
const statusType = (s?: string) =>
  ({ PENDING: 'info', AUDITING: 'warning', PASSED: 'success', REJECTED: 'danger' }[s ?? ''] ?? 'info') as
    'info' | 'warning' | 'success' | 'danger'

const extLabel = computed(() => (tickets.value?.ext || '').toUpperCase() || FILE_TYPE_LABELS[material.value?.fileType ?? ''] || '文件')
const canOpenNew = computed(() => !!tickets.value?.contentUrl)
const downloadTarget = computed(() => {
  if (!tickets.value) return ''
  // 文档类优先给 PDF 预览下载链接？原件才是真实素材，这里固定下载原件
  return tickets.value.contentUrl ? downloadHref(tickets.value.contentUrl) : ''
})

async function load() {
  if (!props.materialId) return
  loading.value = true
  failed.value = ''
  insight.value = null
  insightErr.value = ''
  tab.value = 'info'
  try {
    const [m, t] = await Promise.all([materialDetail(props.materialId), materialTickets(props.materialId)])
    material.value = m
    tickets.value = t
  } catch (e) {
    failed.value = (e as { message?: string }).message || '素材加载失败'
  } finally {
    loading.value = false
  }
}

async function loadInsight() {
  if (!props.materialId || insight.value || insightLoading.value) return
  insightLoading.value = true
  insightErr.value = ''
  try {
    insight.value = await insightAnalyze(props.materialId, false)
  } catch (e) {
    insightErr.value = (e as { message?: string }).message || '学习失败，请稍后重试'
  } finally {
    insightLoading.value = false
  }
}

watch(
  () => props.modelValue,
  (v) => v && load()
)

watch(tab, (v) => v === 'ai' && loadInsight())

function doDownload() {
  if (downloadTarget.value) window.location.href = downloadTarget.value
}

function openNew() {
  if (!tickets.value?.contentUrl) return
  window.open(tickets.value.contentUrl, '_blank')
}

function copyLink() {
  if (!tickets.value?.contentUrl) return
  const url = location.origin + tickets.value.contentUrl
  navigator.clipboard?.writeText(url).then(
    () => ElMessage.success('预览链接已复制（2 小时内有效）'),
    () => ElMessage.warning('复制失败，可手动右键复制')
  )
}
</script>

<template>
  <el-drawer v-model="visible" size="84%" :with-header="false" class="mv-drawer" destroy-on-close>
    <div class="mv" v-loading="loading">
      <!-- 顶部条 -->
      <header class="mv-head">
        <div class="mv-title-wrap">
          <span class="mv-ext">{{ extLabel }}</span>
          <div>
            <div class="mv-title">{{ material?.title || '素材浏览' }}</div>
            <div class="mv-sub">
              <span v-if="material">#{{ material.id }}</span>
              <span v-if="material">· {{ formatSize(material.fileSize) }}</span>
              <span v-if="material?.libraryName">· {{ material.libraryName }}</span>
              <span v-if="material?.creatorName">· {{ material.creatorName }} 上传</span>
            </div>
          </div>
        </div>
        <div class="mv-ops">
          <el-button size="small" :icon="'Download'" :disabled="!downloadTarget" @click="doDownload">
            下载原件
          </el-button>
          <el-button size="small" :icon="'View'" :disabled="!canOpenNew" @click="openNew">新窗口打开</el-button>
          <el-button size="small" :icon="'Link'" :disabled="!canOpenNew" @click="copyLink">复制链接</el-button>
          <el-button size="small" text :icon="'Close'" @click="visible = false" />
        </div>
      </header>

      <div v-if="failed" class="mv-error">
        <el-result icon="warning" title="无法浏览该素材" :sub-title="failed" />
      </div>

      <!-- 原件缺失：仅可看信息与 AI 拆解 -->
      <div v-else-if="tickets && tickets.hasFile === false" class="mv-error">
        <el-result icon="info" title="该素材的原件文件缺失"
                   :sub-title="tickets.reason || '可能为早期导入的演示样本，仅可查看素材信息与 AI 学习拆解'">
          <template #extra>
            <el-tag size="small" type="info">左侧信息与 AI 拆解仍可正常查看</el-tag>
          </template>
        </el-result>
      </div>

      <div v-else class="mv-body" :class="{ solo: tickets && tickets.hasFile === false }">
        <!-- 预览区 -->
        <section class="mv-main">
          <FileViewer
            :src="tickets?.contentUrl"
            :pdf-src="tickets?.previewUrl"
            :ext="tickets?.ext"
            :name="material?.title"
            :loading="loading"
          />
          <div v-if="tickets?.convertible" class="mv-tip">
            文档已自动转换为 PDF 版式预览，下载原件可保留字体与动画效果。
          </div>
        </section>

        <!-- 信息 / 拆解 -->
        <aside class="mv-side">
          <el-tabs v-model="tab" class="mv-tabs">
            <el-tab-pane label="素材信息" name="info">
              <el-descriptions :column="1" size="small" border class="mv-desc">
                <el-descriptions-item label="素材编号">#{{ material?.id }}</el-descriptions-item>
                <el-descriptions-item label="标题">{{ material?.title }}</el-descriptions-item>
                <el-descriptions-item label="格式">
                  {{ extLabel }} · {{ FILE_TYPE_LABELS[material?.fileType ?? ''] || '—' }}
                </el-descriptions-item>
                <el-descriptions-item label="大小">{{ formatSize(material?.fileSize) }}</el-descriptions-item>
                <el-descriptions-item label="所属素材库">{{ material?.libraryName || '—' }}</el-descriptions-item>
                <el-descriptions-item label="上传人">{{ material?.creatorName || '—' }}</el-descriptions-item>
                <el-descriptions-item label="上传时间">
                  {{ (material?.createTime || '').replace('T', ' ').slice(0, 16) || '—' }}
                </el-descriptions-item>
                <el-descriptions-item label="审核状态">
                  <el-tag size="small" :type="statusType(material?.auditStatus)">
                    {{ AUDIT_LABELS[material?.auditStatus ?? ''] || material?.auditStatus || '—' }}
                  </el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="六维分类">
                  <template v-if="material?.mainAttr">
                    <el-tag size="small" effect="dark"
                            :style="{ background: DIM_COLORS[material.mainAttr], borderColor: DIM_COLORS[material.mainAttr] }">
                      {{ ATTR_LABELS[material.mainAttr] || material.mainAttr }}
                    </el-tag>
                    <el-tag v-if="material.level" size="small" effect="plain" style="margin-left: 6px">
                      {{ DIFFICULTY_LABELS[material.level] || material.level }}
                    </el-tag>
                  </template>
                  <span v-else class="mv-muted">未分类</span>
                </el-descriptions-item>
                <el-descriptions-item label="辅助维度">
                  <span class="mv-muted">
                    {{ (material?.subAttr || '').split(',').filter(Boolean).map((c) => ATTR_LABELS[c] || c).join(' / ') || '—' }}
                  </span>
                </el-descriptions-item>
                <el-descriptions-item label="分类方式">
                  {{ material?.classifyStatus === 'AUTO' ? `自动分类（置信度 ${material?.classifyScore ?? '-'}）` : material?.classifyStatus === 'MANUAL' ? '人工校正' : '未分类' }}
                </el-descriptions-item>
                <el-descriptions-item label="备注">
                  <span class="mv-muted">{{ material?.remark || '—' }}</span>
                </el-descriptions-item>
              </el-descriptions>
            </el-tab-pane>

            <el-tab-pane label="AI 学习拆解" name="ai">
              <div v-if="insightLoading" class="mv-hint">正在学习素材内容…</div>
              <div v-else-if="insightErr" class="mv-hint err">{{ insightErr }}</div>
              <template v-else-if="insight">
                <div class="mv-block">
                  <div class="mb-label">内容摘要</div>
                  <div class="mb-text">{{ insight.summary || '—' }}</div>
                </div>
                <div class="mv-block" v-if="insight.keyPoints?.length">
                  <div class="mb-label">关键要点</div>
                  <ul class="mb-list">
                    <li v-for="(p, i) in insight.keyPoints" :key="i">{{ p }}</li>
                  </ul>
                </div>
                <div class="mv-block">
                  <div class="mb-label">六维拆解</div>
                  <div v-for="d in insight.dims" :key="d.code" class="dim-row">
                    <span class="dim-name" :style="{ color: DIM_COLORS[d.code] }">{{ d.name }}</span>
                    <div class="dim-bar"><i :style="{ width: d.score + '%', background: DIM_COLORS[d.code] }" /></div>
                    <span class="dim-score">{{ d.score }}</span>
                  </div>
                </div>
                <div class="mv-block" v-if="insight.textbookHint">
                  <div class="mb-label">教材化建议</div>
                  <div class="mb-text">{{ insight.textbookHint }}</div>
                </div>
                <div class="mv-block">
                  <div class="mb-label">可教学指数</div>
                  <el-progress :percentage="Math.min(100, insight.teachable)" :stroke-width="10" />
                </div>
              </template>
              <div v-else class="mv-hint">点击标签页后会读取该素材的学习结论与六维拆解。</div>
            </el-tab-pane>
          </el-tabs>
        </aside>
      </div>
    </div>
  </el-drawer>
</template>

<style scoped>
.mv { height: 100%; display: flex; flex-direction: column; background: #f8fafc; }
.mv-head {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  padding: 12px 18px; background: #fff; border-bottom: 1px solid #eef2f7;
}
.mv-title-wrap { display: flex; align-items: center; gap: 12px; min-width: 0; }
.mv-ext {
  flex: none; font-size: 11px; font-weight: 700; color: #0f766e; background: #ccfbf1;
  border-radius: 6px; padding: 6px 9px; letter-spacing: 1px;
}
.mv-title { font-size: 15px; font-weight: 700; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 46vw; }
.mv-sub { font-size: 12px; color: #94a3b8; margin-top: 3px; display: flex; gap: 4px; flex-wrap: wrap; }
.mv-ops { display: flex; gap: 8px; align-items: center; flex: none; }

.mv-body { flex: 1; display: grid; grid-template-columns: minmax(0, 1fr) 360px; gap: 14px; padding: 14px 18px 18px; min-height: 0; }
.mv-main { min-width: 0; display: flex; flex-direction: column; gap: 8px; min-height: 0; }
.mv-main :deep(.fv) { flex: 1; }
.mv-tip { font-size: 12px; color: #94a3b8; }

.mv-side { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 4px 14px 14px; overflow: auto; }
.mv-tabs :deep(.el-tabs__header) { margin-bottom: 12px; }
.mv-desc :deep(.el-descriptions__label) { width: 92px; color: #64748b; }
.mv-muted { color: #94a3b8; }

.mv-block { margin-bottom: 14px; }
.mb-label { font-size: 12px; font-weight: 700; color: #c2410c; margin-bottom: 6px; }
.mb-text { font-size: 12.5px; color: #334155; line-height: 1.85; }
.mb-list { margin: 0; padding-left: 18px; font-size: 12.5px; color: #334155; line-height: 1.9; }
.mb-list li { margin-bottom: 2px; }
.dim-row { display: flex; align-items: center; gap: 8px; margin-bottom: 7px; }
.dim-name { width: 28px; font-size: 12px; font-weight: 700; flex: none; }
.dim-bar { flex: 1; height: 7px; border-radius: 4px; background: #eef2f7; overflow: hidden; }
.dim-bar i { display: block; height: 100%; border-radius: 4px; }
.dim-score { width: 26px; text-align: right; font-size: 11.5px; color: #94a3b8; }

.mv-hint { font-size: 12.5px; color: #94a3b8; padding: 24px 4px; line-height: 1.9; }
.mv-hint.err { color: #dc2626; }
.mv-error { flex: 1; display: grid; place-items: center; }
.mv-body.solo { grid-template-columns: 1fr; max-width: 720px; margin: 0 auto; width: 100%; }
@media (max-width: 1180px) {
  .mv-body { grid-template-columns: 1fr; }
  .mv-side { max-height: 42vh; }
}
</style>
