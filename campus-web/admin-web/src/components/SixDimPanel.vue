<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  classifyBatch, classifyMatrix, classifyTaxonomy, classifyOne, manualClassify,
  type ClassifyMatrix, type ClassifyTaxonomy, type RawMaterial
} from '@/api/material'

const props = defineProps<{ libraryId?: number; rows: RawMaterial[]; selectable?: boolean }>()
const emit = defineEmits<{
  (e: 'filter', payload: { mainAttr?: string; level?: string }): void
  (e: 'updated'): void
  (e: 'edit', row: RawMaterial): void
}>()

const taxo = ref<ClassifyTaxonomy>({ dimensions: [], levels: [] })
const matrix = ref<ClassifyMatrix | null>(null)
const loading = ref(false)
const running = ref(false)

const LEVEL_COLORS: Record<string, string> = { primary: '#22c55e', middle: '#f59e0b', high: '#ef4444' }
const activeFilter = ref<{ mainAttr?: string; level?: string }>({})

function dimName(code?: string) {
  return taxo.value.dimensions.find((d) => d.code === code)?.name ?? code ?? '—'
}
function levelName(code?: string) {
  return taxo.value.levels.find((l) => l.code === code)?.name ?? code ?? '—'
}

async function load() {
  loading.value = true
  try {
    const [t, m] = await Promise.all([classifyTaxonomy(), classifyMatrix(props.libraryId)])
    taxo.value = t
    matrix.value = m
  } finally {
    loading.value = false
  }
}

/** 单元格热力色：按最大单元格归一 */
const maxCell = computed(() => {
  if (!matrix.value) return 1
  let mx = 1
  matrix.value.dimensions.forEach((d) => d.levels.forEach((l) => { mx = Math.max(mx, l.count) }))
  return mx
})
function cellStyle(count: number) {
  if (!count) return { background: '#f8fafc', color: '#cbd5e1' }
  const ratio = 0.18 + (count / maxCell.value) * 0.72
  return { background: `rgba(79, 70, 229, ${ratio.toFixed(2)})`, color: ratio > 0.55 ? '#fff' : '#1e3a8a' }
}

function toggleFilter(mainAttr?: string, level?: string) {
  const same = activeFilter.value.mainAttr === mainAttr && activeFilter.value.level === level
  activeFilter.value = same ? {} : { mainAttr, level }
  emit('filter', activeFilter.value)
}

async function runAuto(scope: 'library' | 'unclassified') {
  running.value = true
  try {
    const res = await classifyBatch({
      libraryId: props.libraryId,
      onlyNone: scope === 'unclassified',
      overwriteManual: false,
    })
    ElMessage.success(`已分类 ${res.classified} 个素材${res.skippedManual ? `，跳过人工校正 ${res.skippedManual} 个` : ''}`)
    await load()
    emit('updated')
  } finally {
    running.value = false
  }
}

async function reAuto(row: RawMaterial) {
  const r = await classifyOne(row.id)
  ElMessage.success(`「${row.title}」→ ${r.mainAttrName} · ${r.levelName}（置信度 ${r.score}）`)
  await load()
  emit('updated')
}

// ---------------- 人工校正 ----------------
const editVisible = ref(false)
const editRow = ref<RawMaterial | null>(null)
const editForm = ref<{ mainAttr: string; subAttr: string[]; level: string }>({ mainAttr: '', subAttr: [], level: '' })

function openEdit(row: RawMaterial) {
  editRow.value = row
  editForm.value = {
    mainAttr: row.mainAttr || '',
    subAttr: row.subAttr ? row.subAttr.split(',') : [],
    level: row.level || '',
  }
  editVisible.value = true
}
async function saveEdit() {
  if (!editRow.value) return
  if (!editForm.value.mainAttr || !editForm.value.level) { ElMessage.warning('请选择主维度与级别'); return }
  const subs = editForm.value.subAttr.filter((s) => s !== editForm.value.mainAttr)
  await manualClassify(editRow.value.id, {
    mainAttr: editForm.value.mainAttr,
    subAttr: subs.join(',') || undefined,
    level: editForm.value.level,
  })
  ElMessage.success('已保存人工校正结果')
  editVisible.value = false
  await load()
  emit('updated')
}

defineExpose({ load, openEdit })
onMounted(load)
</script>

