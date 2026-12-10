<script setup lang="ts">
/**
 * 教练端 / 讲师端 教学工作台：备课 → 讲课 → 课后作业 → 作业智能批改。
 *
 * 两端功能完全一致，按当前账号的主角色呈现不同称谓（教练 / 讲师 / 教学端）。
 * 备课产出课次，课次沉淀作业，作业交给 AI 批改，教师复核后回写成绩，形成教学闭环。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  closeHomework, deleteHomework, finishSession, generateQuestions, gradeAll, gradeSubmit,
  homeworkDetail, publishHomework, reviewSubmit, saveHomework, scheduleChapters,
  startSession, teachingHomeworks, teachingOverview, teachingPrep, teachingSessions,
  type GradeDetail, type HomeworkQuestion, type HomeworkRow, type PrepResp, type PrepTextbook,
  type SubmitRow, type TeachSessionRow, type TeachingOverview
} from '@/api/teaching'
import { ATTR_LABELS, DIFFICULTY_LABELS, formatSize } from '@/utils/format'
import { listCoursewares, deleteCourseware, type CoursewareRow } from '@/api/teaching'
import { coursewareTickets, textbookTickets, downloadHref, type TextbookTickets } from '@/api/media'
import { useUserStore } from '@/stores/user'
import FileViewer from '@/components/FileViewer.vue'
import { useRouter } from 'vue-router'

const user = useUserStore()
const router = useRouter()

/** 身份：教练端 / 讲师端 / 两者都有的教学端 */
const roleKind = computed(() => {
  const roles = user.roles.length ? user.roles : [user.role]
  const isCoach = roles.includes('coach')
  const isTeacher = roles.includes('teacher')
  if (isCoach && isTeacher) return { key: 'both', label: '教学端', sub: '教练 + 讲师' }
  if (isCoach) return { key: 'coach', label: '教练端', sub: '小班陪跑视角' }
  if (isTeacher) return { key: 'teacher', label: '讲师端', sub: '课程交付视角' }
  return { key: 'admin', label: '教学端', sub: '教研管理视角' }
})

const tab = ref<'prep' | 'teach' | 'homework' | 'grade'>('prep')
const TABS = [
  { key: 'prep', no: '01', label: '备课', desc: '教材 → 章节 → 排课' },
  { key: 'teach', no: '02', label: '讲课', desc: '上课 → 计时 → 结课' },
  { key: 'homework', no: '03', label: '课后作业', desc: '一键出题 → 发布' },
  { key: 'grade', no: '04', label: '智能批改', desc: 'AI 评分 → 教师复核' }
] as const

// ---------------- 概览 ----------------
const ov = ref<TeachingOverview | null>(null)
const prep = ref<PrepResp>({ textbooks: [], classes: [] })
const loading = ref(false)

async function loadOverview() {
  ov.value = await teachingOverview()
}

async function loadPrep() {
  loading.value = true
  try {
    prep.value = await teachingPrep()
    const firstUsable = prep.value.textbooks.find((b) => b.chapterCount > 0) ?? prep.value.textbooks[0] ?? null
    if (!activeBook.value) activeBook.value = firstUsable
    else {
      activeBook.value = prep.value.textbooks.find((b) => b.id === activeBook.value?.id) ?? firstUsable
    }
  } finally {
    loading.value = false
  }
}

// ---------------- ① 备课 ----------------
// ---------------- ①b 备课课件（教师自传） ----------------
const cwList = ref<CoursewareRow[]>([])
const cwLoading = ref(false)
const cwViewerVisible = ref(false)
const cwViewerSrc = ref('')
const cwViewerPdf = ref('')
const cwViewerExt = ref('')
const cwViewerName = ref('')
const CW_ICON: Record<string, string> = {
  pdf: '📕', ppt: '📊', pptx: '📊', doc: '📄', docx: '📄', xls: '📑', xlsx: '📑',
  txt: '📝', md: '📝', png: '🖼', jpg: '🖼', jpeg: '🖼', mp4: '🎬', mp3: '🎧', wav: '🎧', m4a: '🎧', zip: '🗜'
}
async function loadCoursewares() {
  cwLoading.value = true
  try { cwList.value = await listCoursewares() } finally { cwLoading.value = false }
}
async function browseCw(row: CoursewareRow) {
  const t = await coursewareTickets(row.id)
  if (!t.hasFile) { ElMessage.warning(t.reason || '课件原件缺失'); return }
  cwViewerSrc.value = t.contentUrl || ''
  cwViewerPdf.value = t.previewUrl || ''
  cwViewerExt.value = t.ext || ''
  cwViewerName.value = t.fileName
  cwViewerVisible.value = true
}
async function removeCw(row: CoursewareRow) {
  await ElMessageBox.confirm(`确认删除课件「${row.title}」？`, '提示', { type: 'warning' })
  await deleteCourseware(row.id)
  ElMessage.success('已删除')
  await loadCoursewares()
}

const activeBook = ref<PrepTextbook | null>(null)
const pickedChapters = ref<number[]>([])
const scheduleDlg = ref(false)
const scheduleForm = reactive({
  classId: undefined as number | undefined,
  startDate: '',
  time: '19:00',
  duration: 90,
  gapDays: 7,
  mode: 'LIVE'
})

function pickBook(b: PrepTextbook) {
  activeBook.value = b
  pickedChapters.value = []
}

function onChapterSelect(rows: { id: number }[]) {
  pickedChapters.value = rows.map((r) => r.id)
}

function openSchedule() {
  if (!pickedChapters.value.length) {
    ElMessage.warning('请先勾选要讲授的章节')
    return
  }
  scheduleForm.classId = prep.value.classes[0]?.id
  const d = new Date()
  d.setDate(d.getDate() + 1)
  scheduleForm.startDate = d.toISOString().slice(0, 10)
  scheduleDlg.value = true
}

async function doSchedule() {
  if (!scheduleForm.classId || !scheduleForm.startDate) {
    ElMessage.warning('请选择班级与开课日期')
    return
  }
  const r = await scheduleChapters({
    classId: scheduleForm.classId,
    chapterIds: pickedChapters.value,
    startDate: scheduleForm.startDate,
    time: scheduleForm.time,
    duration: scheduleForm.duration,
    gapDays: scheduleForm.gapDays,
    mode: scheduleForm.mode
  })
  ElMessage.success(`已排入 ${r.scheduled} 节课，可在「讲课」中开始上课`)
  scheduleDlg.value = false
  pickedChapters.value = []
  await Promise.all([loadOverview(), loadPrep(), loadSessions()])
}

// ---------------- ② 讲课 ----------------
const sessions = ref<TeachSessionRow[]>([])
const sessionScope = ref<'todo' | 'done' | 'all'>('todo')
const classroom = ref(false)
const currentSession = ref<TeachSessionRow | null>(null)
const clock = ref('00:00:00')
let timer: number | undefined

const shownSessions = computed(() => {
  if (sessionScope.value === 'all') return sessions.value
  if (sessionScope.value === 'todo') return sessions.value.filter((s) => s.status !== 'FINISHED')
  return sessions.value.filter((s) => s.status === 'FINISHED')
})

async function loadSessions() {
  sessions.value = await teachingSessions()
}

function tick() {
  if (!currentSession.value) return
  if (currentSession.value.status === 'SCHEDULED') { clock.value = '00:00:00'; return }
  const start = new Date(currentSession.value.startTime).getTime()
  const diff = Math.max(0, Date.now() - start)
  const h = Math.floor(diff / 3600000)
  const m = Math.floor((diff % 3600000) / 60000)
  const s = Math.floor((diff % 60000) / 1000)
  clock.value = [h, m, s].map((x) => String(x).padStart(2, '0')).join(':')
}

// 课堂教材播放台
const roomTbId = ref<number | null>(null)
const roomTickets = ref<TextbookTickets | null>(null)
const roomTbLoading = ref(false)
const roomStage = ref<'read' | 'outline'>('read')
const roomFull = ref(false)

/** 载入某本教材的播放票据（课次默认教材 / 教师临时切换） */
async function loadRoomTextbook(tbId?: number | null) {
  roomTbId.value = tbId ?? null
  roomTickets.value = null
  if (!tbId) return
  roomTbLoading.value = true
  try {
    roomTickets.value = await textbookTickets(tbId)
  } catch (e) {
    ElMessage.warning('教材原件加载失败，可换一本教材或稍后重试')
  } finally {
    roomTbLoading.value = false
  }
}

