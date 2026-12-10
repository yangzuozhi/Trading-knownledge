<script setup lang="ts">
/**
 * 创作中心：对上传素材进行「学习 → 分析 → 六维拆解 → 转化教材」。
 *
 * 布局：左侧素材池（含六维覆盖画像与待分析清单），中间学习结论（摘要/要点/人群/用法），
 *      右侧六维拆解（雷达 + 每维信号/要点/教学动作/可产出内容），底部一键转教材。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import {
  insightAnalyze, insightBatch, insightList, insightOverview,
  type DimBreakdown, type InsightOverview, type MaterialInsight
} from '@/api/insight'
import { compose, listCreationTasks, confirmCreation, type CreationTask, type Suggestion } from '@/api/creation'
import { libraryOptions } from '@/api/material'
import { ATTR_LABELS, DIFFICULTY_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'
import MaterialViewer from '@/components/MaterialViewer.vue'

const router = useRouter()

/** 六维主题色（与全站分类配色一致） */
const DIM_COLORS: Record<string, string> = {
  dao: 'var(--c-primary)', fa: '#7c3aed', shu: '#059669', qi: '#ea580c', shi: '#0891b2', xin: '#db2777'
}
const DIM_ORDER = ['dao', 'fa', 'shu', 'qi', 'shi', 'xin']

// ---------------- 数据 ----------------
type LibOpt = { id: number; libCode: string; name: string; category: string; materialCount: number }
const libs = ref<LibOpt[]>([])
const libId = ref<number | undefined>()
const overview = ref<InsightOverview | null>(null)
const list = ref<MaterialInsight[]>([])
const active = ref<MaterialInsight | null>(null)
// 素材在线浏览（不打断当前学习上下文）
const matViewerVisible = ref(false)
const viewingMatId = ref<number | undefined>(undefined)
function browseMat(id: number) { viewingMatId.value = id; matViewerVisible.value = true }

const loading = ref(false)
const analyzing = ref(false)
const batchLoading = ref(false)
const filterAttr = ref('')
const minTeachable = ref<number | undefined>()

async function loadLibs() {
  libs.value = await libraryOptions()
}

async function loadAll() {
  loading.value = true
  try {
    const [ov, ls] = await Promise.all([
      insightOverview(libId.value),
      insightList({ libraryId: libId.value, mainAttr: filterAttr.value || undefined, minTeachable: minTeachable.value })
    ])
    overview.value = ov
    list.value = ls
    if (!active.value && ls.length) active.value = ls[0]
    else if (active.value) {
      const keep = ls.find((x) => x.materialId === active.value!.materialId)
      if (keep) active.value = keep
    }
  } finally {
    loading.value = false
  }
}

async function pick(m: { materialId: number }) {
  analyzing.value = true
  try {
    active.value = await insightAnalyze(m.materialId, false)
    await loadAll()
  } finally {
    analyzing.value = false
  }
}

async function reAnalyze() {
  if (!active.value) return
  analyzing.value = true
  try {
    active.value = await insightAnalyze(active.value.materialId, true)
    ElMessage.success('已重新学习并拆解')
    await loadAll()
  } finally {
    analyzing.value = false
  }
}

async function runBatch() {
  batchLoading.value = true
  try {
    const r = await insightBatch(libId.value, false)
    ElMessage.success(`学习完成：新分析 ${r.analyzed} 份，跳过 ${r.skipped} 份，共 ${r.total} 份素材`)
    active.value = null
    await loadAll()
  } finally {
    batchLoading.value = false
  }
}

async function reAnalyzeAll() {
  await ElMessageBox.confirm('将按当前素材内容重新学习并拆解全部素材，覆盖已有结果，确认？', '重算全部', { type: 'warning' })
  batchLoading.value = true
  try {
    const r = await insightBatch(libId.value, true)
    ElMessage.success(`已重算 ${r.analyzed} 份素材`)
    active.value = null
    await loadAll()
  } finally {
    batchLoading.value = false
  }
}

