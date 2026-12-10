<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bookDetail, finishChapter, heartbeat, examQuestions, submitExam,
  type BookDetail, type ChapterRow
} from '@/api/learn'
import { textbookTickets, type TextbookTickets } from '@/api/media'
import {
  myNotes, saveNote, deleteNote, myFavorites, toggleFavorite, type NoteRow
} from '@/api/learnCenter'
import FileViewer from '@/components/learn/FileViewer.vue'
import { ATTR_LABELS, DIFFICULTY_LABELS, formatMinutes } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const bookId = computed(() => Number(route.params.id))

const loading = ref(true)
const book = ref<BookDetail | null>(null)
const activeId = ref<number | null>(null)
const tickets = ref<TextbookTickets | null>(null)
const tbLoading = ref(false)

/** 学习计时（每 15 秒心跳一次，进度按已看章节占比） */
const seconds = ref(0)
const clock = ref('00:00')
let timer: number | undefined
let hbTimer: number | undefined

const activeCh = computed(() => book.value?.chapters.find((c) => c.id === activeId.value) || null)
const doneCount = computed(() => book.value?.chapters.filter((c) => c.finished).length || 0)
const allDone = computed(() => !!book.value && book.value.chapters.length > 0 && doneCount.value >= book.value.chapters.length)

function fmtClock(s: number) {
  const m = Math.floor(s / 60), ss = s % 60
  return `${String(m).padStart(2, '0')}:${String(ss).padStart(2, '0')}`
}

async function loadBook() {
  loading.value = true
  try {
    book.value = await bookDetail(bookId.value)
    const firstUnfinished = book.value.chapters.find((c) => !c.finished)
    await pickChapter(firstUnfinished?.id ?? book.value.chapters[0]?.id ?? null)
  } finally { loading.value = false }
}

async function pickChapter(id: number | null) {
  activeId.value = id
  tickets.value = null
  if (!id) return
  tbLoading.value = true
  try {
    tickets.value = await textbookTickets(bookId.value)
  } finally { tbLoading.value = false }
}

/** 心跳：把当前学习时长与进度上报（进度 = 已完成章节 / 总章节） */
async function beat() {
  if (!book.value) return
  const pct = book.value.chapters.length
    ? Math.round((doneCount.value / book.value.chapters.length) * 100) : 0
  await heartbeat(bookId.value, activeId.value, pct, 15)
  seconds.value += 15
  clock.value = fmtClock(seconds.value)
}

async function markDone() {
  if (!activeCh.value || !book.value) return
  await ElMessageBox.confirm(
    `确认已学完「${activeCh.value.title}」？完成后 +5 积分，进度会保存。`,
    '章节打卡', { type: 'info', confirmButtonText: '标记完成' }
  )
  const r = await finishChapter(activeCh.value.id, bookId.value, 0)
  ElMessage.success(`已完成本章，获得 ${r.points} 积分（累计 ${r.totalPoints}）`)
  const keep = activeId.value
  await loadBook()
  const next = book.value?.chapters.find((c) => !c.finished)
  if (next) await pickChapter(next.id)
  else if (keep) await pickChapter(keep)
}

/** 闯关验证 */
const examVisible = ref(false)
const examLoading = ref(false)
const examList = ref<{ id: number; q_type: string; content: string; options_json?: string; score: number }[]>([])
const examAnswers = ref<Record<number, string>>({})
const examResult = ref<{ score: number; passed: boolean; passLine: number } | null>(null)

async function openExam() {
  examVisible.value = true
  examResult.value = null
  examAnswers.value = {}
  examLoading.value = true
  try {
    examList.value = await examQuestions(bookId.value)
  } catch {
    examList.value = []
  } finally { examLoading.value = false }
}

function optionsOf(q: { options_json?: string }): string[] {
  if (!q.options_json) return []
  try {
    const v = JSON.parse(q.options_json)
    return Array.isArray(v) ? v.map((x) => String(x)) : []
  } catch { return [] }
}

