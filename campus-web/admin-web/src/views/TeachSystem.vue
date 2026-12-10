<script setup lang="ts">
/**
 * 授课系统（讲师 / 教练）：教学班 → 排课 → 开课 → 结课复盘。
 * 备课中心产出教材，授课系统把教材讲出去；课上录制的视频可在「录课系统」归档为素材，形成闭环。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  listClasses, listSessions, createClass, updateClass, deleteClass,
  createSession, updateSession, finishSession, deleteSession,
  teachOverview, type TeachClass, type TeachSession
} from '@/api/teach'
import { pageTextbooks } from '@/api/textbook'
import { myVideos, type MyVideo } from '@/api/record'

const router = useRouter()

const tab = ref<'calendar' | 'classes'>('calendar')
const loading = ref(false)
const classes = ref<TeachClass[]>([])
const sessions = ref<TeachSession[]>([])
const classFilter = ref<number | undefined>(undefined)
const statusFilter = ref<string | undefined>(undefined)
const classStatus = ref<string | undefined>(undefined)
const ov = ref<{ totalSessions: number; finishedSessions: number; upcomingSessions: number; finishedMinutes: number; classCount: number; studentCount: number }>()

const textbooks = ref<{ id: number; title: string }[]>([])
const videos = ref<MyVideo[]>([])

const MODE_LABELS: Record<string, string> = { LIVE: '直播', FACE: '面授', RECORDED: '录播' }
const SESSION_STATUS: Record<string, { label: string; type: 'primary' | 'success' | 'info' | 'warning' | 'danger' }> = {
  SCHEDULED: { label: '待上课', type: 'primary' },
  ONGOING: { label: '进行中', type: 'warning' },
  FINISHED: { label: '已结课', type: 'success' },
  CANCELED: { label: '已取消', type: 'info' }
}
const CLASS_STATUS: Record<string, { label: string; type: 'primary' | 'success' | 'info' }> = {
  PLANNING: { label: '筹备中', type: 'info' },
  ONGOING: { label: '进行中', type: 'primary' },
  FINISHED: { label: '已结课', type: 'success' }
}

async function loadOverview() {
  ov.value = await teachOverview()
}

async function loadClasses() {
  const d = await listClasses({ mine: false, status: classStatus.value })
  classes.value = d.records
}

async function loadSessions() {
  loading.value = true
  try {
    sessions.value = await listSessions({ classId: classFilter.value, status: statusFilter.value })
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [tb, vd] = await Promise.all([
    pageTextbooks({ page: 1, size: 100 }).catch(() => ({ records: [] as { id: number; title: string }[] })),
    myVideos().catch(() => [])
  ])
  textbooks.value = (tb.records || []).map((t: { id: number; title: string }) => ({ id: t.id, title: t.title }))
  videos.value = vd
}

async function refreshAll() {
  await Promise.all([loadOverview(), loadClasses(), loadSessions()])
}

// ---------------- 建班 ----------------
const classVisible = ref(false)
const classEditing = ref<TeachClass | null>(null)
const classFormRef = ref<FormInstance>()
const classSaving = ref(false)
const classForm = reactive({
  name: '', textbookId: undefined as number | undefined,
  startDate: '', endDate: '', capacity: 50, description: '', status: 'PLANNING'
})
const classRules: FormRules = { name: [{ required: true, message: '请输入班级名称', trigger: 'blur' }] }

function openClassCreate() {
  classEditing.value = null
  Object.assign(classForm, {
    name: '', textbookId: undefined, startDate: '', endDate: '',
    capacity: 50, description: '', status: 'PLANNING'
  })
  classVisible.value = true
}

function openClassEdit(c: TeachClass) {
  classEditing.value = c
  Object.assign(classForm, {
    name: c.name, textbookId: c.textbookId ?? undefined,
    startDate: c.startDate || '', endDate: c.endDate || '',
    capacity: c.capacity, description: c.description || '', status: c.status
  })
  classVisible.value = true
}

async function saveClass() {
  if (!classFormRef.value) return
  await classFormRef.value.validate(async (valid) => {
    if (!valid) return
    classSaving.value = true
    try {
      if (classEditing.value) {
        await updateClass(classEditing.value.id, { ...classForm })
        ElMessage.success('班级已更新')
      } else {
        await createClass({ ...classForm })
        ElMessage.success('班级已创建，接下来排课')
      }
      classVisible.value = false
      await refreshAll()
    } finally {
      classSaving.value = false
    }
  })
}

async function removeClass(c: TeachClass) {
  await ElMessageBox.confirm(`确认删除班级「${c.name}」？`, '提示', { type: 'warning' })
  await deleteClass(c.id)
  ElMessage.success('已删除')
  await refreshAll()
}

// ---------------- 排课 ----------------
const sessionVisible = ref(false)
const sessionSaving = ref(false)
const sessionFormRef = ref<FormInstance>()
const sessionForm = reactive({
  classId: undefined as number | undefined,
  title: '',
  mode: 'LIVE',
  room: '',
  liveUrl: '',
  startTime: '',
  duration: 90,
  homework: ''
})
const sessionRules: FormRules = {
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }],
  title: [{ required: true, message: '请输入课题', trigger: 'blur' }],
  startTime: [{ required: true, message: '请选择上课时间', trigger: 'change' }]
}

function openSessionCreate(classId?: number) {
  Object.assign(sessionForm, {
    classId: classId ?? classFilter.value,
    title: '', mode: 'LIVE', room: '', liveUrl: '',
    startTime: '', duration: 90, homework: ''
  })
  sessionVisible.value = true
}

async function saveSession() {
  if (!sessionFormRef.value) return
  await sessionFormRef.value.validate(async (valid) => {
    if (!valid) return
    sessionSaving.value = true
    try {
      await createSession({ ...sessionForm, startTime: sessionForm.startTime.replace(' ', 'T') })
      ElMessage.success('排课成功')
      sessionVisible.value = false
      await refreshAll()
    } finally {
      sessionSaving.value = false
    }
  })
}

// ---------------- 开课 / 结课 ----------------
async function startSession(s: TeachSession) {
  await updateSession(s.id, { action: 'start' })
  ElMessage.success(`「${s.title}」已开课`)
  await refreshAll()
}

const finishVisible = ref(false)
const finishing = ref<TeachSession | null>(null)
const finishForm = reactive({
  attendCount: 0, avgScore: 4.5, summary: '', videoId: undefined as number | undefined, replayUrl: ''
})

function openFinish(s: TeachSession) {
  finishing.value = s
  const c = classes.value.find((x) => x.id === s.classId)
  Object.assign(finishForm, {
    attendCount: c?.studentCount || 0,
    avgScore: 4.5,
    summary: '',
    videoId: s.videoId ?? undefined,
    replayUrl: s.replayUrl || ''
  })
  finishVisible.value = true
}

async function doFinish() {
  if (!finishing.value) return
  const v = videos.value.find((x) => x.id === finishForm.videoId)
  await finishSession(finishing.value.id, {
    attendCount: finishForm.attendCount,
    avgScore: finishForm.avgScore,
    summary: finishForm.summary,
    videoId: finishForm.videoId,
    replayUrl: finishForm.replayUrl || v?.playUrl || ''
  })
  ElMessage.success('已结课，课堂记录已留痕')
  finishVisible.value = false
  await refreshAll()
}

async function removeSession(s: TeachSession) {
  await ElMessageBox.confirm(`确认删除「${s.title}」这节课？`, '提示', { type: 'warning' })
  await deleteSession(s.id)
  ElMessage.success('已删除')
  await refreshAll()
}

// ---------------- 日历（按日期分组） ----------------
const grouped = computed(() => {
  const map = new Map<string, TeachSession[]>()
  for (const s of sessions.value) {
    const d = (s.startTime || '').slice(0, 10)
    if (!map.has(d)) map.set(d, [])
    map.get(d)!.push(s)
  }
  return [...map.entries()].sort((a, b) => a[0].localeCompare(b[0]))
})

function fmtTime(s: string) {
  return (s || '').replace('T', ' ').slice(11, 16)
}
function fmtDate(s: string) {
  const d = (s || '').slice(0, 10)
  const week = ['日', '一', '二', '三', '四', '五', '六'][new Date(d).getDay()]
  return `${d} 周${week}`
}

const isUpcoming = (s: TeachSession) => s.status === 'SCHEDULED' && new Date(s.startTime) >= new Date()

onMounted(async () => {
  await refreshAll()
  await loadOptions()
})
</script>

<template>
  <div class="teach">
    <!-- 概览条 -->
    <div class="banner">
      <PageBack on-banner />
      <div class="b-left">
        <div class="b-title">授课系统</div>
        <div class="b-desc">建班排课 → 直播/面授开课 → 结课复盘；课堂录制可一键转去录课系统归档为素材</div>
      </div>
      <div class="b-kpis">
        <div class="kpi"><b>{{ ov?.classCount ?? 0 }}</b><span>在带班级</span></div>
        <div class="kpi"><b>{{ ov?.totalSessions ?? 0 }}</b><span>总课时</span></div>
        <div class="kpi"><b>{{ ov?.upcomingSessions ?? 0 }}</b><span>待上课程</span></div>
        <div class="kpi"><b>{{ ov?.finishedSessions ?? 0 }}</b><span>已结课</span></div>
        <div class="kpi"><b>{{ ov?.studentCount ?? 0 }}</b><span>覆盖学员</span></div>
      </div>
    </div>

    <div class="head-actions">
      <el-radio-group v-model="tab" size="default">
        <el-radio-button value="calendar">排课表</el-radio-button>
        <el-radio-button value="classes">教学班</el-radio-button>
      </el-radio-group>
      <div class="spacer" />
      <el-button :icon="'VideoCamera'" @click="router.push('/record')">去录课系统</el-button>
      <el-button :icon="'Plus'" @click="openClassCreate">新建班级</el-button>
      <el-button type="primary" :icon="'Calendar'" @click="openSessionCreate()">排一节课</el-button>
    </div>

    <!-- 排课表 -->
    <el-card v-if="tab === 'calendar'" shadow="never" class="panel">
      <template #header>
        <div class="panel-head">
          <span class="pt">排课表</span>
          <div class="filters">
            <el-select v-model="classFilter" placeholder="全部班级" clearable size="small" style="width: 200px"
                       @change="loadSessions">
              <el-option v-for="c in classes" :key="c.id" :value="c.id" :label="c.name" />
            </el-select>
            <el-select v-model="statusFilter" placeholder="全部状态" clearable size="small" style="width: 130px"
                       @change="loadSessions">
              <el-option label="待上课" value="SCHEDULED" />
              <el-option label="进行中" value="ONGOING" />
              <el-option label="已结课" value="FINISHED" />
              <el-option label="已取消" value="CANCELED" />
            </el-select>
            <el-button size="small" @click="loadSessions">刷新</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" class="timeline">
        <div v-for="[date, list] in grouped" :key="date" class="day-group">
          <div class="day-head">
            <span class="day">{{ fmtDate(date) }}</span>
            <span class="day-count">{{ list.length }} 节课</span>
          </div>
          <div v-for="s in list" :key="s.id" class="lesson" :class="s.status.toLowerCase()">
            <div class="lesson-time">
              <div class="t">{{ fmtTime(s.startTime) }}</div>
              <div class="d">{{ s.duration }} 分钟</div>
            </div>
            <div class="lesson-main">
              <div class="l-title">
                <span class="lesson-no">第{{ s.lessonNo }}讲</span>
                {{ s.title }}
                <el-tag size="small" :type="SESSION_STATUS[s.status]?.type">
                  {{ SESSION_STATUS[s.status]?.label }}
                </el-tag>
              </div>
              <div class="l-meta">
                <el-tag size="small" effect="plain" type="info">{{ MODE_LABELS[s.mode] }}</el-tag>
                <span>{{ s.className }}</span>
                <span v-if="s.room">· {{ s.room }}</span>
                <span v-if="s.textbookTitle">· 教材：{{ s.textbookTitle }}</span>
                <span v-if="s.chapterTitle">· {{ s.chapterTitle }}</span>
                <span v-if="s.videoStatus" class="video-dot">· 录像 {{ s.videoStatus }}</span>
              </div>
            </div>
            <div class="lesson-actions">
              <el-button v-if="s.status === 'SCHEDULED' && isUpcoming(s)" size="small" type="primary" plain
                         @click="startSession(s)">开始上课</el-button>
              <el-button v-if="s.status === 'ONGOING'" size="small" type="success" @click="openFinish(s)">
                结课
              </el-button>
              <el-button v-if="s.status === 'FINISHED'" size="small" type="success" plain @click="openFinish(s)">
                课堂记录
              </el-button>
              <el-button v-if="s.status !== 'FINISHED'" size="small" link @click="router.push('/record')">
                录制
              </el-button>
              <el-button v-if="s.status === 'SCHEDULED'" size="small" link type="danger" @click="removeSession(s)">
                删除
              </el-button>
            </div>
          </div>
        </div>
        <el-empty v-if="!loading && sessions.length === 0" description="还没有排课，点右上角「排一节课」开始" />
      </div>
    </el-card>

    <!-- 教学班 -->
    <div v-else class="class-grid">
      <div v-for="c in classes" :key="c.id" class="class-card">
        <div class="cc-head">
          <div class="cc-badge">{{ c.name.slice(0, 1) }}</div>
          <div class="cc-title">
            <div class="cc-name">{{ c.name }}</div>
            <div class="cc-code">{{ c.classCode }}</div>
          </div>
          <el-tag size="small" :type="CLASS_STATUS[c.status]?.type">{{ CLASS_STATUS[c.status]?.label }}</el-tag>
        </div>
        <div class="cc-meta">
          <div>主讲：{{ c.teacherName || '-' }}</div>
          <div v-if="c.textbookTitle">主教材：{{ c.textbookTitle }}</div>
          <div v-if="c.startDate">周期：{{ c.startDate }} ~ {{ c.endDate || '待定' }}</div>
        </div>
        <div class="cc-progress">
          <div class="prog-label">
            <span>排课进度</span>
            <span>{{ c.finishedCount }}/{{ c.sessionCount }} 已结课</span>
          </div>
          <el-progress :percentage="c.sessionCount ? Math.round((c.finishedCount / c.sessionCount) * 100) : 0"
                       :stroke-width="6" :show-text="false" />
        </div>
        <div class="cc-foot">
          <span class="stu">{{ c.studentCount }}/{{ c.capacity }} 人</span>
          <div class="ops">
            <el-button link size="small" type="primary" @click="openSessionCreate(c.id)">排课</el-button>
            <el-button link size="small" @click="classFilter = c.id; tab = 'calendar'; loadSessions()">课表</el-button>
            <el-button link size="small" @click="openClassEdit(c)">编辑</el-button>
            <el-button link size="small" type="danger" @click="removeClass(c)">删除</el-button>
          </div>
        </div>
      </div>
      <div class="class-card add" @click="openClassCreate">
        <el-icon :size="26"><Plus /></el-icon>
        <div>新建教学班</div>
      </div>
      <el-empty v-if="classes.length === 0" description="还没有教学班" style="grid-column: 1/-1" />
    </div>

    <!-- 新建/编辑班级 -->
    <el-dialog v-model="classVisible" :title="classEditing ? '编辑教学班' : '新建教学班'" width="560px">
      <el-form ref="classFormRef" :model="classForm" :rules="classRules" label-width="88px">
        <el-form-item label="班级名称" prop="name">
          <el-input v-model="classForm.name" maxlength="80" placeholder="如：2026 春季创业训练营 A 班" />
        </el-form-item>
        <el-form-item label="主教材">
          <el-select v-model="classForm.textbookId" clearable filterable placeholder="选择备课产出教材" style="width:100%">
            <el-option v-for="t in textbooks" :key="t.id" :value="t.id" :label="t.title" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="开班日期">
              <el-date-picker v-model="classForm.startDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结班日期">
              <el-date-picker v-model="classForm.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="计划人数">
              <el-input-number v-model="classForm.capacity" :min="1" :max="500" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item v-if="classEditing" label="班级状态">
              <el-select v-model="classForm.status" style="width:100%">
                <el-option label="筹备中" value="PLANNING" />
                <el-option label="进行中" value="ONGOING" />
                <el-option label="已结课" value="FINISHED" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="班级说明">
          <el-input v-model="classForm.description" type="textarea" :rows="2" maxlength="300" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="classVisible = false">取消</el-button>
        <el-button type="primary" :loading="classSaving" @click="saveClass">保存</el-button>
      </template>
    </el-dialog>

    <!-- 排课 -->
    <el-dialog v-model="sessionVisible" title="排一节课" width="540px">
      <el-form ref="sessionFormRef" :model="sessionForm" :rules="sessionRules" label-width="88px">
        <el-form-item label="所属班级" prop="classId">
          <el-select v-model="sessionForm.classId" placeholder="选择班级" style="width:100%">
            <el-option v-for="c in classes" :key="c.id" :value="c.id" :label="`${c.name}（${c.classCode}）`" />
          </el-select>
        </el-form-item>
        <el-form-item label="本讲课题" prop="title">
          <el-input v-model="sessionForm.title" maxlength="100" placeholder="如：商业模式画布实战（第一讲）" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="授课形式">
              <el-select v-model="sessionForm.mode" style="width:100%">
                <el-option label="直播" value="LIVE" />
                <el-option label="面授" value="FACE" />
                <el-option label="录播课" value="RECORDED" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="时长(分)">
              <el-input-number v-model="sessionForm.duration" :min="15" :max="480" :step="15" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="上课时间" prop="startTime">
          <el-date-picker v-model="sessionForm.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm"
                          format="YYYY-MM-DD HH:mm" placeholder="选择日期时间" style="width:100%" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="教室/直播间">
              <el-input v-model="sessionForm.room" placeholder="如 301 教室 / 直播间 A" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="直播链接">
              <el-input v-model="sessionForm.liveUrl" placeholder="选填" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="课后作业">
          <el-input v-model="sessionForm.homework" type="textarea" :rows="2" maxlength="300" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sessionVisible = false">取消</el-button>
        <el-button type="primary" :loading="sessionSaving" @click="saveSession">确认排课</el-button>
      </template>
    </el-dialog>

    <!-- 结课 / 课堂记录 -->
    <el-dialog v-model="finishVisible" :title="finishing?.status === 'FINISHED' ? '课堂记录' : '结课复盘'" width="520px">
      <el-descriptions v-if="finishing" :column="2" border size="small" style="margin-bottom:16px">
        <el-descriptions-item label="课题">{{ finishing.title }}</el-descriptions-item>
        <el-descriptions-item label="班级">{{ finishing.className }}</el-descriptions-item>
        <el-descriptions-item label="时间">{{ (finishing.startTime || '').replace('T', ' ') }}</el-descriptions-item>
        <el-descriptions-item label="形式">{{ MODE_LABELS[finishing.mode] }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="92px" :disabled="finishing?.status === 'FINISHED'">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="实到人数">
              <el-input-number v-model="finishForm.attendCount" :min="0" :max="500" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="课堂评分">
              <el-rate v-model="finishForm.avgScore" :max="5" show-score allow-half />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="关联录像">
          <el-select v-model="finishForm.videoId" clearable filterable placeholder="从我的录课产物中选择" style="width:100%">
            <el-option v-for="v in videos" :key="v.id" :value="v.id"
                       :label="`${v.title}（${v.auditStatus}）`" />
          </el-select>
        </el-form-item>
        <el-form-item label="回放地址">
          <el-input v-model="finishForm.replayUrl" placeholder="可留空，自动取录像播放地址" />
        </el-form-item>
        <el-form-item label="课堂小结">
          <el-input v-model="finishForm.summary" type="textarea" :rows="3" maxlength="1000" show-word-limit
                    placeholder="本节重点、学员反应、下节衔接、待改进点" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="finishVisible = false">关闭</el-button>
        <el-button v-if="finishing?.status !== 'FINISHED'" type="primary" @click="doFinish">
          确认结课
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.teach { display: flex; flex-direction: column; gap: 16px; }
.banner {
  background: linear-gradient(120deg, #3730a3, var(--c-primary) 55%, var(--c-accent));
  color: #fff; border-radius: 12px; padding: 18px 22px;
  display: flex; align-items: center; justify-content: space-between; gap: 20px; flex-wrap: wrap;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 13px; opacity: .93; margin-top: 4px; max-width: 560px; line-height: 1.6; }
.b-kpis { display: flex; gap: 22px; }
.kpi { text-align: center; }
.kpi b { display: block; font-size: 22px; line-height: 1.2; }
.kpi span { font-size: 12px; opacity: .85; }

.head-actions { display: flex; gap: 10px; align-items: center; }
.spacer { flex: 1; }

.panel { border-radius: 12px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; }
.pt { font-weight: 700; color: #1e293b; }
.filters { display: flex; gap: 10px; align-items: center; }

.timeline { display: flex; flex-direction: column; gap: 18px; }
.day-group { display: flex; flex-direction: column; gap: 10px; }
.day-head { display: flex; align-items: baseline; gap: 10px; }
.day { font-weight: 700; font-size: 14px; color: #1e293b; }
.day-count { font-size: 12px; color: #94a3b8; }
.lesson {
  display: flex; align-items: center; gap: 16px; border: 1px solid #eef2f7; border-left: 4px solid var(--c-primary);
  border-radius: 10px; padding: 12px 16px; transition: all .15s;
}
.lesson:hover { box-shadow: 0 6px 18px rgba(79, 70, 229, .1); }
.lesson.finished { border-left-color: #16a34a; background: #f8fafb; }
.lesson.ongoing { border-left-color: #f59e0b; background: #fffbeb; }
.lesson.canceled { border-left-color: #cbd5e1; opacity: .7; }
.lesson-time { width: 84px; flex: none; text-align: center; }
.lesson-time .t { font-size: 16px; font-weight: 700; color: #1e293b; }
.lesson-time .d { font-size: 12px; color: #94a3b8; }
.lesson-main { flex: 1; min-width: 0; }
.l-title { font-size: 14px; font-weight: 600; color: #1e293b; display: flex; align-items: center; gap: 8px; }
.lesson-no {
  font-size: 11px; font-weight: 500; color: var(--c-primary); background: #eff6ff;
  padding: 1px 6px; border-radius: 4px;
}
.l-meta { font-size: 12px; color: #64748b; margin-top: 5px; display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
.video-dot { color: #0d9488; }
.lesson-actions { display: flex; gap: 6px; flex: none; }

.class-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(330px, 1fr)); gap: 16px; }
.class-card {
  border: 1px solid #eef2f7; border-radius: 12px; padding: 16px; background: #fff;
  display: flex; flex-direction: column; gap: 10px;
}
.class-card.add {
  align-items: center; justify-content: center; gap: 8px; color: #94a3b8;
  border-style: dashed; cursor: pointer; min-height: 210px; font-size: 13px;
}
.class-card.add:hover { border-color: var(--c-primary); color: var(--c-primary); }
.cc-head { display: flex; align-items: center; gap: 10px; }
.cc-badge {
  width: 36px; height: 36px; border-radius: 10px; background: #eff6ff; color: var(--c-primary);
  display: grid; place-items: center; font-weight: 700; flex: none;
}
.cc-title { flex: 1; min-width: 0; }
.cc-name { font-weight: 600; font-size: 14px; color: #1e293b; }
.cc-code { font-size: 11px; color: #94a3b8; font-family: ui-monospace, Menlo, monospace; }
.cc-meta { font-size: 12px; color: #64748b; line-height: 1.8; }
.cc-progress { font-size: 12px; color: #64748b; }
.prog-label { display: flex; justify-content: space-between; margin-bottom: 4px; }
.cc-foot { display: flex; align-items: center; justify-content: space-between; }
.stu { font-size: 12px; color: var(--c-primary); font-weight: 600; }
.ops { display: flex; gap: 4px; }
</style>