// ---------------- 六维雷达（纯 SVG，无额外依赖） ----------------
const R = 92
const CX = 120
const CY = 112

function polar(i: number, ratio: number): [number, number] {
  const angle = (Math.PI * 2 * i) / 6 - Math.PI / 2
  const r = R * Math.max(0.04, Math.min(1, ratio))
  return [CX + r * Math.cos(angle), CY + r * Math.sin(angle)]
}

const radarAxes = computed(() =>
  DIM_ORDER.map((c, i) => {
    const [x, y] = polar(i, 1)
    return { code: c, name: ATTR_LABELS[c], x, y }
  })
)

const radarPoly = computed(() => {
  if (!active.value) return ''
  return DIM_ORDER
    .map((c, i) => {
      const [x, y] = polar(i, (active.value!.coverage[c] ?? 0) / 100)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')
})

const radarGrid = computed(() =>
  [0.25, 0.5, 0.75, 1].map((k) =>
    DIM_ORDER.map((_, i) => polar(i, k).map((n) => n.toFixed(1)).join(',')).join(' ')
  )
)

const activeDims = computed<DimBreakdown[]>(() => active.value?.dims.filter((d) => d.involved) ?? [])
const idleDims = computed<DimBreakdown[]>(() => active.value?.dims.filter((d) => !d.involved) ?? [])

const teachColor = (n?: number) => (n == null ? '#94a3b8' : n >= 75 ? '#059669' : n >= 55 ? 'var(--c-primary)' : '#f59e0b')

// ---------------- 转教材 ----------------
const composing = ref(false)
const creationTasks = ref<CreationTask[]>([])
const sug = reactive<Partial<Suggestion>>({})
const sugVisible = ref(false)
const confirming = ref(false)

async function toTextbook() {
  if (!active.value) return
  composing.value = true
  try {
    await compose(active.value.materialId)
    await loadTasks()
    const t = creationTasks.value.find((x) => x.materialId === active.value!.materialId && x.status === 'WAIT_CONFIRM')
    if (t?.result) {
      Object.assign(sug, JSON.parse(JSON.stringify(t.result)))
      sugVisible.value = true
    } else {
      ElMessage.success('已生成教材建议，请在创作记录中查看')
    }
  } catch (e: unknown) {
    const msg = (e as { msg?: string; message?: string })?.msg || (e as { message?: string })?.message
    ElMessage.error(msg || '创作失败（该素材可能已生成过教材）')
  } finally {
    composing.value = false
  }
}

async function loadTasks() {
  try { creationTasks.value = await listCreationTasks() } catch { creationTasks.value = [] }
}

async function doConfirm() {
  if (!sug.title) { ElMessage.warning('标题不能为空'); return }
  const t = creationTasks.value.find((x) => x.status === 'WAIT_CONFIRM')
  if (!t) return
  confirming.value = true
  try {
    const r = await confirmCreation(t.id, sug as Suggestion)
    ElMessage.success(`教材草稿 #${r.textbookId} 已创建，可到教材库继续编辑`)
    sugVisible.value = false
    await loadTasks()
  } finally {
    confirming.value = false
  }
}

onMounted(async () => {
  await loadLibs()
  await loadAll()
})
</script>

<template>
  <div class="cc">
    <!-- 顶部横幅 -->
    <div class="banner">
      <PageBack on-banner />
      <div class="b-left">
        <div class="b-title">🎨 创作中心 · 素材学习与六维拆解</div>
        <div class="b-desc">
          素材先「学习」（摘要 · 要点 · 适用人群）→ 再「分析」（六维覆盖雷达 · 可教性评分）→
          最后「拆解」（道 / 法 / 术 / 器 / 势 / 心 逐维要点）→ 一键转教材
        </div>
      </div>
      <div class="b-right">
        <el-select v-model="libId" placeholder="全部素材库" clearable style="width: 190px"
                   @change="active = null; loadAll()">
          <el-option v-for="l in libs" :key="l.id" :label="l.name" :value="l.id" />
        </el-select>
        <el-button type="primary" :icon="'MagicStick'" :loading="batchLoading" @click="runBatch">学习全部素材</el-button>
        <el-button :icon="'Refresh'" :loading="batchLoading" @click="reAnalyzeAll">重算</el-button>
      </div>
    </div>

    <!-- 六维覆盖画像 -->
    <div v-if="overview" class="kpi-row">
      <div class="kpi">
        <div class="k-val">{{ overview.analyzedTotal }}<span class="k-unit">/ {{ overview.materialTotal }}</span></div>
        <div class="k-label">已学习素材</div>
      </div>
      <div class="kpi">
        <div class="k-val" :style="{ color: teachColor(overview.avgTeachable) }">{{ overview.avgTeachable }}</div>
        <div class="k-label">平均可教性</div>
      </div>
      <div class="kpi">
        <div class="k-val">
          {{ overview.levelCount.primary ?? 0 }}<span class="k-unit">/{{ overview.levelCount.middle ?? 0 }}/{{ overview.levelCount.high ?? 0 }}</span>
        </div>
        <div class="k-label">初级 / 中级 / 高级</div>
      </div>
      <div class="kpi warn">
        <div class="k-val">{{ overview.pendingTotal }}</div>
        <div class="k-label">待学习素材</div>
      </div>
      <div class="kpi">
        <div class="k-val">{{ overview.weakDims.length }}</div>
        <div class="k-label">六维短板项</div>
      </div>
    </div>

    <!-- 六维覆盖条 -->
    <div v-if="overview" class="dim-bar-card">
      <div class="db-head">
        <span class="db-title">素材池六维覆盖</span>
        <span class="db-tip">条形长度 = 涉及该维的素材占比，数字为平均强度；覆盖不足一半标为短板</span>
      </div>
      <div class="db-grid">
        <div v-for="d in overview.dimStat" :key="d.code" class="db-item" :class="{ weak: d.weak }">
          <span class="db-name" :style="{ color: DIM_COLORS[d.code] }">{{ d.name }}</span>
          <div class="db-track"><i :style="{ width: d.percent + '%', background: DIM_COLORS[d.code] }" /></div>
          <span class="db-num">{{ d.count }} 份 · {{ d.percent }}% · 强度 {{ d.avgScore }}</span>
          <el-tag v-if="d.weak" size="small" type="warning" effect="plain">短板</el-tag>
        </div>
      </div>
    </div>

    <div class="cols">
      <!-- 左：素材池 -->
      <el-card shadow="never" class="col">
        <template #header>
          <div class="head">
            <span class="pt">素材池（已学习 {{ list.length }}）</span>
            <el-button text size="small" @click="loadAll">刷新</el-button>
          </div>
        </template>
        <div class="filters">
          <el-select v-model="filterAttr" placeholder="全部维度" clearable size="small" style="width: 108px" @change="loadAll">
            <el-option v-for="(n, c) in ATTR_LABELS" :key="c" :label="n + '维'" :value="c" />
          </el-select>
          <el-select v-model="minTeachable" placeholder="可教性" clearable size="small" style="width: 108px" @change="loadAll">
            <el-option label="≥75 优先" :value="75" />
            <el-option label="≥55 可用" :value="55" />
          </el-select>
        </div>
        <div v-loading="loading" class="mat-list">
          <div v-for="m in list" :key="m.materialId" class="mat"
               :class="{ active: active?.materialId === m.materialId }" @click="pick(m)">
            <div class="mat-top">
              <span class="dim-dot" :style="{ background: DIM_COLORS[m.mainAttr] }">{{ ATTR_LABELS[m.mainAttr] }}</span>
              <span class="mat-title mat-link" :title="`浏览原件：${m.material.title}`"
                    @click.stop="browseMat(m.materialId)">{{ m.material.title }}</span>
              <el-icon class="mat-eye" title="在线浏览原件" @click.stop="browseMat(m.materialId)"><View /></el-icon>
            </div>
            <div class="mat-meta">
              <span>{{ FILE_TYPE_LABELS[m.material.fileType] || m.material.fileType }}</span>
              <span>·</span>
              <span>{{ formatSize(m.material.fileSize) }}</span>
              <span>·</span>
              <span>{{ DIFFICULTY_LABELS[m.level] || m.level }}</span>
              <span class="tc" :style="{ color: teachColor(m.teachable) }">可教 {{ m.teachable }}</span>
            </div>
            <div v-if="m.tags.length" class="mat-tags">
              <el-tag v-for="t in m.tags.slice(0, 4)" :key="t" size="small" effect="plain">{{ t }}</el-tag>
            </div>
          </div>
          <el-empty v-if="!list.length && !loading" description="还没有学习记录，点右上「学习全部素材」" :image-size="70" />
        </div>

        <div v-if="overview?.pending.length" class="pending">
          <div class="pend-title">待学习（{{ overview.pendingTotal }}）</div>
          <div v-for="p in overview.pending.slice(0, 6)" :key="p.id" class="pend-item" @click="pick({ materialId: p.id })">
            <span class="pend-name pend-link" @click.stop="browseMat(p.id)">{{ p.title }}</span>
            <el-button link type="primary" size="small" :icon="'View'" @click.stop="browseMat(p.id)" title="浏览原件" />
            <el-button link type="primary" size="small">学习</el-button>
          </div>
        </div>
      </el-card>

      <!-- 中：学习结论 -->
      <el-card v-loading="analyzing" shadow="never" class="col">
        <template #header>
          <div class="head">
            <span class="pt">① 学习结论</span>
            <el-button v-if="active" text size="small" :icon="'Refresh'" @click="reAnalyze">重新学习</el-button>
          </div>
        </template>
        <el-empty v-if="!active" description="从左侧选择一份素材开始学习" :image-size="80" />
        <div v-else class="learn">
          <div class="learn-title">{{ active.material.title }}</div>
          <div class="learn-sub">
            {{ FILE_TYPE_LABELS[active.material.fileType] || active.material.fileType }} ·
            {{ formatSize(active.material.fileSize) }} · 预计学习 {{ active.readTime }} 分钟 · 引擎 {{ active.engine }}
          </div>

          <div class="score-row">
            <div class="score-box">
              <div class="sc-val" :style="{ color: teachColor(active.teachable) }">{{ active.teachable }}</div>
              <div class="sc-label">可教性</div>
            </div>
            <div class="sc-info">
              <div class="sc-line">
                <span class="sc-k">主导维度</span>
                <span class="dim-pill" :style="{ background: DIM_COLORS[active.mainAttr] }">{{ ATTR_LABELS[active.mainAttr] }}</span>
                <span class="sc-k" style="margin-left: 10px">辅助</span>
                <template v-if="active.auxAttrs.length">
                  <span v-for="a in active.auxAttrs" :key="a" class="dim-pill ghost"
                        :style="{ color: DIM_COLORS[a], borderColor: DIM_COLORS[a] }">{{ ATTR_LABELS[a] }}</span>
                </template>
                <span v-else class="muted">无</span>
              </div>
              <div class="sc-line">
                <span class="sc-k">难度</span>
                <el-tag size="small" effect="plain">{{ DIFFICULTY_LABELS[active.level] || active.level }}</el-tag>
              </div>
            </div>
          </div>

          <div class="blk">
            <div class="blk-t">一句话摘要</div>
            <div class="summary">{{ active.summary }}</div>
          </div>

          <div class="blk">
            <div class="blk-t">关键要点</div>
            <ol class="points">
              <li v-for="(p, i) in active.keyPoints" :key="i">{{ p }}</li>
            </ol>
          </div>

          <div class="blk">
            <div class="blk-t">适用人群与课堂用法</div>
            <div class="kv"><span>人群</span>{{ active.audience }}</div>
            <div class="kv"><span>用法</span>{{ active.useScene }}</div>
          </div>

          <div v-if="active.tags.length" class="blk">
            <div class="blk-t">内容标签</div>
            <div class="mat-tags">
              <el-tag v-for="t in active.tags" :key="t" size="small">{{ t }}</el-tag>
            </div>
          </div>
        </div>
      </el-card>

      <!-- 右：六维拆解 -->
      <el-card v-loading="analyzing" shadow="never" class="col wide">
        <template #header>
          <div class="head">
            <span class="pt">② 六维拆解（道 · 法 · 术 · 器 · 势 · 心）</span>
            <el-tag v-if="active" size="small" type="info" effect="plain">涉及 {{ activeDims.length }} / 6 维</el-tag>
          </div>
        </template>
        <el-empty v-if="!active" description="选择素材后展示六维拆解" :image-size="80" />
        <div v-else class="breakdown">
          <div class="radar-wrap">
            <svg :viewBox="`0 0 ${CX * 2} ${CY * 2 - 12}`" class="radar">
              <polygon v-for="(g, i) in radarGrid" :key="'g' + i" :points="g" class="grid" />
              <line v-for="a in radarAxes" :key="'l' + a.code" :x1="CX" :y1="CY" :x2="a.x" :y2="a.y" class="axis" />
              <polygon :points="radarPoly" class="area" />
              <circle v-for="a in radarAxes" :key="'d' + a.code" :cx="a.x" :cy="a.y" r="3"
                      :style="{ fill: DIM_COLORS[a.code] }" />
              <text v-for="a in radarAxes" :key="'t' + a.code" :x="a.x" :y="a.y" class="axis-label"
                    :dx="a.x > CX + 4 ? 8 : a.x < CX - 4 ? -20 : -6" :dy="a.y > CY ? 18 : -8"
                    :style="{ fill: DIM_COLORS[a.code] }">{{ a.name }}</text>
            </svg>
            <div class="radar-legend">
              <div v-for="c in DIM_ORDER" :key="c" class="lg">
                <i :style="{ background: DIM_COLORS[c] }" />
                <span>{{ ATTR_LABELS[c] }}</span>
                <b>{{ active.coverage[c] ?? 0 }}</b>
              </div>
            </div>
          </div>

          <div class="dim-list">
            <div v-for="d in activeDims" :key="d.code" class="dim-item" :style="{ borderLeftColor: DIM_COLORS[d.code] }">
              <div class="di-head">
                <span class="di-name" :style="{ background: DIM_COLORS[d.code] }">{{ d.name }}</span>
                <span class="di-desc">{{ d.desc }}</span>
                <span class="di-score" :style="{ color: DIM_COLORS[d.code] }">强度 {{ d.score }}</span>
              </div>
              <div class="di-body">
                <div class="di-row"><span class="di-k">拆解</span>{{ d.what }}</div>
                <div v-if="d.hits.length" class="di-row">
                  <span class="di-k">信号词</span>
                  <el-tag v-for="h in d.hits.slice(0, 6)" :key="h" size="small" effect="plain" class="hit">{{ h }}</el-tag>
                </div>
                <div class="di-row"><span class="di-k">教学动作</span>{{ d.action }}</div>
                <div class="di-row"><span class="di-k">可产出</span>{{ d.deliverable }}</div>
              </div>
            </div>
          </div>

          <div v-if="idleDims.length" class="idle">
            <span class="idle-t">未涉及：</span>
            <el-tag v-for="d in idleDims" :key="d.code" size="small" type="info" effect="plain" class="hit">{{ d.name }}</el-tag>
            <span class="idle-tip">缺口维度建议补充素材，避免课程体系偏科</span>
          </div>

          <div class="convert">
            <div class="cv-left">
              <div class="cv-t">③ 转化为教材</div>
              <div class="cv-hint">{{ active.textbookHint }}</div>
            </div>
            <div class="cv-actions">
              <el-button type="primary" :icon="'MagicStick'" :loading="composing" @click="toTextbook">用该素材创作教材</el-button>
              <el-button :icon="'Reading'" @click="router.push('/textbooks')">教材库</el-button>
            </div>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 弱项诊断 -->
    <el-card v-if="overview?.weakDims.length" shadow="never" class="weak-card">
      <template #header><span class="pt">📌 六维体系诊断</span></template>
      <div class="weak-body">
        <div v-for="d in overview.weakDims" :key="d.code" class="weak-item">
          <span class="dim-pill" :style="{ background: DIM_COLORS[d.code] }">{{ d.name }}</span>
          <span>仅 {{ d.count }} 份素材涉及（{{ d.percent }}%），{{ d.desc }}</span>
        </div>
        <div class="weak-tip">建议：针对短板维度优先补充素材或安排专项创作，让课程体系六维均衡。</div>
      </div>
    </el-card>

    <!-- 教材建议确认 -->
    <el-dialog v-model="sugVisible" title="确认教材创作建议" width="680px" top="6vh">
      <el-form label-width="92px">
        <el-form-item label="教材标题"><el-input v-model="sug.title" maxlength="60" show-word-limit /></el-form-item>
        <el-form-item label="简介">
          <el-input v-model="sug.description" type="textarea" :rows="3" maxlength="400" show-word-limit />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="六维主属性">
              <el-select v-model="sug.mainAttr" style="width: 100%">
                <el-option v-for="(n, c) in ATTR_LABELS" :key="c" :label="n" :value="c" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="难度">
              <el-select v-model="sug.difficulty" style="width: 100%">
                <el-option v-for="(n, c) in DIFFICULTY_LABELS" :key="c" :label="n" :value="c" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="时长(分)">
              <el-input-number v-model="sug.duration" :min="5" :max="180" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="章节大纲">
          <div class="chapters">
            <div v-for="(c, i) in sug.chapters" :key="i" class="ch">
              <span class="ch-no">第{{ i + 1 }}章</span>
              <el-input v-model="c.title" size="small" />
              <el-input-number v-model="c.duration" size="small" :min="5" :max="120" :step="5"
                               controls-position="right" style="width: 100px" />
              <span class="ch-min">分</span>
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sugVisible = false">稍后再说</el-button>
        <el-button type="primary" :loading="confirming" @click="doConfirm">确认入库（生成教材草稿）</el-button>
      </template>
    </el-dialog>
  </div>

  <!-- 素材在线浏览 -->
  <MaterialViewer v-model="matViewerVisible" :material-id="viewingMatId" />
</template>

<style scoped>
.cc { display: flex; flex-direction: column; }

/* 横幅 */
.banner {
  display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap;
  background: linear-gradient(120deg, #4c1d95, #6d28d9 55%, #a78bfa);
  color: #fff; border-radius: 12px; padding: 18px 22px; margin-bottom: 14px;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 12.5px; opacity: .93; margin-top: 6px; line-height: 1.7; max-width: 840px; }
.b-right { display: flex; gap: 10px; align-items: center; }

/* KPI */
.kpi-row { display: grid; grid-template-columns: repeat(5, 1fr); gap: 12px; margin-bottom: 12px; }
.kpi { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 12px 14px; }
.kpi.warn { border-color: #fed7aa; background: #fffbf5; }
.k-val { font-size: 22px; font-weight: 700; color: #1e293b; }
.k-unit { font-size: 13px; color: #94a3b8; font-weight: 500; margin-left: 2px; }
.k-label { font-size: 12px; color: #64748b; margin-top: 2px; }

/* 六维覆盖条 */
.dim-bar-card { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 14px 18px; margin-bottom: 14px; }
.db-head { display: flex; align-items: baseline; gap: 10px; margin-bottom: 10px; }
.db-title { font-weight: 700; color: #1e293b; font-size: 14px; }
.db-tip { font-size: 12px; color: #94a3b8; }
.db-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px 22px; }
.db-item { display: flex; align-items: center; gap: 8px; font-size: 12px; }
.db-item.weak .db-track { background: #fff1f2; }
.db-name { width: 18px; font-weight: 700; font-size: 14px; text-align: center; }
.db-track { flex: 1; height: 8px; background: #f1f5f9; border-radius: 4px; overflow: hidden; }
.db-track i { display: block; height: 100%; border-radius: 4px; }
.db-num { color: #64748b; white-space: nowrap; }

/* 三栏 */
.cols { display: grid; grid-template-columns: 320px 390px 1fr; gap: 14px; align-items: start; }
@media (max-width: 1520px) { .cols { grid-template-columns: 300px 1fr; } .col.wide { grid-column: 1 / -1; } }
.col { border-radius: 12px; }
.head { display: flex; justify-content: space-between; align-items: center; }
.pt { font-weight: 700; color: #1e293b; font-size: 14px; }
.filters { display: flex; gap: 8px; margin-bottom: 10px; }

/* 素材池 */
.mat-list { display: flex; flex-direction: column; gap: 8px; max-height: 430px; overflow: auto; }
.mat { border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; cursor: pointer; transition: all .15s; }
.mat:hover { border-color: #c4b5fd; background: #faf5ff; }
.mat.active { border-color: #7c3aed; background: #f5f3ff; }
.mat-top { display: flex; align-items: center; gap: 8px; }
.dim-dot { width: 22px; height: 22px; border-radius: 6px; color: #fff; font-size: 12px; font-weight: 700; display: grid; place-items: center; flex: none; }
.mat-title { font-size: 13px; font-weight: 600; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mat-meta { font-size: 11.5px; color: #94a3b8; margin-top: 5px; display: flex; gap: 4px; flex-wrap: wrap; align-items: center; }
.mat-meta .tc { margin-left: auto; font-weight: 600; }
.mat-tags { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 6px; }

.pending { margin-top: 12px; border-top: 1px dashed #e2e8f0; padding-top: 10px; }
.pend-title { font-size: 12px; font-weight: 600; color: #b45309; margin-bottom: 6px; }
.pend-item { display: flex; align-items: center; justify-content: space-between; padding: 4px 0; cursor: pointer; }
.pend-name { font-size: 12px; color: #475569; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

/* 学习结论 */
.learn-title { font-size: 15px; font-weight: 700; color: #1e293b; line-height: 1.5; }
.learn-sub { font-size: 11.5px; color: #94a3b8; margin-top: 6px; }
.score-row { display: flex; gap: 14px; align-items: center; margin: 14px 0; padding: 12px; background: #f8fafc; border-radius: 10px; }
.score-box { text-align: center; min-width: 70px; }
.sc-val { font-size: 26px; font-weight: 800; }
.sc-label { font-size: 11px; color: #64748b; }
.sc-info { display: flex; flex-direction: column; gap: 8px; }
.sc-line { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font-size: 12px; }
.sc-k { color: #64748b; }
.dim-pill { color: #fff; font-size: 12px; font-weight: 700; padding: 1px 9px; border-radius: 10px; }
.dim-pill.ghost { background: #fff; border: 1px solid; font-weight: 600; }
.muted { color: #94a3b8; font-size: 12px; }

.blk { margin-top: 14px; }
.blk-t { font-size: 12px; font-weight: 700; color: #6d28d9; margin-bottom: 6px; }
.summary { font-size: 13px; color: #334155; line-height: 1.8; background: #faf5ff; border-radius: 8px; padding: 10px 12px; }
.points { margin: 0; padding-left: 18px; }
.points li { font-size: 12.5px; color: #334155; line-height: 1.9; }
.kv { font-size: 12.5px; color: #334155; line-height: 1.9; }
.kv span { display: inline-block; min-width: 42px; color: #94a3b8; font-size: 12px; }

/* 六维拆解 */
.breakdown { display: flex; flex-direction: column; }
.radar-wrap { display: flex; gap: 18px; align-items: center; margin-bottom: 8px; flex-wrap: wrap; }
.radar { width: 230px; height: 214px; flex: none; }
.radar .grid { fill: none; stroke: #e2e8f0; stroke-width: 1; }
.radar .axis { stroke: #e2e8f0; stroke-width: 1; }
.radar .area { fill: rgba(124, 58, 237, .18); stroke: #7c3aed; stroke-width: 2; }
.axis-label { font-size: 12px; font-weight: 700; }
.radar-legend { display: grid; grid-template-columns: repeat(2, minmax(96px, 1fr)); gap: 6px 18px; }
.lg { display: flex; align-items: center; gap: 6px; font-size: 12px; color: #475569; }
.lg i { width: 9px; height: 9px; border-radius: 2px; }
.lg b { margin-left: auto; color: #1e293b; }

.dim-list { display: flex; flex-direction: column; gap: 10px; margin-top: 6px; }
.dim-item { border: 1px solid #eef2f7; border-left: 3px solid; border-radius: 8px; padding: 10px 12px; }
.di-head { display: flex; align-items: center; gap: 8px; }
.di-name { color: #fff; width: 22px; height: 22px; border-radius: 6px; display: grid; place-items: center; font-weight: 700; font-size: 12px; flex: none; }
.di-desc { font-size: 11.5px; color: #94a3b8; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.di-score { margin-left: auto; font-size: 12px; font-weight: 700; white-space: nowrap; }
.di-body { margin-top: 8px; display: flex; flex-direction: column; gap: 5px; }
.di-row { font-size: 12.5px; color: #334155; line-height: 1.7; display: flex; gap: 6px; flex-wrap: wrap; }
.di-k { color: #94a3b8; font-size: 11.5px; flex: none; min-width: 52px; }
.hit { margin-right: 4px; }

.idle { margin-top: 12px; font-size: 12px; color: #94a3b8; display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.idle-t { font-weight: 600; }
.idle-tip { margin-left: auto; color: #b45309; }

.convert { margin-top: 16px; padding: 14px; border-radius: 10px; background: #f5f3ff; display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.cv-t { font-weight: 700; color: #5b21b6; font-size: 13px; }
.cv-hint { font-size: 12px; color: #6b7280; margin-top: 4px; line-height: 1.7; }
.cv-actions { display: flex; gap: 8px; }

/* 弱项 */
.weak-card { margin-top: 14px; border-radius: 12px; border-color: #fed7aa; }
.weak-body { display: flex; flex-direction: column; gap: 8px; }
.weak-item { display: flex; align-items: center; gap: 10px; font-size: 12.5px; color: #334155; }
.weak-tip { font-size: 12px; color: #b45309; background: #fffbeb; border-radius: 8px; padding: 8px 10px; }

.chapters { display: flex; flex-direction: column; gap: 8px; width: 100%; }
.ch { display: flex; gap: 8px; align-items: center; }
.ch-no { width: 46px; font-size: 12px; color: #64748b; }
.ch-min { font-size: 12px; color: #94a3b8; }

.mat-link { cursor: pointer; }
.mat-link:hover { color: #0f766e; text-decoration: underline; }
.mat-eye { margin-left: auto; color: #cbd5e1; cursor: pointer; flex: none; font-size: 14px; }
.mat-eye:hover { color: #0f766e; }
.pend-link { cursor: pointer; }
.pend-link:hover { color: #0f766e; text-decoration: underline; }
</style>