<template>
  <div class="sixdim" v-loading="loading">
    <div class="sd-head">
      <div>
        <h4>六维分类矩阵</h4>
        <p class="sd-desc">道 · 法 · 术 · 器 · 势 · 心 × 初级 / 中级 / 高级，共 18 个分类格；点击单元格可筛选素材</p>
      </div>
      <div class="sd-actions">
        <el-tag v-if="matrix?.unclassified" type="warning" effect="plain" size="small">
          未分类 {{ matrix.unclassified }} 个
        </el-tag>
        <el-button size="small" :loading="running" @click="runAuto('unclassified')">自动分类未分类</el-button>
        <el-button size="small" type="primary" :loading="running" @click="runAuto('library')">全库重算</el-button>
      </div>
    </div>

    <div class="matrix">
      <div class="m-row m-head">
        <div class="m-label">维度 \ 级别</div>
        <div v-for="l in taxo.levels" :key="l.code" class="m-cell head">
          <span class="dot" :style="{ background: LEVEL_COLORS[l.code] }"></span>{{ l.name }}
        </div>
        <div class="m-cell head">合计</div>
      </div>
      <div v-for="d in matrix?.dimensions || []" :key="d.code" class="m-row">
        <div class="m-label">
          <b>{{ d.name }}</b>
          <span class="code">{{ d.code }}</span>
          <el-tooltip :content="d.desc" placement="top">
            <el-icon class="info"><QuestionFilled /></el-icon>
          </el-tooltip>
        </div>
        <div v-for="lv in d.levels" :key="lv.code" class="m-cell"
             :class="{ active: activeFilter.mainAttr === d.code && activeFilter.level === lv.code }"
             :style="cellStyle(lv.count)" @click="lv.count && toggleFilter(d.code, lv.code)">
          {{ lv.count || '' }}
        </div>
        <div class="m-cell total">{{ d.total }}<span class="pct">{{ d.percent }}%</span></div>
      </div>
      <div class="m-row m-foot">
        <div class="m-label">级别合计</div>
        <div v-for="lt in matrix?.levelTotals || []" :key="lt.code" class="m-cell head">{{ lt.count }}</div>
        <div class="m-cell total">{{ matrix?.total ?? 0 }}</div>
      </div>
    </div>

    <div v-if="activeFilter.mainAttr || activeFilter.level" class="filter-tip">
      已筛选：{{ dimName(activeFilter.mainAttr) }}<template v-if="activeFilter.level"> · {{ levelName(activeFilter.level) }}</template>
      <el-button link type="primary" size="small" @click="toggleFilter(activeFilter.mainAttr, activeFilter.level)">清除</el-button>
    </div>

    <!-- 人工校正弹窗 -->
    <el-dialog v-model="editVisible" title="人工校正分类" width="520px">
      <div class="edit-title">{{ editRow?.title }}</div>
      <el-form label-position="top">
        <el-form-item label="主维度（六维）" required>
          <el-radio-group v-model="editForm.mainAttr" class="dim-group">
            <el-radio-button v-for="d in taxo.dimensions" :key="d.code" :value="d.code">
              {{ d.name }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="辅助维度（可多选）">
          <el-select v-model="editForm.subAttr" multiple clearable placeholder="可选，用于交叉检索"
                     style="width: 100%">
            <el-option v-for="d in taxo.dimensions.filter(x => x.code !== editForm.mainAttr)"
                       :key="d.code" :value="d.code" :label="`${d.name} — ${d.desc}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="级别" required>
          <el-radio-group v-model="editForm.level">
            <el-radio-button v-for="l in taxo.levels" :key="l.code" :value="l.code">{{ l.name }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.sixdim { background: #fff; border: 1px solid var(--c-border); border-radius: var(--radius); padding: 16px; }
.sd-head { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 12px; }
.sd-head h4 { margin: 0 0 4px; font-size: 14px; }
.sd-desc { margin: 0; font-size: 12px; color: var(--c-text-sub); }
.sd-actions { display: flex; gap: 8px; align-items: center; }

.matrix { border: 1px solid var(--c-border); border-radius: 8px; overflow: hidden; }
.m-row { display: flex; }
.m-row + .m-row { border-top: 1px solid var(--c-border); }
.m-label {
  width: 160px; flex: none; display: flex; align-items: center; gap: 6px;
  padding: 10px 12px; font-size: 13px; background: #f8fafc;
}
.m-label .code { font-size: 11px; color: #94a3b8; }
.m-label .info { color: #cbd5e1; font-size: 12px; }
.m-cell {
  flex: 1; padding: 10px 0; text-align: center; font-size: 14px; font-weight: 600;
  transition: all .15s; cursor: pointer;
}
.m-cell:not(.head):not(.total):hover { box-shadow: inset 0 0 0 2px var(--c-primary); }
.m-cell.head { background: #f8fafc; font-size: 13px; font-weight: 500; color: var(--c-text-sub); cursor: default; }
.m-cell.head .dot { display: inline-block; width: 6px; height: 6px; border-radius: 50%; margin-right: 4px; }
.m-cell.total { background: #f1f5f9; cursor: default; font-size: 13px; }
.m-cell .pct { display: block; font-size: 11px; font-weight: 400; color: var(--c-text-sub); }
.m-cell.active { box-shadow: inset 0 0 0 2px var(--c-primary-dark) !important; }
.filter-tip { margin-top: 10px; font-size: 12px; color: var(--c-text-sub); }
.edit-title { font-size: 14px; font-weight: 600; margin-bottom: 12px; }
.dim-group :deep(.el-radio-button__inner) { padding: 8px 14px; }
</style>
