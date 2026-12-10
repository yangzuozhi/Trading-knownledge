<script setup lang="ts">
/**
 * 备课中心（教练 / 讲师视角）：把素材库中已过审的素材创作为教材，并对教材做章节备课。
 * 三步闭环：① 挑素材备课（单条 / 整库批量）→ ② 智能体生成教材建议 → ③ 人工精修确认入库 → 教材备课（章节大纲）。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { libraryOptions, listMaterials, type RawMaterial } from '@/api/material'
import {
  compose, listCreationTasks, confirmCreation, rejectCreation,
  type CreationTask, type Suggestion
} from '@/api/creation'
import {
  textbookWorkbench, textbookOutline, saveLesson,
  type ChapterItem, type WorkbenchItem
} from '@/api/textbook'
import { ATTR_LABELS, DIFFICULTY_LABELS, ROLE_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'
import TextbookViewer from '@/components/TextbookViewer.vue'
import MaterialViewer from '@/components/MaterialViewer.vue'
import FileViewer from '@/components/FileViewer.vue'
import {
  listCoursewares, uploadCourseware, deleteCourseware,
  type CoursewareRow
} from '@/api/teaching'
import { coursewareTickets, downloadHref } from '@/api/media'

const router = useRouter()
onMounted(() => loadCoursewares())

// ---------------- 浏览：素材原件 / 教材讲义 ----------------
const tbViewerVisible = ref(false)
const viewingTbId = ref<number | undefined>(undefined)
const matViewerVisible = ref(false)
const viewingMatId = ref<number | undefined>(undefined)
function browseTb(id: number) { viewingTbId.value = id; tbViewerVisible.value = true }
function browseMat(id: number) { viewingMatId.value = id; matViewerVisible.value = true }

// ---------------- ④ 我的课件（教师自传，直接作为备课材料） ----------------
const cwList = ref<CoursewareRow[]>([])
const cwLoading = ref(false)
const cwUploading = ref(false)
const uploadRef = ref()
const cwTitle = ref('')
const cwFileList = ref<{ raw: File; name: string }[]>([])

async function loadCoursewares() {
  cwLoading.value = true
  try { cwList.value = await listCoursewares() } finally { cwLoading.value = false }
}

function onCwPick(_f: unknown, files: { raw: File; name: string }[]) { cwFileList.value = files.slice(-5) }

async function doUploadCourseware() {
  if (cwFileList.value.length === 0) { ElMessage.warning('请先选择课件文件'); return }
  cwUploading.value = true
  try {
    for (const f of cwFileList.value) {
      await uploadCourseware(f.raw, { title: cwTitle.value || undefined })
      ElMessage.success(`课件「${f.name}」上传成功，已加入备课材料`)
    }
    cwFileList.value = []; cwTitle.value = ''
    if (uploadRef.value) uploadRef.value.clearFiles()
    await loadCoursewares()
  } finally { cwUploading.value = false }
}

async function removeCourseware(row: CoursewareRow) {
  await ElMessageBox.confirm(`确认删除课件「${row.title}」？`, '提示', { type: 'warning' })
  await deleteCourseware(row.id)
  ElMessage.success('已删除')
  await loadCoursewares()
}

// 课件在线浏览
const cwViewerVisible = ref(false)
const cwViewerSrc = ref('')
const cwViewerPdf = ref('')
const cwViewerExt = ref('')
const cwViewerName = ref('')
async function browseCourseware(row: CoursewareRow) {
  const t = await coursewareTickets(row.id)
  if (!t.hasFile) { ElMessage.warning(t.reason || '课件原件缺失'); return }
  cwViewerSrc.value = t.contentUrl || ''
  cwViewerPdf.value = t.previewUrl || ''
  cwViewerExt.value = t.ext || ''
  cwViewerName.value = t.fileName
  cwViewerVisible.value = true
}

const EXT_ICON: Record<string, string> = {
  pdf: '📕', ppt: '📊', pptx: '📊', doc: '📄', docx: '📄', xls: '📑', xlsx: '📑',
  txt: '📝', md: '📝', png: '🖼', jpg: '🖼', jpeg: '🖼', gif: '🖼', webp: '🖼',
  mp4: '🎬', mp3: '🎧', wav: '🎧', m4a: '🎧', zip: '🗜'
}
const cwIcon = (row: CoursewareRow) => EXT_ICON[row.fileExt] || '📁'


const ATTR_OPTIONS = Object.entries(ATTR_LABELS).map(([value, label]) => ({ value, label }))
const ROLE_OPTIONS = Object.entries(ROLE_LABELS).map(([value, label]) => ({ value, label }))
const DIFF_OPTIONS = Object.entries(DIFFICULTY_LABELS).map(([value, label]) => ({ value, label }))

// ---------------- ① 素材池（按库挑选） ----------------
const libOpts = ref<{ id: number; name: string; libCode: string; materialCount: number }[]>([])
const libId = ref<number | undefined>(undefined)
const materials = ref<RawMaterial[]>([])
const matLoading = ref(false)
const matTotal = ref(0)

async function loadLibs() {
  libOpts.value = await libraryOptions()
}

async function loadMaterials() {
  matLoading.value = true
  try {
    const d = await listMaterials({ libraryId: libId.value, auditStatus: 'PASSED', page: 1, size: 60 })
    materials.value = d.records
    matTotal.value = d.total
  } finally {
    matLoading.value = false
  }
}

// ---------------- ② 智能体建议 ----------------
const tasks = ref<CreationTask[]>([])
const active = ref<CreationTask | null>(null)
const composing = ref<string>('')  // 'id:1' | 'lib:2' | 'batch' 表示进行中的操作
const saving = ref(false)
const sug = reactive<Partial<Suggestion>>({})
const editable = computed(() => active.value?.status === 'WAIT_CONFIRM' && !!active.value?.result)

const composedMaterialIds = computed(() =>
  new Set(tasks.value.filter((t) => t.status === 'CONFIRMED').map((t) => t.materialId))
)
const waitConfirmTasks = computed(() => tasks.value.filter((t) => t.status === 'WAIT_CONFIRM'))

function openTask(t: CreationTask) {
  active.value = t
  Object.keys(sug).forEach((k) => delete (sug as Record<string, unknown>)[k])
  if (t.result) Object.assign(sug, JSON.parse(JSON.stringify(t.result)))
}
function openSug(s: Suggestion) {
  active.value = { id: 0, materialId: s.sourceMaterialId, materialTitle: '', fileType: '', status: 'WAIT_CONFIRM', result: s }
  Object.keys(sug).forEach((k) => delete (sug as Record<string, unknown>)[k])
  Object.assign(sug, JSON.parse(JSON.stringify(s)))
}

async function loadTasks() {
  tasks.value = await listCreationTasks()
  // 只展示备课相关的（compose 任务）
  const pending = tasks.value.find((x) => x.status === 'WAIT_CONFIRM')
  if (pending && !active.value) openTask(pending)
}

/** 单条素材备课 */
async function composeOne(m: RawMaterial) {
  if (composedMaterialIds.value.has(m.id)) {
    ElMessage.info('该素材已生成过教材，可在下方「我的教材」中继续备课')
    return
  }
  composing.value = 'id:' + m.id
  try {
    await compose(m.id)
    await loadTasks()
    const t = tasks.value.find((x) => x.materialId === m.id && x.status === 'WAIT_CONFIRM')
    if (t) openTask(t)
    ElMessage.success('智能体已生成教材建议，请人工确认')
  } catch (e: unknown) {
    ElMessage.error((e as { msg?: string })?.msg || '创作失败')
  } finally {
    composing.value = ''
  }
}