async function doSubmitExam() {
  if (Object.keys(examAnswers.value).length === 0) {
    ElMessage.warning('请至少答一题')
    return
  }
  examResult.value = await submitExam(bookId.value, examAnswers.value)
  if (examResult.value.passed) ElMessage.success(`通过验证，得分 ${examResult.value.score}`)
  else ElMessage.warning(`本次 ${examResult.value.score} 分，${examResult.value.passLine} 分及格，再试一次`)
}

/* ---------------- 学习笔记 ---------------- */
const noteVisible = ref(false)
const noteLoading = ref(false)
const notes = ref<NoteRow[]>([])
const noteSaving = ref(false)
const editingId = ref<number | null>(null)
const noteForm = ref({ title: '', content: '', tags: '', pinned: 0 })

function fmtPoint(sec?: number) {
  if (!sec || sec <= 0) return ''
  const m = Math.floor(sec / 60), s = sec % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function chapterName(id?: number | null) {
  if (!id) return ''
  return book.value?.chapters.find((c) => c.id === id)?.title || ''
}

async function loadNotes() {
  if (!book.value) return
  noteLoading.value = true
  try { notes.value = await myNotes(bookId.value) } finally { noteLoading.value = false }
}

async function openNotes() {
  noteVisible.value = true
  resetForm()
  await loadNotes()
}

function resetForm() {
  editingId.value = null
  noteForm.value = { title: '', content: '', tags: '', pinned: 0 }
}

function editNote(n: NoteRow) {
  editingId.value = n.id ?? null
  noteForm.value = {
    title: n.title, content: n.content ?? '', tags: n.tags ?? '', pinned: n.pinned ?? 0
  }
}

async function submitNote() {
  if (!noteForm.value.content.trim() && !noteForm.value.title.trim()) {
    ElMessage.warning('写点什么再保存吧')
    return
  }
  noteSaving.value = true
  try {
    await saveNote({
      id: editingId.value ?? undefined,
      textbookId: bookId.value,
      chapterId: activeId.value,
      title: noteForm.value.title.trim() || (activeCh.value?.title ?? '学习笔记'),
      content: noteForm.value.content,
      tags: noteForm.value.tags,
      pinned: noteForm.value.pinned,
      minuteSec: editingId.value ? undefined : seconds.value
    })
    ElMessage.success(editingId.value ? '笔记已更新' : `已记录到 ${fmtPoint(seconds.value) || '本节'} 时间点`)
    resetForm()
    await loadNotes()
  } finally { noteSaving.value = false }
}

async function removeNote(n: NoteRow) {
  if (!n.id) return
  await ElMessageBox.confirm('删除这条笔记？', '提示', { type: 'warning' })
  await deleteNote(n.id)
  ElMessage.success('已删除')
  await loadNotes()
}

async function togglePin(n: NoteRow) {
  if (!n.id) return
  await saveNote({ ...n, pinned: n.pinned ? 0 : 1 })
  await loadNotes()
}

/* ---------------- 收藏教材 ---------------- */
const faved = ref(false)

async function loadFav() {
  try {
    const list = await myFavorites()
    faved.value = list.some((f) => f.bizType === 'TEXTBOOK' && f.bizId === bookId.value)
  } catch { faved.value = false }
}

async function doFav() {
  const r = await toggleFavorite('TEXTBOOK', bookId.value, book.value?.title)
  faved.value = r.favorite
  ElMessage.success(r.favorite ? '已加入我的收藏' : '已取消收藏')
}

onMounted(async () => {
  await loadBook()
  loadFav()
  loadNotes()
  timer = window.setInterval(() => { if (!document.hidden) clock.value = fmtClock(seconds.value + 1) }, 1000)
  hbTimer = window.setInterval(beat, 15000)
})
onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
  if (hbTimer) window.clearInterval(hbTimer)
})

watch(() => route.params.id, () => { if (route.name === 'study') loadBook() })
</script>