/** 当前课次关联教材在「我的教材」里的信息（用于章节切换与标题展示） */
const roomBook = computed(() => prep.value.textbooks.find((b) => b.id === roomTbId.value) || null)
const roomChapters = computed(() => roomBook.value?.chapters || [])

/** 播放源：Office 走转 PDF，其它走原件 */
const roomSrc = computed(() => roomTickets.value?.contentUrl || '')
const roomPdf = computed(() => roomTickets.value?.previewUrl || '')

function openRoomFull() { roomFull.value = true }

async function openClassroom(s: TeachSessionRow) {
  currentSession.value = s
  classroom.value = true
  clock.value = '00:00:00'
  if (timer) window.clearInterval(timer)
  timer = window.setInterval(tick, 1000)
  roomStage.value = 'read'
  await loadRoomTextbook(s.textbookId)
  // 课次没挂教材时，自动用第一本教材兜底，保证讲课时一定有东西可播
  if (!s.textbookId && prep.value.textbooks.length) await loadRoomTextbook(prep.value.textbooks[0].id)
}

async function doStart() {
  if (!currentSession.value) return
  await startSession(currentSession.value.id)
  ElMessage.success('已开始上课，计时已启动')
  await loadSessions()
  currentSession.value = sessions.value.find((x) => x.id === currentSession.value?.id) ?? currentSession.value
}

async function doFinish() {
  if (!currentSession.value) return
  await ElMessageBox.confirm(
    '结课后将写入课堂记录，并可在「课后作业」中为该课次布置作业。确认结课？',
    '结课确认', { type: 'info', confirmButtonText: '确认结课' }
  )
  await finishSession(currentSession.value.id, { summary: '' })
  ElMessage.success('已结课，记得布置课后作业')
  classroom.value = false
  if (timer) window.clearInterval(timer)
  await Promise.all([loadSessions(), loadOverview()])
}

// ---------------- ③ 课后作业 ----------------
const homeworks = ref<HomeworkRow[]>([])
const hwFilter = ref<string>('')
const hwDlg = ref(false)
const hwSaving = ref(false)
const hwForm = reactive({
  id: undefined as number | undefined,
  sessionId: undefined as number | undefined,
  chapterId: undefined as number | undefined,
  title: '',
  hwType: 'EXERCISE',
  description: '',
  deadline: '',
  questions: [] as HomeworkQuestion[]
})
const generating = ref(false)
const newPoint = ref<string[]>([])

/** 给某道题追加一个参考要点 */
function addPoint(i: number) {
  const t = (newPoint.value[i] || '').trim()
  if (!t) return
  hwForm.questions[i].refPoints.push(t)
  newPoint.value[i] = ''
}

async function loadHomeworks() {
  homeworks.value = await teachingHomeworks(hwFilter.value ? { status: hwFilter.value } : undefined)
}

function hwStat(h: HomeworkRow) {
  return `${h.submitCount} 份提交 · ${h.pendingCount} 待批改 · ${h.avgScore ?? '—'} 平均分`
}

function openHwCreate(session?: TeachSessionRow) {
  Object.assign(hwForm, {
    id: undefined,
    sessionId: session?.id,
    chapterId: session?.chapterId ?? undefined,
    title: session ? `${session.title} · 课后作业` : '',
    hwType: 'EXERCISE',
    description: '',
    deadline: '',
    questions: []
  })
  hwDlg.value = true
}

async function doGenerate() {
  if (!hwForm.chapterId) {
    ElMessage.warning('请先选择关联课次（或章节）')
    return
  }
  generating.value = true
  try {
    const r = await generateQuestions({ chapterId: hwForm.chapterId, count: 4 })
    hwForm.questions = r.questions
    if (!hwForm.title) hwForm.title = r.title
    ElMessage.success('已生成 4 道题，可逐题修改后保存')
  } finally {
    generating.value = false
  }
}

function onHwSessionChange(id?: number) {
  const s = sessions.value.find((x) => x.id === id)
  if (s) {
    hwForm.chapterId = s.chapterId ?? undefined
    if (!hwForm.title) hwForm.title = `${s.title} · 课后作业`
  }
}

async function doSaveHw(publish: boolean) {
  if (!hwForm.title.trim()) { ElMessage.warning('作业标题不能为空'); return }
  if (!hwForm.questions.length) { ElMessage.warning('请先生成或填写题目'); return }
  hwSaving.value = true
  try {
    const r = await saveHomework({
      id: hwForm.id,
      sessionId: hwForm.sessionId ?? null,
      chapterId: hwForm.chapterId ?? null,
      title: hwForm.title,
      hwType: hwForm.hwType,
      description: hwForm.description,
      deadline: hwForm.deadline || null,
      questions: hwForm.questions,
      status: publish ? 'PUBLISHED' : 'DRAFT'
    })
    if (publish) await publishHomework(r.id)
    ElMessage.success(publish ? '作业已发布，学员可提交' : '作业已存为草稿')
    hwDlg.value = false
    await Promise.all([loadHomeworks(), loadOverview()])
  } finally {
    hwSaving.value = false
  }
}

async function doPublish(h: HomeworkRow) {
  await publishHomework(h.id)
  ElMessage.success('已发布')
  await loadHomeworks()
}

async function doClose(h: HomeworkRow) {
  await ElMessageBox.confirm('关闭后学员无法再提交，确认？', '关闭作业', { type: 'warning' })
  await closeHomework(h.id)
  ElMessage.success('已关闭')
  await loadHomeworks()
}

async function doDeleteHw(h: HomeworkRow) {
  await ElMessageBox.confirm('删除后作业与批改记录不可恢复，确认？', '删除作业', { type: 'warning' })
  await deleteHomework(h.id)
  ElMessage.success('已删除')
  await loadHomeworks()
}

// ---------------- ④ 智能批改 ----------------
const gradeHw = ref<HomeworkRow | null>(null)
const gradeDetail = ref<{ homework: HomeworkRow; questions: HomeworkQuestion[]; submits: SubmitRow[] } | null>(null)
const activeSubmit = ref<SubmitRow | null>(null)
const grading = ref(false)

const levelType = (lv?: string | null) =>
  ({ EXCELLENT: 'success', GOOD: 'primary', PASS: 'warning', WEAK: 'danger' }[lv ?? ''] ?? 'info') as
    'success' | 'primary' | 'warning' | 'danger' | 'info'

const scoreOf = (s: SubmitRow) => s.finalScore ?? s.aiScore ?? null

function detailOf(s: SubmitRow): GradeDetail | null {
  const d = s.aiDetail
  if (!d || typeof d !== 'object' || Array.isArray(d)) return null
  return d as GradeDetail
}

async function openGrade(h?: HomeworkRow) {
  if (h) gradeHw.value = h
  if (!gradeHw.value) return
  tab.value = 'grade'
  gradeDetail.value = await homeworkDetail(gradeHw.value.id)
  activeSubmit.value = gradeDetail.value.submits[0] ?? null
}

function pickSubmit(s: SubmitRow) {
  activeSubmit.value = s
}

async function doGradeOne() {
  if (!activeSubmit.value) return
  grading.value = true
  try {
    await gradeSubmit(activeSubmit.value.id)
    await refreshGrade()
    ElMessage.success('AI 批改完成')
  } finally {
    grading.value = false
  }
}

async function doGradeAll() {
  if (!gradeHw.value) return
  grading.value = true
  try {
    const r = await gradeAll(gradeHw.value.id)
    await refreshGrade()
    ElMessage.success(`已批改 ${r.graded} 份，平均 ${r.avgScore} 分`)
    await loadOverview()
  } finally {
    grading.value = false
  }
}

async function refreshGrade() {
  if (!gradeHw.value) return
  const keep = activeSubmit.value?.id
  gradeDetail.value = await homeworkDetail(gradeHw.value.id)
  activeSubmit.value = gradeDetail.value.submits.find((s) => s.id === keep) ?? gradeDetail.value.submits[0] ?? null
}

const reviewForm = reactive({ finalScore: undefined as number | undefined, finalComment: '' })

function syncReview() {
  reviewForm.finalScore = activeSubmit.value?.finalScore ?? activeSubmit.value?.aiScore ?? undefined
  reviewForm.finalComment = activeSubmit.value?.finalComment ?? ''
}

async function doReview() {
  if (!activeSubmit.value) return
  await reviewSubmit(activeSubmit.value.id, {
    finalScore: reviewForm.finalScore,
    finalComment: reviewForm.finalComment
  })
  ElMessage.success('已复核，成绩生效')
  await refreshGrade()
}

// ---------------- 生命周期 ----------------
onMounted(async () => {
  loadCoursewares()
  await Promise.all([loadOverview(), loadPrep(), loadSessions(), loadHomeworks()])
})