/** 整库批量备课：为库内所有未创作过的过审素材生成建议 */
async function composeLibrary() {
  const fresh = materials.value.filter((m) => !composedMaterialIds.value.has(m.id))
  if (fresh.length === 0) { ElMessage.warning('当前库内素材都已创作过教材'); return }
  try {
    await ElMessageBox.confirm(
      `将为当前库内 ${fresh.length} 条过审素材批量生成教材建议，生成后可逐条精修确认。`,
      '批量备课', { confirmButtonText: '开始批量备课', type: 'info' }
    )
  } catch { return }
  composing.value = 'batch'
  let ok = 0
  for (const m of fresh) {
    try { await compose(m.id); ok++ } catch { /* 单条失败不影响整体 */ }
  }
  await loadTasks()
  composing.value = ''
  ElMessage.success(`已生成 ${ok} 份教材建议，请在右侧逐条确认`)
}

async function doConfirm() {
  if (!active.value || !sug.title) { ElMessage.warning('教材标题不能为空'); return }
  if (!active.value.id) { ElMessage.warning('请从「待确认建议」中选择一条'); return }
  saving.value = true
  try {
    const r = await confirmCreation(active.value.id, sug as Suggestion)
    ElMessage.success(`教材「${sug.title}」已入库，可继续备课章节`)
    await Promise.all([loadTasks(), loadMyTextbooks()])
    active.value = null
    // 直接进入教材备课
    await openLesson(r.textbookId)
  } finally {
    saving.value = false
  }
}