<template>
  <div v-loading="loading" class="study">
    <!-- 顶部课程条 -->
    <section v-if="book" class="head">
      <div class="h-left">
        <button class="btn-ghost" @click="router.push('/learn/courses')">
          <el-icon><ArrowLeft /></el-icon> 返回课程
        </button>
        <div class="h-txt">
          <div class="h-title">{{ book.title }}</div>
          <div class="h-meta">
            <el-tag size="small" effect="plain">{{ ATTR_LABELS[book.mainAttr] || book.mainAttr }}</el-tag>
            <el-tag size="small" effect="plain" type="info">
              {{ DIFFICULTY_LABELS[book.difficulty] || book.difficulty }}
            </el-tag>
            <span>{{ book.chapterCount }} 章 · 已学 {{ doneCount }} 章</span>
            <span v-if="book.studyMinutes">· 累计 {{ formatMinutes(book.studyMinutes) }}</span>
          </div>
        </div>
      </div>
      <div class="h-right">
        <div class="h-clock"><el-icon><Timer /></el-icon> 本次学习 {{ clock }}</div>
        <el-button size="small" :type="faved ? 'warning' : 'default'" :plain="!faved" :icon="'Star'" @click="doFav">
          {{ faved ? '已收藏' : '收藏' }}
        </el-button>
        <el-button size="small" :icon="'EditPen'" @click="openNotes">
          笔记<span v-if="notes.length" class="nb-dot">{{ notes.length }}</span>
        </el-button>
        <el-button v-if="book.chapters.length" type="primary" :icon="'Trophy'" @click="openExam">
          关卡验证
        </el-button>
      </div>
    </section>

    <div v-if="book" class="cols">
      <!-- 左：章节 -->
      <aside class="chapters card">
        <div class="ch-head">
          <span>章节目录</span>
          <span class="ch-pct">{{ book.progress }}%</span>
        </div>
        <el-progress :percentage="book.progress" :stroke-width="6" :show-text="false" class="ch-bar" />
        <div class="ch-list">
          <div v-for="(c, i) in book.chapters" :key="c.id" class="ch"
               :class="{ on: c.id === activeId, done: c.finished }" @click="pickChapter(c.id)">
            <div class="ch-no">
              <el-icon v-if="c.finished"><Check /></el-icon>
              <span v-else>{{ String(i + 1).padStart(2, '0') }}</span>
            </div>
            <div class="ch-body">
              <div class="ch-t">{{ c.title }}</div>
              <div class="ch-s">{{ c.duration ? c.duration + ' 分钟' : '时长未设' }}</div>
            </div>
            <el-icon v-if="c.id === activeId" class="ch-arrow"><ArrowRight /></el-icon>
          </div>
          <el-empty v-if="!book.chapters.length" description="该教材还没有章节" :image-size="60" />
        </div>
      </aside>

      <!-- 右：教材播放 + 打卡 -->
      <section class="stage-card card">
        <div class="st-head">
          <div class="st-t">{{ activeCh?.title || '教材内容' }}</div>
          <div class="st-ops">
            <el-tag v-if="activeCh?.finished" size="small" type="success" effect="plain">已学完</el-tag>
            <el-button size="small" :icon="'Download'" tag="a"
                       :href="tickets?.contentUrl ? tickets.contentUrl + '&dl=1' : undefined" target="_blank"
                       :disabled="!tickets?.hasFile">下载教材</el-button>
            <el-button v-if="activeCh && !activeCh.finished" type="primary" size="small"
                       :icon="'CircleCheck'" @click="markDone">标记本章完成</el-button>
            <el-button v-else-if="activeCh" size="small" :icon="'RefreshRight'" @click="markDone" plain>
              重新学习
            </el-button>
          </div>
        </div>

        <div v-loading="tbLoading" class="st-body">
          <template v-if="tickets?.hasFile">
            <FileViewer :src="tickets.contentUrl" :pdf-src="tickets.previewUrl"
                        :ext="tickets.ext" :name="tickets.fileName" />
          </template>
          <div v-else-if="tickets" class="st-empty">
            <el-empty :description="tickets.reason || '本教材暂无可在线播放的原件'" :image-size="90">
              <div class="muted">可以先看左侧章节目录，按老师讲解的节奏学习</div>
            </el-empty>
          </div>
          <div v-else class="st-empty">
            <el-empty description="请选择左侧任意章节开始学习" :image-size="90" />
          </div>
        </div>

        <div class="st-foot">
          <div class="sf-tip">
            <el-icon><InfoFilled /></el-icon>
            学习时长与进度每 15 秒自动保存；全部章节完成后可做「关卡验证」解锁下一门课。
          </div>
          <button v-if="allDone" class="btn-primary" @click="openExam">
            <el-icon><Trophy /></el-icon> 去关卡验证
          </button>
        </div>
      </section>
    </div>

    <!-- 关卡验证 -->
    <el-dialog v-model="examVisible" title="关卡验证" width="720px" destroy-on-close>
      <div v-loading="examLoading">
        <el-alert type="info" :closable="false" show-icon style="margin-bottom: 14px"
                  title="答对 60 分即通过，通过后 +10 积分并解锁下一门课" />
        <div v-if="examResult" class="result">
          <div class="r-score" :class="{ pass: examResult.passed }">{{ examResult.score }}</div>
          <div class="r-t">{{ examResult.passed ? '恭喜通过关卡 🎉' : `未通过（${examResult.passLine} 分及格）` }}</div>
        </div>
        <div v-for="(q, i) in examList" :key="q.id" class="q">
          <div class="q-t">{{ i + 1 }}. {{ q.content }} <span class="q-s">（{{ q.score }} 分）</span></div>
          <el-radio-group v-if="optionsOf(q).length" v-model="examAnswers[q.id]" class="q-opts">
            <el-radio v-for="(o, oi) in optionsOf(q)" :key="oi" :value="String.fromCharCode(65 + oi)">
              {{ String.fromCharCode(65 + oi) }}. {{ o }}
            </el-radio>
          </el-radio-group>
          <el-input v-else v-model="examAnswers[q.id]" placeholder="填写答案" />
        </div>
        <el-empty v-if="!examLoading && !examList.length" description="该教材暂无试题，可直接联系老师" :image-size="70" />
      </div>
      <template #footer>
        <el-button @click="examVisible = false">关闭</el-button>
        <el-button v-if="examList.length" type="primary" @click="doSubmitExam">交卷</el-button>
      </template>
    </el-dialog>

    <!-- 学习笔记抽屉 -->
    <el-drawer v-model="noteVisible" title="边学边记" size="440px">
      <div class="nw">
        <div class="nw-form">
          <div class="nw-ft">
            <span class="nw-fh">{{ editingId ? '编辑笔记' : '记一条' }}</span>
            <span v-if="!editingId" class="nw-tp">
              <el-icon><Timer /></el-icon> 记录于 {{ fmtPoint(seconds) || '00:00' }}
            </span>
          </div>
          <el-input v-model="noteForm.title" placeholder="标题（留空则用当前章节名）" size="small" />
          <el-input v-model="noteForm.content" type="textarea" :rows="5" maxlength="1000" show-word-limit
                    placeholder="记录要点、疑惑、自己的理解…（⌘/Ctrl + Enter 保存）"
                    @keydown.meta.enter="submitNote" @keydown.ctrl.enter="submitNote" />
          <div class="nw-row">
            <el-input v-model="noteForm.tags" placeholder="标签，逗号分隔" size="small" />
            <el-checkbox v-model="noteForm.pinned" :true-value="1" :false-value="0">置顶</el-checkbox>
          </div>
          <div class="nw-ops">
            <el-button v-if="editingId" size="small" @click="resetForm">取消编辑</el-button>
            <el-button type="primary" size="small" :loading="noteSaving" @click="submitNote">
              {{ editingId ? '保存修改' : '保存笔记' }}
            </el-button>
          </div>
        </div>

        <div v-loading="noteLoading" class="nw-list">
          <div class="nw-lh">本书笔记 <span>{{ notes.length }} 条</span></div>
          <div v-for="n in notes" :key="n.id" class="nw-item" :class="{ pinned: n.pinned }">
            <div class="nw-ihead">
              <span class="nw-it">
                <el-icon v-if="n.pinned" class="pin"><StarFilled /></el-icon>{{ n.title }}
              </span>
              <span v-if="n.minuteSec" class="nw-time">{{ fmtPoint(n.minuteSec) }}</span>
            </div>
            <div class="nw-ic">{{ n.content }}</div>
            <div class="nw-if">
              <span class="nw-tags">
                <el-tag v-if="chapterName(n.chapterId)" size="small" type="info" effect="plain">
                  {{ chapterName(n.chapterId) }}
                </el-tag>
                <el-tag v-for="t in (n.tags || '').split(',').filter((x) => x.trim())" :key="t"
                        size="small" effect="plain">{{ t.trim() }}</el-tag>
              </span>
              <span class="nw-ia">
                <button class="mini" @click="togglePin(n)">{{ n.pinned ? '取消置顶' : '置顶' }}</button>
                <button class="mini" @click="editNote(n)">编辑</button>
                <button class="mini danger" @click="removeNote(n)">删除</button>
              </span>
            </div>
          </div>
          <el-empty v-if="!noteLoading && !notes.length" description="还没有笔记，边看边记一条吧" :image-size="70" />
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.study { display: flex; flex-direction: column; gap: 14px; }
.head { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.h-left { display: flex; align-items: center; gap: 14px; min-width: 0; }
.h-title { font-size: 17px; font-weight: 700; }
.h-meta { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--c-text-sub); margin-top: 5px; flex-wrap: wrap; }
.h-right { display: flex; align-items: center; gap: 12px; flex: none; }
.h-clock {
  display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--c-primary);
  background: #eef2ff; border: 1px solid #e0e7ff; border-radius: 99px; padding: 6px 12px;
  font-variant-numeric: tabular-nums;
}

