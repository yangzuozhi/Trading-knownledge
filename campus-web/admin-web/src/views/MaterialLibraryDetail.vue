<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  libraryDetail, libraryOptions, listMaterials, moveMaterials, deleteMaterial,
  type MaterialLibrary, type RawMaterial
} from '@/api/material'
import { AUDIT_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'
import SixDimPanel from '@/components/SixDimPanel.vue'
import MaterialViewer from '@/components/MaterialViewer.vue'
import { classifyTaxonomy, type DimOption } from '@/api/material'

const route = useRoute()
const router = useRouter()

const libraryId = computed(() => Number(route.params.id))
const lib = ref<MaterialLibrary | null>(null)
const rows = ref<RawMaterial[]>([])
const total = ref(0)
const loading = ref(false)
const uploading = ref(false)
const query = reactive({
  page: 1, size: 10, auditStatus: '', fileType: '', keyword: '',
  mainAttr: '', level: '', classifyStatus: ''
})

// 六维字典（用于表格标签）
const panelRef = ref<InstanceType<typeof SixDimPanel>>()
const onlyNone = ref(false)
const dims = ref<DimOption[]>([])
const levels = ref<{ code: string; name: string }[]>([])
const DIM_COLORS: Record<string, string> = {
  dao: '#7c3aed', fa: 'var(--c-primary)', shu: '#0891b2', qi: '#059669', shi: '#ea580c', xin: '#db2777'
}
const LEVEL_TAG: Record<string, 'success' | 'warning' | 'danger'> = {
  primary: 'success', middle: 'warning', high: 'danger'
}
const dimName = (c?: string) => dims.value.find((d) => d.code === c)?.name ?? ''
const levelName = (c?: string) => levels.value.find((l) => l.code === c)?.name ?? ''

const STATUS_OPTIONS = Object.entries(AUDIT_LABELS).map(([value, label]) => ({ value, label }))
const TYPE_COLORS: Record<string, string> = {
  pdf: '#dc2626', ppt: '#ea580c', doc: 'var(--c-primary)', img: '#7c3aed', audio: '#0891b2', video: '#16a34a'
}
const tagType = (s: string) =>
  ({ PENDING: 'info', AUDITING: 'warning', PASSED: 'success', REJECTED: 'danger' }[s] ?? 'info') as
    'info' | 'warning' | 'success' | 'danger'

async function loadLib() {
  lib.value = await libraryDetail(libraryId.value)
}

async function loadMaterials() {
  loading.value = true
  try {
    const res = await listMaterials({
      libraryId: libraryId.value,
      auditStatus: query.auditStatus || undefined,
      fileType: query.fileType || undefined,
      mainAttr: query.mainAttr || undefined,
      level: query.level || undefined,
      classifyStatus: query.classifyStatus || undefined,
      keyword: query.keyword || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function refresh() {
  await Promise.all([loadLib(), loadMaterials()])
}

// 类型分布点击筛选
function filterType(t: string) {
  query.fileType = query.fileType === t ? '' : t
  query.page = 1
  loadMaterials()
}

// ---------------- 批量移库 ----------------
const selected = ref<RawMaterial[]>([])
const moveVisible = ref(false)
const targetLib = ref<number | undefined>(undefined)
const libOpts = ref<{ id: number; name: string; libCode: string; materialCount: number }[]>([])

async function openMove() {
  if (selected.value.length === 0) { ElMessage.warning('请先勾选要移动的素材'); return }
  libOpts.value = (await libraryOptions()).filter((l) => l.id !== libraryId.value)
  targetLib.value = undefined
  moveVisible.value = true
}

async function doMove() {
  if (!targetLib.value) { ElMessage.warning('请选择目标素材库'); return }
  const res = await moveMaterials(targetLib.value, selected.value.map((r) => r.id))
  ElMessage.success(`已移动 ${res.moved} 个素材`)
  moveVisible.value = false
  await refresh()
}

// ---------------- 浏览（在线预览原件） ----------------
const viewerVisible = ref(false)
const viewingId = ref<number | undefined>(undefined)
async function removeOne(row: RawMaterial) {
  try {
    await ElMessageBox.confirm(`确定删除素材「${row.title}」吗？删除后不可恢复。`, '删除素材', { type: 'warning' })
  } catch { return }
  await deleteMaterial(row.id)
  ElMessage.success('已删除')
  refresh()
}

function browse(row: RawMaterial) {
  viewingId.value = row.id
  viewerVisible.value = true
}

const PERCENT = computed(() => {
  const l = lib.value
  if (!l || !l.materialCount) return { passed: 0, pending: 0, rejected: 0 }
  const t = Number(l.materialCount)
  return {
    passed: Math.round((Number(l.passedCount) / t) * 100),
    pending: Math.round(((Number(l.pendingCount) + Number(l.auditingCount)) / t) * 100),
    rejected: Math.round((Number(l.rejectedCount) / t) * 100)
  }
})

watch(() => route.params.id, async () => {
  query.page = 1
  await refresh()
})

async function loadTaxonomy() {
  const t = await classifyTaxonomy()
  dims.value = t.dimensions
  levels.value = t.levels
}

/** 六维矩阵点击筛选 */
function onDimFilter(p: { mainAttr?: string; level?: string }) {
  query.mainAttr = p.mainAttr || ''
  query.level = p.level || ''
  query.page = 1
  loadMaterials()
}

onMounted(async () => {
  await loadTaxonomy()
  await refresh()
  if (route.query.upload === '1') router.push(`/materials?libraryId=${libraryId.value}`)
})
</script>

<template>
  <div class="page-card">
    <!-- 面包屑：素材库 → 库详情 → 素材列表 -->
    <div class="crumb">
      <PageBack to="/libraries" label="素材库" link />
      <span class="sep">/</span>
      <span class="cur">{{ lib?.name || '加载中' }}</span>
      <span v-if="lib" class="code">{{ lib.libCode }}</span>
    </div>

    <div class="page-header" style="margin-top: 6px">
      <div>
        <h3 class="page-title">{{ lib?.name }}</h3>
        <p class="page-desc">
          {{ lib?.description || '暂无库说明' }}
        </p>
      </div>
      <div class="head-actions">
        <el-button :disabled="selected.length === 0" :icon="'Rank'" @click="openMove">
          移库{{ selected.length ? `(${selected.length})` : '' }}
        </el-button>
        <el-button type="primary" :icon="'UploadFilled'" @click="router.push(`/materials?libraryId=${libraryId}`)">
          上传素材到本库
        </el-button>
      </div>
    </div>

    <!-- 库级指标 -->
    <div v-if="lib" class="lib-board">
      <div class="board-left">
        <div class="kpi">
          <div class="kpi-num">{{ lib.materialCount }}</div>
          <div class="kpi-label">素材总数</div>
        </div>
        <div class="kpi">
          <div class="kpi-num ok">{{ lib.passedCount }}</div>
          <div class="kpi-label">已通过</div>
        </div>
        <div class="kpi">
          <div class="kpi-num warn">{{ Number(lib.pendingCount) + Number(lib.auditingCount) }}</div>
          <div class="kpi-label">待审/审核中</div>
        </div>
        <div class="kpi">
          <div class="kpi-num bad">{{ lib.rejectedCount }}</div>
          <div class="kpi-label">已驳回</div>
        </div>
        <div class="kpi">
          <div class="kpi-num">{{ formatSize(lib.totalSize) }}</div>
          <div class="kpi-label">占用空间</div>
        </div>
      </div>
      <div class="board-right">
        <div class="type-row">
          <span class="type-title">类型构成</span>
          <el-tag v-for="t in lib.typeDist || []" :key="t.fileType" size="small"
                  :style="{ cursor: 'pointer', borderColor: TYPE_COLORS[t.fileType] + '66', color: TYPE_COLORS[t.fileType] }"
                  effect="plain" @click="filterType(t.fileType)">
            {{ FILE_TYPE_LABELS[t.fileType] ?? t.fileType }} {{ t.cnt }}
          </el-tag>
          <span v-if="!lib.typeDist || lib.typeDist.length === 0" class="muted">尚未上传素材</span>
        </div>
        <div class="bar">
          <div class="bar-passed" :style="{ width: PERCENT.passed + '%' }" />
          <div class="bar-pending" :style="{ width: PERCENT.pending + '%' }" />
          <div class="bar-rejected" :style="{ width: PERCENT.rejected + '%' }" />
        </div>
        <div class="bar-legend">
          <span><i class="dot ok" />已通过 {{ PERCENT.passed }}%</span>
          <span><i class="dot warn" />待审 {{ PERCENT.pending }}%</span>
          <span><i class="dot bad" />已驳回 {{ PERCENT.rejected }}%</span>
        </div>
      </div>
    </div>

    <!-- 六维分类矩阵：道法术器势心 × 初级/中级/高级 -->
    <div class="sixdim-wrap">
      <SixDimPanel ref="panelRef" :library-id="libraryId" :rows="rows"
                   @filter="onDimFilter" @updated="loadMaterials" />
    </div>

    <!-- 素材列表 -->
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索素材标题 / 备注" clearable style="width: 240px"
                :prefix-icon="'Search'" @keyup.enter="() => { query.page = 1; loadMaterials() }"
                @clear="loadMaterials" />
      <el-select v-model="query.auditStatus" placeholder="全部状态" clearable style="width: 140px"
                 @change="() => { query.page = 1; loadMaterials() }">
        <el-option v-for="s in STATUS_OPTIONS" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <el-select v-model="query.fileType" placeholder="全部类型" clearable style="width: 130px"
                 @change="() => { query.page = 1; loadMaterials() }">
        <el-option v-for="(label, v) in FILE_TYPE_LABELS" :key="v" :label="label" :value="v" />
      </el-select>
      <el-select v-model="query.mainAttr" placeholder="六维（全部）" clearable style="width: 130px"
                 @change="() => { query.page = 1; loadMaterials() }">
        <el-option v-for="d in dims" :key="d.code" :label="`${d.name} · ${d.desc.slice(0, 8)}`" :value="d.code" />
      </el-select>
      <el-select v-model="query.level" placeholder="级别（全部）" clearable style="width: 120px"
                 @change="() => { query.page = 1; loadMaterials() }">
        <el-option v-for="l in levels" :key="l.code" :label="l.name" :value="l.code" />
      </el-select>
      <el-checkbox v-model="onlyNone" label="只看未分类" @change="() => { query.classifyStatus = onlyNone ? 'NONE' : ''; query.page = 1; loadMaterials() }" />
      <el-button @click="refresh">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe
              @selection-change="(v: RawMaterial[]) => (selected = v)">
      <el-table-column type="selection" width="44" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="素材标题" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="title-cell">
            <span class="ftype" :style="{ background: (TYPE_COLORS[row.fileType] ?? '#64748b') + '18', color: TYPE_COLORS[row.fileType] ?? '#64748b' }">
              {{ FILE_TYPE_LABELS[row.fileType] ?? row.fileType }}
            </span>
            <span class="tname link" :title="`点击浏览：${row.title}`" @click="browse(row)">{{ row.title }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="大小" width="100">
        <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
      </el-table-column>
      <el-table-column prop="creatorName" label="上传人" width="100" />
      <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
      <el-table-column label="六维分类" width="150">
        <template #default="{ row }">
          <template v-if="row.mainAttr">
            <el-tag size="small" effect="dark" :style="{ background: DIM_COLORS[row.mainAttr], borderColor: DIM_COLORS[row.mainAttr] }">
              {{ dimName(row.mainAttr) }}
            </el-tag>
            <el-tag v-if="row.level" size="small" :type="LEVEL_TAG[row.level]" effect="plain" style="margin-left: 4px">
              {{ levelName(row.level) }}
            </el-tag>
            <el-tooltip v-if="row.classifyStatus === 'AUTO'" :content="`自动分类，置信度 ${row.classifyScore ?? '-'}（点击可校正）`">
              <el-icon class="auto-ico"><MagicStick /></el-icon>
            </el-tooltip>
            <el-tooltip v-else content="人工校正">
              <el-icon class="auto-ico" color="#16a34a"><User /></el-icon>
            </el-tooltip>
          </template>
          <el-tag v-else size="small" type="info" effect="plain">未分类</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="subAttr" label="辅助维" width="90">
        <template #default="{ row }">
          <span class="muted">{{ (row.subAttr || '').split(',').filter(Boolean).map(dimName).join('/') || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" :icon="'View'" @click="browse(row)">浏览</el-button>
          <el-button link size="small" @click="panelRef?.openEdit(row)">校正</el-button>
          <el-button link type="danger" size="small" :icon="'Delete'" @click="removeOne(row)">删除</el-button>
        </template>
      </el-table-column>
      <el-table-column label="审核状态" width="105">
        <template #default="{ row }">
          <el-tag :type="tagType(row.auditStatus)" size="small">
            {{ AUDIT_LABELS[row.auditStatus] ?? row.auditStatus }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="上传时间" width="160">
        <template #default="{ row }">{{ (row.createTime || '').replace('T', ' ').slice(0, 16) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page" v-model:page-size="query.size" :total="total"
      :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end" @change="loadMaterials"
    />

    <el-dialog v-model="moveVisible" title="移动素材到其他库" width="460px">
      <el-form label-width="92px">
        <el-form-item label="已选素材">
          <span>{{ selected.length }} 个</span>
        </el-form-item>
        <el-form-item label="目标素材库" required>
          <el-select v-model="targetLib" placeholder="请选择目标库" style="width: 100%">
            <el-option v-for="o in libOpts" :key="o.id" :label="`${o.name}（${o.materialCount} 个素材）`" :value="o.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="moveVisible = false">取消</el-button>
        <el-button type="primary" @click="doMove">确认移动</el-button>
      </template>
    </el-dialog>

    <!-- 素材浏览：原件在线预览 + 素材信息 + AI 学习拆解 -->
    <MaterialViewer v-model="viewerVisible" :material-id="viewingId" />
  </div>
</template>

<style scoped>
.sixdim-wrap { margin: 16px 0; }
.auto-ico { margin-left: 4px; vertical-align: -2px; color: #94a3b8; cursor: help; }
.muted { color: var(--c-text-sub); }

.crumb { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--c-text-sub); }
.crumb .sep { color: #cbd5e1; }
.crumb .cur { color: #111827; font-weight: 500; }
.crumb .code {
  font-size: 11px; color: #94a3b8; background: #f1f5f9;
  padding: 1px 6px; border-radius: 4px; font-family: ui-monospace, Menlo, monospace;
}
.head-actions { display: flex; gap: 10px; }

.lib-board {
  display: grid; grid-template-columns: 1.15fr 1fr; gap: 24px;
  background: #f8fafc; border: 1px solid var(--c-border); border-radius: var(--radius);
  padding: 16px 20px; margin: 16px 0;
}
.board-left { display: grid; grid-template-columns: repeat(5, 1fr); gap: 8px; align-items: center; }
.kpi { text-align: center; }
.kpi-num { font-size: 20px; font-weight: 700; color: #1e293b; }
.kpi-num.ok { color: #16a34a; }
.kpi-num.warn { color: #d97706; }
.kpi-num.bad { color: #dc2626; }
.kpi-label { font-size: 12px; color: var(--c-text-sub); }
.board-right { display: flex; flex-direction: column; gap: 8px; justify-content: center; }
.type-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.type-title { font-size: 12px; color: var(--c-text-sub); }
.muted { font-size: 12px; color: #c0c4cc; }
.bar {
  display: flex; height: 8px; border-radius: 4px; overflow: hidden; background: #e5e7eb;
}
.bar-passed { background: #16a34a; }
.bar-pending { background: #f59e0b; }
.bar-rejected { background: #dc2626; }
.bar-legend { display: flex; gap: 16px; font-size: 12px; color: var(--c-text-sub); }
.dot { display: inline-block; width: 7px; height: 7px; border-radius: 50%; margin-right: 5px; }
.dot.ok { background: #16a34a; }
.dot.warn { background: #f59e0b; }
.dot.bad { background: #dc2626; }

.title-cell { display: flex; align-items: center; gap: 8px; }
.ftype {
  font-size: 11px; padding: 1px 6px; border-radius: 4px; flex: none; font-weight: 500;
}
.tname { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tname.link { cursor: pointer; }
.tname.link:hover { color: #0f766e; text-decoration: underline; }
@media (max-width: 1100px) {
  .lib-board { grid-template-columns: 1fr; }
}
</style>