async function doReject() {
  if (!active.value?.id) return
  try {
    await ElMessageBox.confirm('放弃这份创作建议？', '确认放弃', { type: 'warning' })
  } catch { return }
  await rejectCreation(active.value.id)
  ElMessage.info('已放弃该建议')
  active.value = null
  await loadTasks()
  const t = waitConfirmTasks.value[0]
  if (t) openTask(t)
}

// ---------------- ③ 我的教材 / 教材备课 ----------------
const myTextbooks = ref<WorkbenchItem[]>([])
const tbLoading = ref(false)
const statusFilter = ref<number | undefined>(undefined)
const lessonVisible = ref(false)
const lessonId = ref<number>(0)
const lessonLoading = ref(false)
const lessonSaving = ref(false)

const lesson = reactive({
  title: '',
  description: '',
  mainAttr: 'shi',
  auxAttrs: [] as string[],
  difficulty: 'middle',
  duration: 30 as number | null,
  roles: [] as string[],
  chapters: [] as ChapterItem[],
  sourceTitle: '',
  sourceLib: ''
})

const lessonTotal = computed(() =>
  lesson.chapters.reduce((s, c) => s + (c.duration || 0), 0)
)

async function loadMyTextbooks() {
  tbLoading.value = true
  try {
    const d = await textbookWorkbench({ mine: true, status: statusFilter.value, page: 1, size: 50 })
    myTextbooks.value = d.records
  } finally {
    tbLoading.value = false
  }
}

async function openLesson(id: number) {
  lessonId.value = id
  lessonLoading.value = true
  lessonVisible.value = true
  try {
    const d = await textbookOutline(id)
    const item = myTextbooks.value.find((t) => t.id === id)
    Object.assign(lesson, {
      title: d.textbook.title,
      description: d.textbook.description || '',
      mainAttr: d.textbook.mainAttr,
      auxAttrs: d.attrs.filter((a) => a !== d.textbook.mainAttr),
      difficulty: d.textbook.difficulty,
      duration: d.textbook.duration,
      roles: d.roles,
      chapters: (d.chapters || []).map((c) => ({ title: c.title, duration: c.duration })),
      sourceTitle: item?.sourceMaterialTitle || '',
      sourceLib: item?.sourceLibraryName || ''
    })
    if (lesson.chapters.length === 0) addChapter()
  } finally {
    lessonLoading.value = false
  }
}

function addChapter() {
  lesson.chapters.push({ title: `第${lesson.chapters.length + 1}章 `, duration: 15 })
}
function removeChapter(i: number) {
  lesson.chapters.splice(i, 1)
}
function moveChapter(i: number, dir: -1 | 1) {
  const j = i + dir
  if (j < 0 || j >= lesson.chapters.length) return
  const arr = lesson.chapters
  ;[arr[i], arr[j]] = [arr[j], arr[i]]
}

async function saveLessonData() {
  if (!lesson.title.trim()) { ElMessage.warning('教材标题不能为空'); return }
  lessonSaving.value = true
  try {
    await saveLesson(lessonId.value, {
      textbook: {
        title: lesson.title,
        description: lesson.description,
        mainAttr: lesson.mainAttr,
        difficulty: lesson.difficulty,
        duration: lesson.duration
      },
      roles: lesson.roles,
      auxAttrs: lesson.auxAttrs,
      chapters: lesson.chapters.filter((c) => c.title.replace(/^第\d+章\s*/, '').trim())
    })
    ElMessage.success('备课内容已保存')
    lessonVisible.value = false
    await loadMyTextbooks()
  } finally {
    lessonSaving.value = false
  }
}