.cols { display: grid; grid-template-columns: 300px 1fr; gap: 14px; align-items: start; }
.chapters { padding: 14px; }
.ch-head { display: flex; align-items: center; justify-content: space-between; font-size: 13.5px; font-weight: 700; }
.ch-pct { font-size: 12px; color: var(--c-primary); }
.ch-bar { margin: 8px 0 10px; }
.ch-list { display: flex; flex-direction: column; gap: 3px; max-height: calc(100vh - 250px); overflow-y: auto; }
.ch { display: flex; align-items: center; gap: 10px; padding: 9px 8px; border-radius: 10px; cursor: pointer; }
.ch:hover { background: #f7f8fd; }
.ch.on { background: #eef2ff; }
.ch-no {
  width: 24px; height: 24px; border-radius: 8px; flex: none; display: grid; place-items: center;
  background: #f1f5f9; color: #94a3b8; font-size: 11px; font-weight: 700;
}
.ch.done .ch-no { background: #d1fae5; color: #059669; }
.ch.on .ch-no { background: var(--c-primary); color: #fff; }
.ch-body { flex: 1; min-width: 0; }
.ch-t { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ch-s { font-size: 11px; color: #94a3b8; margin-top: 1px; }
.ch-arrow { color: var(--c-primary); font-size: 12px; }

.stage-card { padding: 0; overflow: hidden; display: flex; flex-direction: column; min-height: calc(100vh - 190px); }
.st-head {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  padding: 12px 16px; border-bottom: 1px solid var(--c-border);
}
.st-t { font-size: 14px; font-weight: 700; }
.st-ops { display: flex; align-items: center; gap: 8px; }
.st-body { flex: 1; min-height: 0; padding: 12px 16px; display: flex; flex-direction: column; }
.st-body :deep(.fv) { flex: 1; min-height: 0; }
.st-body :deep(.fv-frame) { min-height: calc(100vh - 340px); }
.st-empty { flex: 1; display: grid; place-items: center; }
.st-foot {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 10px 16px; border-top: 1px solid var(--c-border); background: #fafbff;
}
.sf-tip { font-size: 12px; color: var(--c-text-sub); display: flex; align-items: center; gap: 6px; }

.result { text-align: center; padding: 8px 0 14px; }
.r-score {
  display: inline-grid; place-items: center; width: 76px; height: 76px; border-radius: 50%;
  font-size: 26px; font-weight: 800; color: #ef4444; background: #fef2f2; border: 3px solid #fecaca;
}
.r-score.pass { color: #059669; background: #ecfdf5; border-color: #a7f3d0; }
.r-t { font-size: 13px; margin-top: 8px; color: var(--c-text-sub); }
.q { padding: 12px 0; border-top: 1px solid #f1f5f9; }
.q-t { font-size: 13.5px; font-weight: 600; margin-bottom: 8px; }
.q-s { font-size: 11.5px; color: #94a3b8; font-weight: 400; }
.q-opts { display: flex; flex-direction: column; gap: 6px; }

/* 顶部笔记计数 */
.nb-dot {
  display: inline-block; min-width: 16px; height: 16px; line-height: 16px; padding: 0 4px;
  margin-left: 5px; border-radius: 99px; background: var(--c-primary); color: #fff;
  font-size: 10.5px; text-align: center;
}

/* 笔记抽屉 */
.nw { display: flex; flex-direction: column; gap: 16px; }
.nw-form {
  display: flex; flex-direction: column; gap: 9px; padding: 13px;
  background: #f8f9ff; border: 1px solid #e8ecfb; border-radius: 12px;
}
.nw-ft { display: flex; align-items: center; justify-content: space-between; }
.nw-fh { font-size: 13px; font-weight: 700; }
.nw-tp {
  display: inline-flex; align-items: center; gap: 4px; font-size: 11.5px; color: var(--c-primary);
  background: #fff; border: 1px solid #e0e7ff; border-radius: 99px; padding: 2px 9px;
  font-variant-numeric: tabular-nums;
}
.nw-row { display: flex; align-items: center; gap: 10px; }
.nw-row :deep(.el-input) { flex: 1; }
.nw-ops { display: flex; justify-content: flex-end; gap: 8px; }

.nw-list { display: flex; flex-direction: column; gap: 9px; }
.nw-lh { font-size: 12.5px; font-weight: 700; color: var(--c-text-sub); }
.nw-lh span { font-weight: 400; color: #94a3b8; margin-left: 4px; }
.nw-item {
  border: 1px solid var(--c-border); border-radius: 11px; padding: 11px 12px; background: #fff;
  transition: box-shadow 0.15s, border-color 0.15s;
}
.nw-item:hover { border-color: #c7d2fe; box-shadow: 0 3px 12px rgba(99, 102, 241, 0.08); }
.nw-item.pinned { background: #fffdf5; border-color: #fde68a; }
.nw-ihead { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.nw-it {
  display: inline-flex; align-items: center; gap: 4px; font-size: 13px; font-weight: 650;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.pin { color: #f59e0b; font-size: 12px; }
.nw-time {
  flex: none; font-size: 11px; color: #94a3b8; font-variant-numeric: tabular-nums;
  background: #f1f5f9; border-radius: 5px; padding: 1px 6px;
}
.nw-ic {
  font-size: 12.5px; color: #475569; line-height: 1.65; margin-top: 6px;
  white-space: pre-wrap; display: -webkit-box; -webkit-line-clamp: 4; -webkit-box-orient: vertical; overflow: hidden;
}
.nw-if { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-top: 8px; }
.nw-tags { display: flex; gap: 4px; flex-wrap: wrap; }
.nw-tags :deep(.el-tag) { font-size: 10.5px; height: 19px; }
.nw-ia { display: flex; gap: 2px; flex: none; }
.mini {
  border: 0; background: none; padding: 2px 6px; border-radius: 5px; cursor: pointer;
  font-size: 11.5px; color: var(--c-text-sub);
}
.mini:hover { background: #f1f5f9; color: var(--c-primary); }
.mini.danger:hover { background: #fef2f2; color: #ef4444; }
</style>