function switchTab(k: typeof tab.value) {
  tab.value = k
  if (k === 'teach') loadSessions()
  if (k === 'homework') loadHomeworks()
  if (k === 'grade') {
    loadHomeworks().then(() => {
      // 默认选提交最多的一份作业，省一步点击
      if (!gradeHw.value && homeworks.value.length) {
        gradeHw.value = [...homeworks.value].sort((a, b) => b.submitCount - a.submitCount)[0]
        openGrade()
      }
    })
  }
}

function fmtTime(s?: string | null) {
  if (!s) return '—'
  return s.replace('T', ' ').slice(0, 16)
}

function weekday(s?: string) {
  if (!s) return ''
  const d = new Date(s)
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()] ?? ''
}

function minutesOf(b: PrepTextbook) {
  return b.chapters.reduce((sum, c) => sum + (c.duration ?? 0), 0)
}
</script>

<template>
  <div class="page-card ts">
    <PageBack style="margin-bottom: 12px" />
    <!-- 顶部身份 + KPI -->
    <header class="ts-head">
      <div class="ts-id">
        <div class="ts-avatar">{{ roleKind.label.slice(0, 1) }}</div>
        <div class="ts-id-txt">
          <div class="ts-title">
            {{ roleKind.label }}
            <el-tag size="small" effect="plain" class="ts-role">{{ roleKind.sub }}</el-tag>
          </div>
          <div class="ts-sub">
            备课 → 讲课 → 课后作业 → 智能批改，一条链路完成教学交付
          </div>
        </div>
        <div class="ts-who">
          <el-icon><UserFilled /></el-icon>
          {{ user.realName || '当前账号' }}
        </div>
      </div>

      <div class="kpis">
        <div class="kpi">
          <div class="k-label">我的教材</div>
          <div class="k-val">{{ ov?.myTextbooks ?? 0 }}<span>份</span></div>
          <div class="k-hint">{{ ov?.totalSessions ?? 0 }} 节课次已排</div>
        </div>
        <div class="kpi warm">
          <div class="k-label">待上课次</div>
          <div class="k-val">{{ ov?.todoSessions ?? 0 }}<span>节</span></div>
          <div class="k-hint">
            <template v-if="ov?.nextSession">
              下一节 {{ fmtTime(ov.nextSession.startTime) }}
            </template>
            <template v-else>暂无待上课程</template>
          </div>
        </div>
        <div class="kpi warn">
          <div class="k-label">待批改</div>
          <div class="k-val">{{ ov?.pendingGrade ?? 0 }}<span>份</span></div>
          <div class="k-hint">累计提交 {{ ov?.submitCount ?? 0 }} 份</div>
        </div>
        <div class="kpi cool">
          <div class="k-label">作业均分</div>
          <div class="k-val">{{ ov?.avgScore ?? 0 }}<span>分</span></div>
          <div class="k-hint">{{ ov?.publishHomework ?? 0 }} 份已发布</div>
        </div>
      </div>
    </header>

    <!-- 课件浏览抽屉 -->
    <el-drawer v-model="cwViewerVisible" size="84%" :title="`课件浏览 · ${cwViewerName}`" destroy-on-close>
      <FileViewer :src="cwViewerSrc" :pdf-src="cwViewerPdf" :ext="cwViewerExt" :name="cwViewerName" />
    </el-drawer>

    <!-- 四步导航（非首步时可回到备课，作为步骤级返回） -->
    <div v-if="tab !== 'prep'" class="step-back">
      <PageBack label="返回备课" link @click.prevent="switchTab('prep')" />
      <span class="step-back-hint">当前处于第 {{ TABS.findIndex(t => t.key === tab) + 1 }} 步</span>
    </div>
    <nav class="ts-steps">
      <button v-for="t in TABS" :key="t.key" class="step" :class="{ on: tab === t.key }"
              @click="switchTab(t.key as typeof tab.value)">
        <span class="s-no">{{ t.no }}</span>
        <span class="s-body">
          <span class="s-label">{{ t.label }}</span>
          <span class="s-desc">{{ t.desc }}</span>
        </span>
        <el-icon v-if="tab === t.key" class="s-arrow"><ArrowRight /></el-icon>
      </button>
    </nav>

    <!-- ==================== ① 备课 ==================== -->
    <section v-show="tab === 'prep'" class="panel" v-loading="loading">
      <div class="cols">
        <div class="col books">
          <div class="col-head">
            <span>我的教材（{{ prep.textbooks.length }}）</span>
            <el-button text size="small" @click="loadPrep">刷新</el-button>
          </div>
          <div class="book-list">
            <div v-for="b in prep.textbooks" :key="b.id" class="book" :class="{ on: activeBook?.id === b.id }"
                 @click="pickBook(b)">
              <div class="b-top">
                <span class="b-title">{{ b.title }}</span>
                <el-tag size="small" :type="b.status === 1 ? 'success' : 'info'" effect="plain">
                  {{ b.status === 1 ? '已上线' : '草稿' }}
                </el-tag>
              </div>
              <div class="b-meta">
                <el-tag size="small" effect="dark" class="dim">{{ ATTR_LABELS[b.mainAttr] || b.mainAttr }}</el-tag>
                <span>{{ DIFFICULTY_LABELS[b.difficulty] || b.difficulty }}</span>
                <span>· {{ b.chapterCount }} 章</span>
                <span v-if="minutesOf(b)">· {{ minutesOf(b) }} 分钟</span>
              </div>
              <div class="b-progress">
                <div class="bp-bar">
                  <i :style="{ width: (b.chapterCount ? (b.scheduledCount / b.chapterCount) * 100 : 0) + '%' }" />
                </div>
                <span>{{ b.scheduledCount }}/{{ b.chapterCount }} 章已排课</span>
              </div>
            </div>
            <el-empty v-if="!prep.textbooks.length" description="还没有教材，先到备课中心生成教材" :image-size="70" />
          </div>
        </div>

        <div class="col chapters">
          <div class="col-head">
            <span>{{ activeBook ? activeBook.title : '章节' }}</span>
            <div class="head-ops">
              <span v-if="pickedChapters.length" class="picked">已选 {{ pickedChapters.length }} 章</span>
              <el-button type="primary" size="small" :icon="'Calendar'" :disabled="!pickedChapters.length"
                         @click="openSchedule">排入讲课</el-button>
            </div>
          </div>

          <el-table v-if="activeBook" :data="activeBook.chapters" size="small" class="ch-table"
                    @selection-change="onChapterSelect">
            <el-table-column type="selection" width="42" :selectable="(r: any) => !r.scheduled" />
            <el-table-column label="章节" min-width="260">
              <template #default="{ row }">
                <div class="ch-title">{{ row.title }}</div>
                <div class="ch-sub">{{ row.duration || '—' }} 分钟</div>
              </template>
            </el-table-column>
            <el-table-column label="排课" width="190">
              <template #default="{ row }">
                <el-tag v-if="row.scheduled" size="small" :type="row.sessionStatus === 'FINISHED' ? 'info' : 'success'">
                  {{ fmtTime(row.sessionStart) }}
                </el-tag>
                <span v-else class="muted">未排课</span>
              </template>
            </el-table-column>
            <el-table-column label="作业" width="90">
              <template #default="{ row }">
                <span :class="row.homeworkCount ? 'has-hw' : 'muted'">
                  {{ row.homeworkCount ? row.homeworkCount + ' 份' : '—' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.scheduled" link type="primary" size="small"
                           @click="openClassroom(sessions.find(s => s.id === row.sessionId) || { id: row.sessionId, classId: 0, title: row.title, lessonNo: 0, mode: 'LIVE', startTime: row.sessionStart || '', duration: 90, status: row.sessionStatus as any, teacherId: 0 })">
                  去上课
                </el-button>
                <span v-else class="muted">勾选后右侧排课</span>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="从左侧选择一份教材查看章节" :image-size="80" />

          <div class="prep-tip">
            <el-icon><InfoFilled /></el-icon>
            勾选章节 → 选班级与起始日期，系统按「每周 1 节」自动排出课次；已排课的章节不会重复排。
          </div>
        </div>
      </div>

      <!-- 备课课件 -->
      <div class="cw-panel">
        <div class="col-head">
          <span>备课课件（{{ cwList.length }}）· 自己做好的 PPT / PDF / 讲义，点击直接浏览</span>
          <el-button text size="small" @click="router.push('/prep')">去备课中心上传</el-button>
        </div>
        <div v-loading="cwLoading" class="cw-grid">
          <div v-for="c in cwList.slice(0, 8)" :key="c.id" class="cw-card" @click="browseCw(c)">
            <span class="cw-ico">{{ CW_ICON[c.fileExt] || '📁' }}</span>
            <div class="cw-txt">
              <div class="cw-t">{{ c.title }}</div>
              <div class="cw-m">{{ formatSize(c.fileSize) }}<span v-if="c.chapterTitle"> · {{ c.chapterTitle }}</span></div>
            </div>
            <el-button link type="danger" size="small" class="cw-del"
                       @click.stop="removeCw(c)">删</el-button>
          </div>
          <div v-if="!cwLoading && cwList.length === 0" class="cw-empty">
            还没有课件 · 到备课中心上传做好的课件
          </div>
        </div>
      </div>
    </section>

    <!-- ==================== ② 讲课 ==================== -->
    <section v-show="tab === 'teach'" class="panel" v-loading="loading">
      <div class="col-head wide-head">
        <div class="seg">
          <el-radio-group v-model="sessionScope" size="small">
            <el-radio-button value="todo">待上 / 进行中</el-radio-button>
            <el-radio-button value="done">已结课</el-radio-button>
            <el-radio-button value="all">全部</el-radio-button>
          </el-radio-group>
        </div>
        <span class="muted">共 {{ shownSessions.length }} 节</span>
      </div>

      <div class="sess-list">
        <div v-for="s in shownSessions" :key="s.id" class="sess" :class="s.status.toLowerCase()">
          <div class="ss-time">
            <div class="ss-day">{{ (s.startTime || '').slice(5, 10) }}</div>
            <div class="ss-week">{{ weekday(s.startTime) }} {{ (s.startTime || '').slice(11, 16) }}</div>
          </div>
          <div class="ss-main">
            <div class="ss-title">
              <span class="ss-no">第 {{ s.lessonNo }} 讲</span>
              {{ s.title }}
            </div>
            <div class="ss-meta">
              <span>{{ s.className || '—' }}</span>
              <span>· {{ s.textbookTitle || '—' }}</span>
              <span>· {{ s.duration }} 分钟</span>
              <span v-if="s.room">· {{ s.room }}</span>
            </div>
          </div>
          <div class="ss-tags">
            <el-tag size="small" :type="s.status === 'FINISHED' ? 'info' : s.status === 'ONGOING' ? 'warning' : 'success'">
              {{ s.status === 'FINISHED' ? '已结课' : s.status === 'ONGOING' ? '进行中' : '待上课' }}
            </el-tag>
            <el-tag v-if="s.homeworkCount" size="small" effect="plain" type="primary">
              作业 {{ s.homeworkCount }} 份
            </el-tag>
          </div>
          <div class="ss-ops">
            <el-button v-if="s.status !== 'FINISHED'" type="primary" size="small" :icon="'VideoPlay'"
                       @click="openClassroom(s)">
              {{ s.status === 'ONGOING' ? '继续上课' : '开始上课' }}
            </el-button>
            <el-button v-else size="small" @click="openClassroom(s)">查看课堂</el-button>
            <el-button size="small" plain @click="openHwCreate(s)">布置作业</el-button>
          </div>
        </div>
        <el-empty v-if="!shownSessions.length" description="暂无课次，先在「备课」里把章节排入讲课" :image-size="80" />
      </div>
    </section>

    <!-- ==================== ③ 课后作业 ==================== -->
    <section v-show="tab === 'homework'" class="panel">
      <div class="col-head wide-head">
        <div class="seg">
          <el-radio-group v-model="hwFilter" size="small" @change="loadHomeworks">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="DRAFT">草稿</el-radio-button>
            <el-radio-button value="PUBLISHED">已发布</el-radio-button>
            <el-radio-button value="CLOSED">已关闭</el-radio-button>
          </el-radio-group>
        </div>
        <el-button type="primary" size="small" :icon="'Plus'" @click="openHwCreate()">新建作业</el-button>
      </div>

      <div class="hw-grid">
        <div v-for="h in homeworks" :key="h.id" class="hw-card">
          <div class="hw-top">
            <el-tag size="small" :type="h.status === 'PUBLISHED' ? 'success' : h.status === 'DRAFT' ? 'info' : 'warning'">
              {{ h.status === 'PUBLISHED' ? '已发布' : h.status === 'DRAFT' ? '草稿' : '已关闭' }}
            </el-tag>
            <span class="hw-title">{{ h.title }}</span>
            <el-dropdown trigger="click">
              <el-icon class="hw-more"><MoreFilled /></el-icon>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="h.status === 'DRAFT'" @click="doPublish(h)">发布作业</el-dropdown-item>
                  <el-dropdown-item v-if="h.status === 'PUBLISHED'" @click="doClose(h)">关闭作业</el-dropdown-item>
                  <el-dropdown-item divided @click="doDeleteHw(h)">删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
          <div class="hw-meta">
            <span v-if="h.sessionTitle">{{ h.sessionTitle }}</span>
            <span v-else-if="h.chapterTitle">{{ h.chapterTitle }}</span>
            <span v-else>—</span>
            <span>· 截止 {{ fmtTime(h.deadline) }}</span>
          </div>
          <div class="hw-stat">
            <div class="hs-item"><b>{{ h.submitCount }}</b><span>提交</span></div>
            <div class="hs-item warn"><b>{{ h.pendingCount }}</b><span>待批改</span></div>
            <div class="hs-item"><b>{{ h.avgScore ?? '—' }}</b><span>均分</span></div>
          </div>
          <div class="hw-ops">
            <el-button size="small" type="primary" plain :icon="'MagicStick'" @click="openGrade(h)">智能批改</el-button>
            <el-button size="small" text @click="openGrade(h)">查看提交</el-button>
          </div>
        </div>
        <el-empty v-if="!homeworks.length" description="还没有作业，点右上「新建作业」用 AI 一键出题" :image-size="80" />
      </div>
    </section>

    <!-- ==================== ④ 智能批改 ==================== -->
    <section v-show="tab === 'grade'" class="panel grade-panel">
      <div class="col-head wide-head">
        <div class="gh-left">
          <el-select v-model="gradeHw" placeholder="选择作业" size="small" style="width: 260px"
                     value-key="id" @change="openGrade()">
            <el-option v-for="h in homeworks" :key="h.id" :label="h.title" :value="h" />
          </el-select>
          <el-tag v-if="gradeHw" size="small" effect="plain">{{ gradeHw.submitCount }} 份提交</el-tag>
        </div>
        <el-button type="primary" size="small" :icon="'MagicStick'" :loading="grading"
                   :disabled="!gradeHw" @click="doGradeAll">一键批改全部</el-button>
      </div>

      <div v-if="gradeDetail" class="grade-body">
        <!-- 提交列表 -->
        <div class="sub-list">
          <div v-for="s in gradeDetail.submits" :key="s.id" class="sub" :class="{ on: activeSubmit?.id === s.id }"
               @click="pickSubmit(s); syncReview()">
            <div class="sub-av">{{ (s.userName || '?').slice(0, 1) }}</div>
            <div class="sub-main">
              <div class="sub-name">{{ s.userName || '学员' }}</div>
              <div class="sub-time">{{ fmtTime(s.createTime) }} 提交</div>
            </div>
            <div class="sub-score" :class="s.status.toLowerCase()">
              {{ scoreOf(s) ?? '—' }}
              <span v-if="s.status === 'SUBMITTED'">待批</span>
            </div>
          </div>
          <el-empty v-if="!gradeDetail.submits.length" description="还没有学员提交" :image-size="70" />
        </div>

        <!-- 批改详情 -->
        <div class="grade-detail">
          <template v-if="activeSubmit">
            <div class="gd-head">
              <div>
                <div class="gd-name">{{ activeSubmit.userName }}</div>
                <div class="gd-meta">
                  提交于 {{ fmtTime(activeSubmit.createTime) }}
                  <el-tag v-if="activeSubmit.status === 'REVIEWED'" size="small" type="success" style="margin-left:8px">
                    已复核
                  </el-tag>
                  <el-tag v-else-if="activeSubmit.status === 'AI_GRADED'" size="small" type="primary" style="margin-left:8px">
                    AI 已批
                  </el-tag>
                </div>
              </div>
              <el-button v-if="activeSubmit.status === 'SUBMITTED'" size="small" type="primary"
                         :loading="grading" :icon="'MagicStick'" @click="doGradeOne">AI 批改</el-button>
            </div>

            <template v-if="detailOf(activeSubmit)">
              <div class="score-card" :class="(detailOf(activeSubmit) as GradeDetail).level.toLowerCase()">
                <div class="sc-ring">
                  <div class="sc-num">{{ (detailOf(activeSubmit) as GradeDetail).totalScore }}</div>
                  <div class="sc-total">/100</div>
                </div>
                <div class="sc-main">
                  <div class="sc-level">
                    {{ (detailOf(activeSubmit) as GradeDetail).levelLabel }}
                    <span class="sc-words">{{ (detailOf(activeSubmit) as GradeDetail).wordCount }} 字</span>
                  </div>
                  <div class="sc-sum">{{ (detailOf(activeSubmit) as GradeDetail).strengths?.[0] }}</div>
                  <div class="sc-weak">{{ (detailOf(activeSubmit) as GradeDetail).weaknesses?.[0] }}</div>
                </div>
              </div>

              <div class="item-list">
                <div v-for="it in (detailOf(activeSubmit) as GradeDetail).items" :key="it.no" class="item">
                  <div class="it-head">
                    <span class="it-no">Q{{ it.no }}</span>
                    <span class="it-type">{{ it.type }}</span>
                    <span class="it-score">{{ it.score }}<em>/{{ it.fullScore }}</em></span>
                  </div>
                  <div class="it-stem">{{ it.stem }}</div>
                  <div class="it-pts">
                    <el-tag v-for="p in it.hitPoints" :key="p" size="small" type="success" effect="plain">✓ {{ p }}</el-tag>
                    <el-tag v-for="p in it.missPoints" :key="p" size="small" type="danger" effect="plain">✗ {{ p }}</el-tag>
                  </div>
                  <div class="it-comment">{{ it.comment }}</div>
                  <div class="it-advice">
                    <el-icon><Opportunity /></el-icon>{{ it.advice }}
                  </div>
                </div>
              </div>

              <div class="gd-comment">
                <div class="gc-label">AI 总评</div>
                <pre class="gc-text">{{ activeSubmit.aiComment }}</pre>
              </div>

              <div class="review">
                <div class="rv-label">教师复核</div>
                <div class="rv-row">
                  <span class="rv-name">最终得分</span>
                  <el-input-number v-model="reviewForm.finalScore" :min="0" :max="100" size="small"
                                   controls-position="right" style="width: 130px" />
                  <el-button size="small" type="primary" @click="doReview">确认复核</el-button>
                  <span class="rv-hint">不修改则沿用 AI 分数（{{ activeSubmit.aiScore ?? '—' }}）</span>
                </div>
                <el-input v-model="reviewForm.finalComment" type="textarea" :rows="2" size="small"
                          placeholder="给学员的个性化点评（可选）" />
              </div>
            </template>

            <div v-else class="gd-empty">
              <el-icon class="ge-ico"><MagicStick /></el-icon>
              <div class="ge-title">这份提交还没有批改</div>
              <div class="ge-desc">点击右上「AI 批改」，系统会按参考要点逐题打分并给出改进建议。</div>
            </div>
          </template>
          <el-empty v-else description="从左侧选择一份提交查看批改详情" :image-size="80" />
        </div>
      </div>
      <el-empty v-else description="先选择一份作业，查看学员提交与批改结果" :image-size="90" />
    </section>

    <!-- ==================== 排课弹窗 ==================== -->
    <el-dialog v-model="scheduleDlg" title="排入讲课" width="520px">
      <el-form label-width="96px" label-position="left">
        <el-form-item label="教学班" required>
          <el-select v-model="scheduleForm.classId" placeholder="选择班级" style="width: 100%">
            <el-option v-for="c in prep.classes" :key="c.id" :value="c.id"
                       :label="`${c.name}（${c.studentCount} 人）`" />
          </el-select>
        </el-form-item>
        <el-form-item label="已选章节">
          <div class="picked-list">
            <el-tag v-for="id in pickedChapters" :key="id" size="small" effect="plain">
              {{ activeBook?.chapters.find(c => c.id === id)?.title }}
            </el-tag>
          </div>
        </el-form-item>
        <el-form-item label="首课日期" required>
          <el-date-picker v-model="scheduleForm.startDate" type="date" value-format="YYYY-MM-DD"
                          placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-form-item label="上课时间">
          <el-time-picker v-model="scheduleForm.time" format="HH:mm" value-format="HH:mm"
                          placeholder="19:00" style="width: 100%" />
        </el-form-item>
        <el-form-item label="单节时长">
          <el-input-number v-model="scheduleForm.duration" :min="30" :max="240" :step="15"
                           controls-position="right" /> <span class="ml">分钟</span>
        </el-form-item>
        <el-form-item label="间隔">
          <el-radio-group v-model="scheduleForm.gapDays">
            <el-radio-button :value="1">每天</el-radio-button>
            <el-radio-button :value="7">每周</el-radio-button>
            <el-radio-button :value="14">两周</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="scheduleDlg = false">取消</el-button>
        <el-button type="primary" @click="doSchedule">确认排课（{{ pickedChapters.length }} 节）</el-button>
      </template>
    </el-dialog>

    <!-- ==================== 课堂抽屉 ==================== -->
    <el-drawer v-model="classroom" size="1120px" :with-header="false" destroy-on-close class="room-drawer">
      <div v-if="currentSession" class="room">
        <header class="rm-head">
          <div>
            <div class="rm-title">{{ currentSession.title }}</div>
            <div class="rm-meta">
              {{ currentSession.className || '—' }} · 第 {{ currentSession.lessonNo }} 讲 ·
              {{ fmtTime(currentSession.startTime) }} · {{ currentSession.duration }} 分钟
            </div>
          </div>
          <div class="rm-head-right">
            <el-tag :type="currentSession.status === 'FINISHED' ? 'info' : currentSession.status === 'ONGOING' ? 'warning' : 'success'">
              {{ currentSession.status === 'FINISHED' ? '已结课' : currentSession.status === 'ONGOING' ? '进行中' : '待上课' }}
            </el-tag>
            <el-button link :icon="'Close'" @click="classroom = false">关闭</el-button>
          </div>
        </header>

        <div class="rm-cols">
          <!-- 左：课堂信息与操作 -->
          <div class="rm-side">
            <div class="clock" :class="{ running: currentSession.status === 'ONGOING' }">
              <div class="clk-label">
                {{ currentSession.status === 'ONGOING' ? '课堂计时' : currentSession.status === 'FINISHED' ? '课堂已结束' : '尚未开始' }}
              </div>
              <div class="clk-num">{{ clock }}</div>
              <div class="clk-hint">
                {{ currentSession.status === 'ONGOING' ? '计时中，结课后自动写入课堂记录' : '点击下方「开始上课」启动计时' }}
              </div>
            </div>

            <div class="rm-block">
              <div class="rb-label">本章要点（讲义）</div>
              <div class="rb-body">
                <div class="rb-chapter">{{ currentSession.chapterTitle || currentSession.title }}</div>
                <div class="rb-tip">右侧可直接播放教材，讲到哪一页就翻到哪一页；可全屏投屏讲解。</div>
              </div>
            </div>

            <div class="rm-actions">
              <el-button v-if="currentSession.status === 'SCHEDULED'" type="primary" :icon="'VideoPlay'" @click="doStart">
                开始上课
              </el-button>
              <el-button v-if="currentSession.status !== 'FINISHED'" type="success" :icon="'CircleCheck'" @click="doFinish">
                结课并布置作业
              </el-button>
              <el-button v-if="currentSession.status === 'SCHEDULED'" :icon="'MagicStick'"
                         @click="openHwCreate(currentSession); classroom = false">
                提前布置作业
              </el-button>
            </div>
          </div>

          <!-- 右：教材播放台 -->
          <div class="rm-stage">
            <div class="stage-bar">
              <el-select :model-value="roomTbId" placeholder="选择要播放的教材" size="small"
                         style="width: 240px" filterable
                         @update:model-value="(v: number) => loadRoomTextbook(v)">
                <el-option v-for="b in prep.textbooks" :key="b.id" :value="b.id"
                           :label="`${b.title}（${b.chapterCount} 章）`" />
              </el-select>
              <el-tag v-if="roomChapters.length" size="small" effect="plain" type="success">
                共 {{ roomChapters.length }} 章
              </el-tag>
              <div class="stage-spacer" />
              <el-radio-group v-model="roomStage" size="small">
                <el-radio-button value="read">教材播放</el-radio-button>
                <el-radio-button value="outline">章节大纲</el-radio-button>
              </el-radio-group>
              <el-button size="small" :icon="'FullScreen'" :disabled="!roomTickets?.hasFile" @click="openRoomFull">
                全屏授课
              </el-button>
              <el-button v-if="roomTickets?.hasFile && roomTickets.contentUrl" size="small" :icon="'Download'"
                         tag="a" :href="downloadHref(roomTickets.contentUrl)" target="_blank">下载</el-button>
            </div>

            <div v-loading="roomTbLoading" class="stage-body">
              <!-- 教材播放 -->
              <template v-if="roomStage === 'read'">
                <template v-if="roomTickets?.hasFile">
                  <div class="stage-title">
                    {{ roomTickets.title }}
                    <span class="stage-ext">{{ (roomTickets.ext || '').toUpperCase() }}</span>
                    <el-tag v-if="roomTickets.source === 'material'" size="small" type="warning" effect="plain">
                      回退为来源素材原件
                    </el-tag>
                  </div>
                  <FileViewer :src="roomSrc" :pdf-src="roomPdf" :ext="roomTickets.ext" :name="roomTickets.fileName" />
                </template>
                <div v-else-if="roomTbId" class="stage-empty">
                  <el-empty :description="roomTickets?.reason || '这本教材还没有可播放的原件'" :image-size="80">
                    <el-button size="small" @click="roomStage = 'outline'">查看章节大纲</el-button>
                  </el-empty>
                </div>
                <div v-else class="stage-empty">
                  <el-empty description="请选择一本教材开始播放" :image-size="80" />
                </div>
              </template>

              <!-- 章节大纲 -->
              <div v-else class="stage-outline">
                <div v-if="roomBook" class="so-head">
                  <span class="so-book">{{ roomBook.title }}</span>
                  <span class="so-meta">{{ roomBook.chapterCount }} 章 · {{ roomBook.duration || '—' }} 分钟</span>
                </div>
                <div v-for="(c, i) in roomChapters" :key="c.id" class="so-ch"
                     :class="{ cur: c.id === currentSession.chapterId }">
                  <span class="so-no">{{ String(i + 1).padStart(2, '0') }}</span>
                  <div class="so-txt">
                    <div class="so-title">{{ c.title }}</div>
                    <div class="so-sub">
                      {{ c.duration ? c.duration + ' 分钟' : '时长未设' }}
                      <span v-if="c.id === currentSession.chapterId" class="so-cur">· 本节课章节</span>
                    </div>
                  </div>
                  <el-tag size="small" :type="c.scheduled ? 'success' : 'info'" effect="plain">
                    {{ c.scheduled ? '已排课' : '未排课' }}
                  </el-tag>
                </div>
                <el-empty v-if="!roomChapters.length" description="该教材还没有章节，可到备课中心编排" :image-size="70" />
              </div>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 全屏授课（沉浸播放教材，可投屏） -->
    <el-dialog v-model="roomFull" fullscreen :show-close="false" class="teach-full" destroy-on-close>
      <div class="tf">
        <header class="tf-bar">
          <div class="tf-left">
            <span class="tf-title">{{ roomTickets?.title || '教材播放' }}</span>
            <span v-if="currentSession" class="tf-sess">
              第 {{ currentSession.lessonNo }} 讲 · {{ currentSession.title }}
            </span>
          </div>
          <div class="tf-right">
            <span class="tf-clock">{{ clock }}</span>
            <el-button size="small" :icon="'Download'" tag="a"
                       :href="roomTickets?.contentUrl ? downloadHref(roomTickets.contentUrl) : undefined"
                       target="_blank">下载</el-button>
            <el-button size="small" type="primary" :icon="'Close'" @click="roomFull = false">退出全屏</el-button>
          </div>
        </header>
        <div class="tf-body">
          <FileViewer :src="roomSrc" :pdf-src="roomPdf" :ext="roomTickets?.ext || ''" :name="roomTickets?.fileName" />
        </div>
      </div>
    </el-dialog>

    <!-- ==================== 作业编辑抽屉 ==================== -->
    <el-drawer v-model="hwDlg" size="720px" :title="hwForm.id ? '编辑作业' : '新建课后作业'">
      <el-form label-width="92px" label-position="top">
        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="关联课次">
              <el-select v-model="hwForm.sessionId" clearable placeholder="选择课次" style="width: 100%"
                         @change="onHwSessionChange">
                <el-option v-for="s in sessions" :key="s.id" :value="s.id"
                           :label="`第${s.lessonNo}讲 ${s.title}`" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="作业类型">
              <el-select v-model="hwForm.hwType" style="width: 100%">
                <el-option label="练习题" value="EXERCISE" />
                <el-option label="案例分析" value="CASE" />
                <el-option label="实践任务" value="PRACTICE" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="作业标题" required>
          <el-input v-model="hwForm.title" maxlength="100" show-word-limit placeholder="如：第3章 分步拆解 · 课后作业" />
        </el-form-item>
        <el-form-item label="作业说明">
          <el-input v-model="hwForm.description" type="textarea" :rows="2" maxlength="300" show-word-limit
                    placeholder="给学员的作答要求，如：请结合自己项目作答，写清「问题—依据—做法」" />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="hwForm.deadline" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="默认发布后 7 天" style="width: 100%" />
        </el-form-item>

        <div class="gen-bar">
          <el-button type="primary" plain :icon="'MagicStick'" :loading="generating" @click="doGenerate">
            AI 一键出题（4 道）
          </el-button>
          <span class="gen-tip">按所选课次的章节自动出题，可逐题修改题干与参考要点</span>
        </div>

        <div v-if="hwForm.questions.length" class="q-list">
          <div v-for="(q, i) in hwForm.questions" :key="i" class="q">
            <div class="q-head">
              <span class="q-no">Q{{ q.no }}</span>
              <el-tag size="small" effect="plain">{{ q.type }}</el-tag>
              <span class="q-score">{{ q.fullScore }} 分</span>
            </div>
            <el-input v-model="q.stem" type="textarea" :rows="2" size="small" />
            <div class="q-pts">
              <span class="q-pts-label">参考要点</span>
              <el-tag v-for="(p, pi) in q.refPoints" :key="pi" size="small" closable
                      @close="q.refPoints.splice(pi, 1)">{{ p }}</el-tag>
              <el-input v-model="newPoint[i]" size="small" placeholder="+ 添加要点" class="pt-input"
                        @keyup.enter="addPoint(i)" />
            </div>
          </div>
        </div>
        <el-empty v-else description="点「AI 一键出题」生成题目，或手动填写" :image-size="70" />
      </el-form>
      <template #footer>
        <el-button @click="hwDlg = false">取消</el-button>
        <el-button :loading="hwSaving" @click="doSaveHw(false)">存为草稿</el-button>
        <el-button type="primary" :loading="hwSaving" @click="doSaveHw(true)">发布作业</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
/* 课堂双栏 */
.room { height: 100%; display: flex; flex-direction: column; }
.rm-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.rm-head-right { display: flex; align-items: center; gap: 8px; flex: none; }
.rm-cols { flex: 1; display: flex; gap: 16px; min-height: 0; margin-top: 14px; }
.rm-side { width: 300px; flex: none; display: flex; flex-direction: column; gap: 12px; overflow-y: auto; }
.rm-stage {
  flex: 1; min-width: 0; display: flex; flex-direction: column;
  border: 1px solid #e2e8f0; border-radius: 12px; overflow: hidden; background: #fff;
}
.stage-bar {
  display: flex; align-items: center; gap: 8px; padding: 8px 10px;
  border-bottom: 1px solid #eef2f7; background: #f8fafc; flex-wrap: wrap;
}
.stage-spacer { flex: 1; }
.stage-body { flex: 1; min-height: 0; padding: 10px 12px 12px; overflow-y: auto; display: flex; flex-direction: column; }
.stage-title { font-size: 13px; font-weight: 600; color: #0f172a; margin-bottom: 8px; display: flex; align-items: center; gap: 6px; }
.stage-ext { font-size: 10.5px; font-weight: 700; color: #0d9488; background: #ccfbf1; padding: 1px 5px; border-radius: 4px; }
.stage-empty { flex: 1; display: grid; place-items: center; }
.stage-body :deep(.fv) { min-height: 0; flex: 1; }
.stage-body :deep(.fv-frame) { min-height: calc(100vh - 260px); }
.so-head { display: flex; align-items: baseline; gap: 10px; margin-bottom: 10px; }
.so-book { font-weight: 600; font-size: 14px; }
.so-meta { font-size: 12px; color: #94a3b8; }
.so-ch {
  display: flex; align-items: center; gap: 10px; padding: 9px 10px; border-radius: 9px;
  border: 1px solid #eef2f7; margin-bottom: 7px; background: #fff;
}
.so-ch.cur { border-color: #5eead4; background: #f0fdfa; }
.so-no { font-size: 12px; font-weight: 700; color: #94a3b8; width: 22px; flex: none; }
.so-txt { flex: 1; min-width: 0; }
.so-title { font-size: 13px; font-weight: 600; }
.so-sub { font-size: 11.5px; color: #94a3b8; margin-top: 1px; }
.so-cur { color: #0d9488; font-weight: 600; }

/* 全屏授课 */
.teach-full :deep(.el-dialog__header) { display: none; }
.teach-full :deep(.el-dialog__body) { padding: 0; height: 100vh; }
.teach-full { background: #0b1220; }
.tf { height: 100vh; display: flex; flex-direction: column; background: #0b1220; }
.tf-bar {
  height: 48px; flex: none; display: flex; align-items: center; justify-content: space-between;
  padding: 0 14px; background: #111c2e; color: #e2e8f0; border-bottom: 1px solid #1e293b;
}
.tf-left { display: flex; align-items: center; gap: 12px; min-width: 0; }
.tf-title { font-size: 14px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.tf-sess { font-size: 12px; color: #94a3b8; }
.tf-right { display: flex; align-items: center; gap: 10px; flex: none; }
.tf-clock { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 13px; color: #5eead4; }
.tf-body { flex: 1; min-height: 0; padding: 10px; }
.tf-body :deep(.fv) { height: 100%; }
.tf-body :deep(.fv-frame) { min-height: 0; height: calc(100vh - 78px); }

.cw-panel { margin-top: 14px; border-top: 1px dashed #e2e8f0; padding-top: 10px; }
.cw-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin-top: 8px; }
.cw-card {
  display: flex; align-items: center; gap: 8px; padding: 8px 10px;
  border: 1px solid #e2e8f0; border-radius: 10px; cursor: pointer; position: relative;
  background: #fff; transition: all .15s;
}
.cw-card:hover { border-color: #5eead4; background: #f0fdfa; }
.cw-ico { font-size: 20px; }
.cw-txt { min-width: 0; flex: 1; }
.cw-t { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cw-m { font-size: 11.5px; color: #94a3b8; margin-top: 1px; }
.cw-del { position: absolute; right: 6px; top: 6px; opacity: 0; }
.cw-card:hover .cw-del { opacity: 1; }
.cw-empty { grid-column: 1 / -1; text-align: center; color: #94a3b8; font-size: 12.5px; padding: 14px 0; }

.step-back { display: flex; align-items: center; gap: 8px; margin: 2px 0 6px; }
.step-back-hint { font-size: 12px; color: #94a3b8; }

.ts { padding: 18px 20px 24px; }
.ts-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
.ts-id { display: flex; align-items: center; gap: 14px; min-width: 340px; }
.ts-avatar {
  width: 46px; height: 46px; border-radius: 12px; display: grid; place-items: center;
  background: linear-gradient(135deg, #0d9488, #0f766e); color: #fff; font-size: 20px; font-weight: 800;
}
.ts-title { font-size: 19px; font-weight: 800; color: #0f172a; display: flex; align-items: center; gap: 8px; }
.ts-role { transform: translateY(1px); }
.ts-sub { font-size: 12.5px; color: #94a3b8; margin-top: 4px; }
.ts-who { margin-left: 6px; font-size: 12px; color: #64748b; display: flex; align-items: center; gap: 4px; }

.kpis { display: grid; grid-template-columns: repeat(4, minmax(120px, 1fr)); gap: 12px; flex: 1; min-width: 460px; }
.kpi {
  background: #f8fafc; border: 1px solid #eef2f7; border-radius: 12px; padding: 11px 14px;
  border-left: 3px solid #0d9488;
}
.kpi.warm { border-left-color: #f59e0b; }
.kpi.warn { border-left-color: #ef4444; }
.kpi.cool { border-left-color: #6366f1; }
.k-label { font-size: 12px; color: #94a3b8; }
.k-val { font-size: 24px; font-weight: 800; color: #0f172a; line-height: 1.25; }
.k-val span { font-size: 12px; font-weight: 500; color: #94a3b8; margin-left: 3px; }
.k-hint { font-size: 11.5px; color: #b6c2d1; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }

.ts-steps { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin: 18px 0 14px; }
.step {
  display: flex; align-items: center; gap: 10px; padding: 11px 14px; cursor: pointer;
  background: #fff; border: 1px solid #eef2f7; border-radius: 12px; text-align: left; transition: all .18s;
}
.step:hover { border-color: #99f6e4; }
.step.on { background: linear-gradient(135deg, #f0fdfa, #ecfeff); border-color: #5eead4; box-shadow: 0 4px 14px -8px #14b8a6; }
.s-no { font-size: 15px; font-weight: 800; color: #cbd5e1; }
.step.on .s-no { color: #0d9488; }
.s-body { display: flex; flex-direction: column; min-width: 0; }
.s-label { font-size: 13.5px; font-weight: 700; color: #1e293b; }
.s-desc { font-size: 11.5px; color: #94a3b8; }
.s-arrow { margin-left: auto; color: #0d9488; font-size: 13px; }

.panel { min-height: 380px; }
.cols { display: grid; grid-template-columns: 340px minmax(0, 1fr); gap: 14px; }
.col { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 12px 14px; }
.col-head {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  font-size: 13px; font-weight: 700; color: #1e293b; margin-bottom: 10px;
}
.wide-head { padding: 0 2px; }
.head-ops { display: flex; align-items: center; gap: 8px; }
.picked { font-size: 12px; color: #0d9488; font-weight: 600; }

.book-list { display: flex; flex-direction: column; gap: 8px; max-height: 62vh; overflow: auto; }
.book {
  border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; cursor: pointer; transition: all .16s;
}
.book:hover { border-color: #99f6e4; background: #f8fffe; }
.book.on { border-color: #5eead4; background: #f0fdfa; }
.b-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
.b-title { font-size: 13px; font-weight: 700; color: #1e293b; line-height: 1.5; }
.b-meta { font-size: 11.5px; color: #94a3b8; margin-top: 6px; display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.dim { transform: scale(.92); transform-origin: left center; }
.b-progress { display: flex; align-items: center; gap: 8px; margin-top: 8px; }
.bp-bar { flex: 1; height: 5px; background: #eef2f7; border-radius: 3px; overflow: hidden; }
.bp-bar i { display: block; height: 100%; background: linear-gradient(90deg, #14b8a6, #0d9488); border-radius: 3px; }
.b-progress span { font-size: 11px; color: #94a3b8; white-space: nowrap; }

.ch-table :deep(.el-table__cell) { padding: 8px 0; }
.ch-title { font-size: 13px; font-weight: 600; color: #1e293b; }
.ch-sub { font-size: 11.5px; color: #94a3b8; margin-top: 2px; }
.muted { color: #b6c2d1; font-size: 12px; }
.has-hw { color: #0d9488; font-weight: 600; font-size: 12.5px; }
.prep-tip {
  margin-top: 12px; font-size: 12px; color: #94a3b8; display: flex; align-items: center; gap: 6px;
  background: #f8fafc; border-radius: 8px; padding: 8px 12px;
}

.sess-list { display: flex; flex-direction: column; gap: 10px; }
.sess {
  display: flex; align-items: center; gap: 16px; padding: 12px 16px; background: #fff;
  border: 1px solid #eef2f7; border-radius: 12px; border-left: 3px solid #14b8a6;
}
.sess.finished { border-left-color: #cbd5e1; background: #fcfdfe; }
.sess.ongoing { border-left-color: #f59e0b; background: #fffdf7; }
.ss-time { flex: none; width: 96px; }
.ss-day { font-size: 15px; font-weight: 800; color: #0f172a; }
.ss-week { font-size: 11.5px; color: #94a3b8; margin-top: 2px; }
.ss-main { flex: 1; min-width: 0; }
.ss-title { font-size: 14px; font-weight: 700; color: #1e293b; display: flex; align-items: center; gap: 8px; }
.ss-no {
  font-size: 11px; font-weight: 700; color: #0d9488; background: #ccfbf1;
  border-radius: 5px; padding: 2px 7px; flex: none;
}
.ss-meta { font-size: 12px; color: #94a3b8; margin-top: 5px; display: flex; gap: 4px; flex-wrap: wrap; }
.ss-tags { display: flex; gap: 6px; flex: none; }
.ss-ops { display: flex; gap: 8px; flex: none; }

.hw-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 12px; }
.hw-card { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 13px 15px; }
.hw-top { display: flex; align-items: center; gap: 8px; }
.hw-title { font-size: 13.5px; font-weight: 700; color: #1e293b; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.hw-more { cursor: pointer; color: #cbd5e1; }
.hw-more:hover { color: #0d9488; }
.hw-meta { font-size: 11.5px; color: #94a3b8; margin-top: 7px; display: flex; gap: 4px; flex-wrap: wrap; }
.hw-stat { display: flex; gap: 20px; margin: 12px 0; padding: 10px 0; border-top: 1px dashed #f1f5f9; border-bottom: 1px dashed #f1f5f9; }
.hs-item { display: flex; flex-direction: column; }
.hs-item b { font-size: 18px; font-weight: 800; color: #0f172a; line-height: 1.2; }
.hs-item span { font-size: 11px; color: #94a3b8; }
.hs-item.warn b { color: #ef4444; }
.hw-ops { display: flex; gap: 8px; }

.grade-panel .gh-left { display: flex; align-items: center; gap: 10px; }
.grade-body { display: grid; grid-template-columns: 280px minmax(0, 1fr); gap: 14px; }
.sub-list { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 8px; max-height: 68vh; overflow: auto; }
.sub { display: flex; align-items: center; gap: 9px; padding: 9px 10px; border-radius: 9px; cursor: pointer; }
.sub:hover { background: #f8fafc; }
.sub.on { background: #f0fdfa; box-shadow: inset 2px 0 0 #0d9488; }
.sub-av {
  width: 30px; height: 30px; border-radius: 50%; display: grid; place-items: center; flex: none;
  background: #e0f2fe; color: #0369a1; font-size: 13px; font-weight: 700;
}
.sub-main { flex: 1; min-width: 0; }
.sub-name { font-size: 13px; font-weight: 600; color: #1e293b; }
.sub-time { font-size: 11px; color: #b6c2d1; margin-top: 2px; }
.sub-score { font-size: 16px; font-weight: 800; color: #0f172a; display: flex; flex-direction: column; align-items: flex-end; }
.sub-score span { font-size: 10px; font-weight: 500; color: #f59e0b; }
.sub-score.reviewed { color: #16a34a; }
.sub-score.ai_graded { color: var(--c-primary); }

.grade-detail { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 16px 18px; max-height: 68vh; overflow: auto; }
.gd-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.gd-name { font-size: 15px; font-weight: 800; color: #0f172a; }
.gd-meta { font-size: 11.5px; color: #94a3b8; margin-top: 3px; display: flex; align-items: center; }

.score-card {
  display: flex; align-items: center; gap: 18px; margin: 14px 0;
  background: linear-gradient(135deg, #f0fdfa, #f8fafc); border-radius: 12px; padding: 14px 18px;
  border: 1px solid #ccfbf1;
}
.score-card.weak { background: linear-gradient(135deg, #fef2f2, #fdf8f8); border-color: #fee2e2; }
.score-card.good { background: linear-gradient(135deg, #eff6ff, #f8fafc); border-color: #dbeafe; }
.sc-ring {
  width: 82px; height: 82px; border-radius: 50%; flex: none; display: flex; flex-direction: column;
  align-items: center; justify-content: center; background: #fff; border: 5px solid #14b8a6;
}
.score-card.weak .sc-ring { border-color: #ef4444; }
.score-card.good .sc-ring { border-color: var(--c-ok); }
.sc-num { font-size: 26px; font-weight: 800; color: #0f172a; line-height: 1; }
.sc-total { font-size: 10px; color: #94a3b8; }
.sc-main { min-width: 0; }
.sc-level { font-size: 15px; font-weight: 800; color: #0f172a; }
.sc-words { font-size: 11.5px; font-weight: 500; color: #94a3b8; margin-left: 8px; }
.sc-sum { font-size: 12.5px; color: #334155; margin-top: 6px; line-height: 1.7; }
.sc-weak { font-size: 12px; color: #b45309; margin-top: 3px; }

.item-list { display: flex; flex-direction: column; gap: 10px; }
.item { border: 1px solid #eef2f7; border-radius: 10px; padding: 12px 14px; }
.it-head { display: flex; align-items: center; gap: 8px; }
.it-no { font-size: 12px; font-weight: 800; color: #0d9488; }
.it-type { font-size: 11.5px; color: #64748b; background: #f1f5f9; border-radius: 5px; padding: 1px 7px; }
.it-score { margin-left: auto; font-size: 16px; font-weight: 800; color: #0f172a; }
.it-score em { font-size: 11px; font-weight: 500; color: #94a3b8; font-style: normal; }
.it-stem { font-size: 12.5px; color: #334155; line-height: 1.75; margin-top: 6px; }
.it-pts { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.it-comment { font-size: 12px; color: #475569; margin-top: 8px; line-height: 1.75; }
.it-advice {
  font-size: 12px; color: #0d9488; margin-top: 6px; display: flex; align-items: flex-start; gap: 5px;
  background: #f0fdfa; border-radius: 7px; padding: 7px 10px; line-height: 1.7;
}

.gd-comment { margin-top: 14px; background: #f8fafc; border-radius: 10px; padding: 12px 14px; }
.gc-label { font-size: 12px; font-weight: 700; color: #c2410c; margin-bottom: 6px; }
.gc-text {
  margin: 0; white-space: pre-wrap; font-family: inherit; font-size: 12.5px;
  color: #334155; line-height: 1.9;
}
.review { margin-top: 14px; border-top: 1px dashed #eef2f7; padding-top: 12px; }
.rv-label { font-size: 12px; font-weight: 700; color: #1e293b; margin-bottom: 8px; }
.rv-row { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; flex-wrap: wrap; }
.rv-name { font-size: 12.5px; color: #64748b; }
.rv-hint { font-size: 11.5px; color: #b6c2d1; }

.gd-empty { text-align: center; padding: 48px 20px; }
.ge-ico { font-size: 34px; color: #99f6e4; }
.ge-title { font-size: 14px; font-weight: 700; color: #334155; margin-top: 10px; }
.ge-desc { font-size: 12.5px; color: #94a3b8; margin-top: 6px; }

.picked-list { display: flex; flex-wrap: wrap; gap: 6px; }
.ml { margin-left: 8px; font-size: 12px; color: #94a3b8; }
.gen-bar { display: flex; align-items: center; gap: 10px; margin: 4px 0 12px; }
.gen-tip { font-size: 11.5px; color: #94a3b8; }
.q-list { display: flex; flex-direction: column; gap: 10px; }
.q { border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; }
.q-head { display: flex; align-items: center; gap: 8px; margin-bottom: 8px; }
.q-no { font-size: 12px; font-weight: 800; color: #0d9488; }
.q-score { margin-left: auto; font-size: 11.5px; color: #94a3b8; }
.q-pts { display: flex; align-items: center; gap: 6px; margin-top: 8px; flex-wrap: wrap; }
.q-pts-label { font-size: 11.5px; color: #94a3b8; }
.pt-input { width: 110px; }

.room { padding: 4px 6px; }
.rm-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.rm-title { font-size: 17px; font-weight: 800; color: #0f172a; }
.rm-meta { font-size: 12px; color: #94a3b8; margin-top: 5px; }
.clock {
  margin: 16px 0; border-radius: 14px; padding: 20px; text-align: center;
  background: linear-gradient(135deg, #f8fafc, #f1f5f9); border: 1px solid #eef2f7;
}
.clock.running { background: linear-gradient(135deg, #f0fdfa, #ecfeff); border-color: #99f6e4; }
.clk-label { font-size: 12px; color: #94a3b8; }
.clk-num { font-size: 40px; font-weight: 800; color: #0f172a; letter-spacing: 2px; font-variant-numeric: tabular-nums; margin: 6px 0; }
.clock.running .clk-num { color: #0d9488; }
.clk-hint { font-size: 11.5px; color: #b6c2d1; }
.rm-block { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; padding: 14px 16px; }
.rb-label { font-size: 12px; font-weight: 700; color: #c2410c; margin-bottom: 8px; }
.rb-chapter { font-size: 13.5px; font-weight: 700; color: #1e293b; }
.rb-tip { font-size: 12px; color: #94a3b8; margin-top: 6px; line-height: 1.8; }
.rm-actions { display: flex; gap: 10px; margin-top: 16px; flex-wrap: wrap; }

@media (max-width: 1280px) {
  .cols { grid-template-columns: 1fr; }
  .grade-body { grid-template-columns: 1fr; }
  .kpis { grid-template-columns: repeat(2, 1fr); }
  .ts-steps { grid-template-columns: repeat(2, 1fr); }
}
</style>