const STATUS_TAG: Record<string, { label: string; type: 'warning' | 'success' | 'info' | 'danger' }> = {
  RUNNING: { label: '创作中', type: 'warning' },
  WAIT_CONFIRM: { label: '待确认', type: 'info' },
  CONFIRMED: { label: '已入库', type: 'success' },
  FAILED: { label: '已放弃', type: 'danger' }
}

onMounted(async () => {
  await Promise.all([loadLibs(), loadMyTextbooks(), loadTasks()])
  await loadMaterials()
})
</script>

<template>
  <div class="prep">
    <!-- 顶部横幅 -->
    <div class="banner">
      <PageBack on-banner />
      <div class="b-left">
        <div class="b-title">备课中心</div>
        <div class="b-desc">
          把素材库中已过审的素材，交给智能体生成教材骨架，人工精修后入库；入库后还能继续编排章节、录制课程
        </div>
      </div>
      <div class="steps">
        <div class="step" :class="{ on: true }"><b>1</b> 挑素材</div>
        <div class="arrow">→</div>
        <div class="step" :class="{ on: waitConfirmTasks.length > 0 }"><b>2</b> 智能体建议</div>
        <div class="arrow">→</div>
        <div class="step"><b>3</b> 确认入库</div>
      </div>
    </div>

    <!-- 主区：素材池 + 建议编辑 -->
    <div class="cols">
      <!-- 左：素材池 -->
      <el-card shadow="never" class="col">
        <template #header>
          <div class="head">
            <span class="pt">① 从素材库挑素材</span>
            <el-button text size="small" :loading="matLoading" @click="loadMaterials">刷新</el-button>
          </div>
        </template>
        <div class="lib-bar">
          <el-select v-model="libId" placeholder="全部素材库" clearable size="small" style="width: 100%"
                     @change="loadMaterials">
            <el-option v-for="l in libOpts" :key="l.id" :value="l.id"
                       :label="`${l.name}（${l.materialCount}）`" />
          </el-select>
          <el-button size="small" type="primary" plain :loading="composing === 'batch'"
                     :disabled="!!composing" @click="composeLibrary">
            整库批量备课
          </el-button>
        </div>

        <div v-loading="matLoading" class="mat-list">
          <div v-for="m in materials" :key="m.id" class="mat">
            <div class="mat-main">
              <el-tag size="small" type="info">{{ FILE_TYPE_LABELS[m.fileType] || m.fileType }}</el-tag>
              <span class="mat-title link" :title="`浏览原件：${m.title}`" @click="browseMat(m.id)">{{ m.title }}</span>
              <el-icon class="mat-eye" title="在线浏览原件" @click="browseMat(m.id)"><View /></el-icon>
            </div>
            <div class="mat-sub">
              {{ m.libraryName || '-' }} · {{ formatSize(m.fileSize) }}
              <span v-if="m.creatorName"> · {{ m.creatorName }}</span>
            </div>
            <el-button size="small" type="primary" plain class="mat-btn"
                       :loading="composing === 'id:' + m.id"
                       :disabled="!!composing || composedMaterialIds.has(m.id)"
                       @click="composeOne(m)">
              <el-icon style="margin-right:4px"><MagicStick /></el-icon>
              {{ composedMaterialIds.has(m.id) ? '已生成过教材' : '用这份素材备课' }}
            </el-button>
          </div>
          <el-empty v-if="!materials.length && !matLoading"
                    description="当前没有已过审的素材，先到素材库上传并审核" :image-size="60" />
        </div>
        <div class="mat-foot">共 {{ matTotal }} 条过审素材 · 建议先整库批量生成，再逐条精修</div>
      </el-card>

      <!-- 右：智能体建议 -->
      <el-card shadow="never" class="col wide">
        <template #header>
          <div class="head">
            <span class="pt">② 智能体建议 · 人工精修</span>
            <el-tag v-if="active" size="small" :type="STATUS_TAG[active.status]?.type">
              {{ STATUS_TAG[active.status]?.label || active.status }}
            </el-tag>
          </div>
        </template>

        <div v-if="waitConfirmTasks.length > 1" class="pending-bar">
          <span class="pb-label">待确认 {{ waitConfirmTasks.length }} 份：</span>
          <el-tag v-for="t in waitConfirmTasks" :key="t.id" class="pb-tag"
                  :effect="active?.id === t.id ? 'dark' : 'plain'" @click="openTask(t)">
            {{ t.result?.title || t.materialTitle }}
          </el-tag>
        </div>

        <el-empty v-if="!active"
                  description="在左侧选一份素材点「用这份素材备课」，智能体会生成教材建议"
                  :image-size="90" />

        <div v-else class="detail">
          <div class="src-line">
            <el-icon><Document /></el-icon>
            来源素材：<b>{{ active.materialTitle }}</b>
            <span class="engine">{{ sug.engine || 'rule-v1' }}</span>
          </div>

          <el-form label-width="92px" :disabled="!editable" class="form">
            <el-form-item label="教材标题">
              <el-input v-model="sug.title" maxlength="60" show-word-limit />
            </el-form-item>
            <el-form-item label="教材简介">
              <el-input v-model="sug.description" type="textarea" :rows="3" maxlength="400" show-word-limit />
            </el-form-item>
            <el-row :gutter="12">
              <el-col :span="8">
                <el-form-item label="六维主属性" label-width="88px">
                  <el-select v-model="sug.mainAttr" style="width:100%">
                    <el-option v-for="o in ATTR_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="辅助属性" label-width="82px">
                  <el-select v-model="sug.auxAttrs" multiple collapse-tags style="width:100%">
                    <el-option v-for="o in ATTR_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="难度" label-width="60px">
                  <el-select v-model="sug.difficulty" style="width:100%">
                    <el-option v-for="o in DIFF_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
                  </el-select>
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="适配角色">
              <el-select v-model="sug.roles" multiple collapse-tags style="width:100%">
                <el-option v-for="o in ROLE_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
              </el-select>
            </el-form-item>
            <el-form-item label="章节大纲">
              <div class="chapters">
                <div v-for="(c, i) in sug.chapters" :key="i" class="ch">
                  <span class="ch-idx">{{ i + 1 }}</span>
                  <el-input v-model="c.title" size="small" />
                  <el-input-number v-model="c.duration" size="small" :min="5" :max="180" :step="5"
                                   controls-position="right" style="width:110px" />
                  <span class="ch-min">分钟</span>
                </div>
              </div>
            </el-form-item>
          </el-form>

          <div class="actions">
            <template v-if="editable">
              <el-button type="primary" :loading="saving" @click="doConfirm">
                确认入库并进入备课
              </el-button>
              <el-button type="danger" plain @click="doReject">放弃建议</el-button>
            </template>
            <template v-else-if="active.status === 'CONFIRMED'">
              <el-button type="success" plain @click="openLesson(sug.textbookId!)">
                继续备课这份教材 →
              </el-button>
            </template>
          </div>
        </div>
      </el-card>
    </div>

    <!-- ③ 我的教材 -->
    <el-card shadow="never" class="tb-card">
      <template #header>
        <div class="head">
          <span class="pt">③ 我的教材（备课成果）</span>
          <div class="tb-actions">
            <el-radio-group v-model="statusFilter" size="small" @change="loadMyTextbooks">
              <el-radio-button :value="undefined">全部</el-radio-button>
              <el-radio-button :value="0">草稿</el-radio-button>
              <el-radio-button :value="1">已上线</el-radio-button>
            </el-radio-group>
            <el-button size="small" @click="router.push('/creation')">创作记录</el-button>
          </div>
        </div>
      </template>
      <el-table v-loading="tbLoading" :data="myTextbooks" size="small" border>
        <el-table-column prop="id" label="#" width="60" />
        <el-table-column label="教材" min-width="240">
          <template #default="{ row }">
            <div class="tb-title link" @click="browseTb(row.id)">{{ row.title }}</div>
            <div class="tb-sub">来源：{{ row.sourceMaterialTitle || '—' }}
              <span v-if="row.sourceLibraryName"> · {{ row.sourceLibraryName }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="六维" width="90">
          <template #default="{ row }">
            <el-tag size="small" effect="dark" round>{{ ATTR_LABELS[row.mainAttr] || row.mainAttr }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="难度" width="80">
          <template #default="{ row }">{{ DIFFICULTY_LABELS[row.difficulty] || row.difficulty }}</template>
        </el-table-column>
        <el-table-column label="适配角色" width="150">
          <template #default="{ row }">
            <el-tag v-for="r in row.roles" :key="r" size="small" type="info" effect="plain" style="margin-right:4px">
              {{ ROLE_LABELS[r] || r }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="章节" width="80">
          <template #default="{ row }">{{ row.chapterCount }} 章</template>
        </el-table-column>
        <el-table-column label="时长" width="80">
          <template #default="{ row }">{{ row.duration ? row.duration + ' 分' : '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '已上线' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :icon="'View'" @click="browseTb(row.id)">浏览</el-button>
            <el-button link type="primary" size="small" @click="openLesson(row.id)">备课</el-button>
            <el-button link size="small" @click="router.push('/textbooks')">教材库</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!tbLoading && myTextbooks.length === 0"
                description="还没有备好的教材，先在左侧把素材创作成教材" :image-size="70" />
    </el-card>


    <!-- ④ 我的课件（教师自传） -->
    <el-card shadow="never" class="tb-card">
      <template #header>
        <div class="head">
          <span class="pt">④ 我的课件（上传做好的课件，直接作为备课材料）</span>
          <div class="cw-up">
            <el-input v-model="cwTitle" placeholder="课件名称（留空用文件名）" size="small"
                      style="width: 200px" :disabled="cwUploading" />
            <el-upload ref="uploadRef" :auto-upload="false" :show-file-list="false" multiple
                       :on-change="onCwPick" style="display:inline-block">
              <el-button size="small" :icon="'Paperclip'" :disabled="cwUploading">
                选择文件{{ cwFileList.length ? `（已选 ${cwFileList.length}）` : '' }}
              </el-button>
            </el-upload>
            <el-button size="small" type="primary" :loading="cwUploading"
                       :icon="'Upload'" @click="doUploadCourseware">上传课件</el-button>
          </div>
        </div>
      </template>
      <el-table v-loading="cwLoading" :data="cwList" size="small">
        <el-table-column label="课件" min-width="240">
          <template #default="{ row }">
            <div class="cw-title link" @click="browseCourseware(row)">
              <span class="cw-ico">{{ cwIcon(row) }}</span>{{ row.title }}
            </div>
            <div class="cw-sub">{{ row.fileName }} · {{ formatSize(row.fileSize) }}
              <span v-if="row.textbookTitle"> · 关联教材：{{ row.textbookTitle }}</span>
              <span v-if="row.chapterTitle"> / {{ row.chapterTitle }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="ownerName" label="上传人" width="100" />
        <el-table-column label="上传时间" width="170">
          <template #default="{ row }">{{ (row.createdAt || '').replace('T', ' ').slice(0, 16) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="browseCourseware(row)">浏览</el-button>
            <el-button link type="danger" size="small" @click="removeCourseware(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!cwLoading && cwList.length === 0"
                description="还没有上传课件，把做好的 PPT / PDF / 讲义传上来，备课直接用" :image-size="70" />
    </el-card>

    <!-- 在线浏览：教材原件 / 素材原件 -->
    <TextbookViewer v-model="tbViewerVisible" :textbook-id="viewingTbId" />
    <MaterialViewer v-model="matViewerVisible" :material-id="viewingMatId" />

    <!-- 课件浏览抽屉 -->
    <el-drawer v-model="cwViewerVisible" size="84%" :title="`课件浏览 · ${cwViewerName}`" destroy-on-close>
      <FileViewer :src="cwViewerSrc" :pdf-src="cwViewerPdf" :ext="cwViewerExt" :name="cwViewerName" />
    </el-drawer>

    <!-- 教材备课抽屉 -->
    <el-drawer v-model="lessonVisible" size="620px" :title="`备课 · ${lesson.title || ''}`">
      <div v-loading="lessonLoading" class="lesson">
        <div v-if="lesson.sourceTitle" class="lesson-src">
          <el-icon><Document /></el-icon>
          来源素材：{{ lesson.sourceTitle }}
          <span v-if="lesson.sourceLib" class="muted">（{{ lesson.sourceLib }}）</span>
        </div>

        <el-form label-width="92px" label-position="top" class="lesson-form">
          <el-form-item label="教材标题">
            <el-input v-model="lesson.title" maxlength="80" show-word-limit />
          </el-form-item>
          <el-form-item label="教材简介">
            <el-input v-model="lesson.description" type="textarea" :rows="3" maxlength="400" show-word-limit />
          </el-form-item>
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="六维主属性">
                <el-select v-model="lesson.mainAttr" style="width:100%">
                  <el-option v-for="o in ATTR_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="难度">
                <el-select v-model="lesson.difficulty" style="width:100%">
                  <el-option v-for="o in DIFF_OPTIONS" :key="o.value" :value="o.value" :label="o.label" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="辅助属性">
                <el-select v-model="lesson.auxAttrs" multiple collapse-tags style="width:100%">
                  <el-option v-for="o in ATTR_OPTIONS.filter(a => a.value !== lesson.mainAttr)"
                             :key="o.value" :value="o.value" :label="o.label" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="总时长（分钟）">
                <el-input-number v-model="lesson.duration" :min="0" :max="2000" controls-position="right"
                                 style="width:100%" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="适配角色">
            <el-checkbox-group v-model="lesson.roles">
              <el-checkbox v-for="o in ROLE_OPTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
            </el-checkbox-group>
          </el-form-item>
        </el-form>

        <div class="ch-head">
          <span class="ch-title">章节大纲</span>
          <span class="ch-sum">共 {{ lesson.chapters.length }} 章 · {{ lessonTotal }} 分钟</span>
          <el-button size="small" type="primary" plain :icon="'Plus'" @click="addChapter">新增章节</el-button>
        </div>
        <div class="ch-list">
          <div v-for="(c, i) in lesson.chapters" :key="i" class="ch-row">
            <span class="ch-no">{{ i + 1 }}</span>
            <el-input v-model="c.title" size="small" placeholder="章节标题" />
            <el-input-number v-model="c.duration" size="small" :min="0" :max="300" :step="5"
                             controls-position="right" style="width: 104px" />
            <span class="ch-unit">分</span>
            <el-button link size="small" :disabled="i === 0" @click="moveChapter(i, -1)">
              <el-icon><Top /></el-icon>
            </el-button>
            <el-button link size="small" :disabled="i === lesson.chapters.length - 1" @click="moveChapter(i, 1)">
              <el-icon><Bottom /></el-icon>
            </el-button>
            <el-button link type="danger" size="small" @click="removeChapter(i)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </div>
          <el-empty v-if="lesson.chapters.length === 0" description="还没有章节，点「新增章节」开始编排"
                    :image-size="60" />
        </div>
      </div>

      <template #footer>
        <div class="drawer-foot">
          <el-button @click="lessonVisible = false">取消</el-button>
          <el-button type="primary" :loading="lessonSaving" @click="saveLessonData">保存备课</el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.cw-up { display: flex; gap: 8px; align-items: center; }
.cw-title { font-weight: 600; font-size: 13.5px; display: flex; gap: 6px; align-items: center; }
.cw-ico { font-size: 16px; }
.cw-sub { font-size: 12px; color: #94a3b8; margin-top: 2px; }

.link { cursor: pointer; }
.link:hover { color: #0f766e; text-decoration: underline; }
.mat-eye { margin-left: auto; color: #94a3b8; cursor: pointer; flex: none; }
.mat-eye:hover { color: #0f766e; }
.prep { display: flex; flex-direction: column; gap: 16px; }
.banner {
  background: linear-gradient(120deg, #0f766e, #0d9488 55%, #2dd4bf);
  color: #fff; border-radius: 12px; padding: 18px 22px;
  display: flex; align-items: center; justify-content: space-between; gap: 20px; flex-wrap: wrap;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 13px; opacity: .93; margin-top: 4px; max-width: 620px; line-height: 1.6; }
.steps { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.step {
  background: rgba(255, 255, 255, .16); border-radius: 20px; padding: 5px 14px;
  display: flex; align-items: center; gap: 6px;
}
.step.on { background: rgba(255, 255, 255, .34); font-weight: 600; }
.step b {
  width: 18px; height: 18px; border-radius: 50%; background: rgba(255, 255, 255, .85);
  color: #0f766e; display: grid; place-items: center; font-size: 11px;
}
.arrow { opacity: .7; }

.cols { display: grid; grid-template-columns: 400px 1fr; gap: 16px; align-items: start; }
@media (max-width: 1200px) { .cols { grid-template-columns: 1fr; } }
.col { border-radius: 12px; }
.col.wide { min-height: 520px; }
.head { display: flex; justify-content: space-between; align-items: center; }
.pt { font-weight: 700; color: #1e293b; }

.lib-bar { display: flex; gap: 8px; margin-bottom: 12px; }
.mat-list { display: flex; flex-direction: column; gap: 10px; max-height: 470px; overflow: auto; }
.mat { border: 1px solid #eef2f7; border-radius: 10px; padding: 12px; transition: all .15s; }
.mat:hover { border-color: #99f6e4; background: #f0fdfa; }
.mat-main { display: flex; align-items: center; gap: 8px; }
.mat-title { font-weight: 600; font-size: 13px; color: #1e293b; }
.mat-sub { font-size: 12px; color: #94a3b8; margin: 6px 0 8px; }
.mat-btn { width: 100%; }
.mat-foot { font-size: 12px; color: #94a3b8; margin-top: 10px; text-align: center; }

.pending-bar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 12px;
  background: #f0fdfa; border: 1px dashed #99f6e4; border-radius: 8px; padding: 8px 12px; }
.pb-label { font-size: 12px; color: #0f766e; }
.pb-tag { cursor: pointer; }

.detail { display: flex; flex-direction: column; }
.src-line {
  display: flex; align-items: center; gap: 6px; font-size: 13px; color: #475569;
  background: #f8fafc; border-radius: 8px; padding: 8px 12px; margin-bottom: 14px;
}
.engine {
  margin-left: auto; font-size: 11px; color: #0f766e; background: #ccfbf1;
  padding: 1px 8px; border-radius: 10px;
}
.form { margin-top: 2px; }
.chapters { display: flex; flex-direction: column; gap: 8px; width: 100%; }
.ch { display: flex; gap: 8px; align-items: center; }
.ch-idx {
  width: 20px; height: 20px; border-radius: 50%; background: #ccfbf1; color: #0f766e;
  font-size: 11px; display: grid; place-items: center; flex: none;
}
.ch-min { font-size: 12px; color: #94a3b8; }
.actions { margin-top: 14px; display: flex; gap: 10px; }

.tb-card { border-radius: 12px; }
.tb-actions { display: flex; gap: 10px; align-items: center; }
.tb-title { font-weight: 600; font-size: 13px; color: #1e293b; }
.tb-sub { font-size: 12px; color: #94a3b8; margin-top: 2px; }

.lesson { display: flex; flex-direction: column; }
.lesson-src {
  display: flex; align-items: center; gap: 6px; font-size: 13px; color: #475569;
  background: #f0fdfa; border-radius: 8px; padding: 8px 12px; margin-bottom: 14px;
}
.muted { color: #94a3b8; }
.lesson-form :deep(.el-form-item) { margin-bottom: 12px; }
.ch-head { display: flex; align-items: center; gap: 10px; margin: 6px 0 10px; }
.ch-title { font-weight: 700; font-size: 14px; color: #1e293b; }
.ch-sum { font-size: 12px; color: #94a3b8; margin-right: auto; }
.ch-list { display: flex; flex-direction: column; gap: 8px; }
.ch-row { display: flex; align-items: center; gap: 8px; }
.ch-no {
  width: 22px; height: 22px; border-radius: 6px; background: #ccfbf1; color: #0f766e;
  font-size: 11px; display: grid; place-items: center; flex: none; font-weight: 600;
}
.ch-unit { font-size: 12px; color: #94a3b8; }
.drawer-foot { display: flex; justify-content: flex-end; gap: 10px; }
</style>
