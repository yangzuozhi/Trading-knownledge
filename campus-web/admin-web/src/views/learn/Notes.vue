<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { myBooks, type BookRow } from '@/api/learn'
import {
  myNotes, saveNote, deleteNote, myFavorites, toggleFavorite,
  type NoteRow, type FavoriteRow
} from '@/api/learnCenter'

const router = useRouter()

const loading = ref(true)
const tab = ref<'notes' | 'favs'>('notes')
const keyword = ref('')

const notes = ref<NoteRow[]>([])
const books = ref<BookRow[]>([])
const favs = ref<FavoriteRow[]>([])

const bookMap = computed<Record<number, BookRow>>(() => {
  const m: Record<number, BookRow> = {}
  books.value.forEach((b) => { m[b.id] = b })
  return m
})

function bookName(id?: number | null) {
  if (!id) return '未归类'
  return bookMap.value[id]?.title || `教材 #${id}`
}

function fmtPoint(sec?: number) {
  if (!sec || sec <= 0) return ''
  const m = Math.floor(sec / 60), s = sec % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function fmtDate(t?: string) {
  if (!t) return ''
  return t.replace('T', ' ').slice(0, 16)
}

/** 搜索过滤 */
const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) return notes.value
  return notes.value.filter((n) =>
    [n.title, n.content, n.tags, bookName(n.textbookId)]
      .some((v) => (v || '').toLowerCase().includes(kw))
  )
})

/** 按教材分组 */
const groups = computed(() => {
  const map = new Map<number, { bookId: number; title: string; items: NoteRow[] }>()
  filtered.value.forEach((n) => {
    const id = n.textbookId || 0
    if (!map.has(id)) map.set(id, { bookId: id, title: bookName(n.textbookId), items: [] })
    map.get(id)!.items.push(n)
  })
  // 组内：置顶优先 + 时间倒序
  const list = Array.from(map.values())
  list.forEach((g) => g.items.sort((a, b) => {
    if ((b.pinned || 0) !== (a.pinned || 0)) return (b.pinned || 0) - (a.pinned || 0)
    return String(b.createTime || '').localeCompare(String(a.createTime || ''))
  }))
  return list.sort((a, b) => b.items.length - a.items.length)
})

const pinnedCount = computed(() => notes.value.filter((n) => n.pinned).length)

async function loadAll() {
  loading.value = true
  try {
    const [n, b, f] = await Promise.all([myNotes(), myBooks(), myFavorites()])
    notes.value = n
    books.value = b
    favs.value = f
  } finally { loading.value = false }
}

/* ---------------- 编辑 ---------------- */
const editVisible = ref(false)
const editSaving = ref(false)
const editForm = ref<NoteRow>({ title: '', content: '', tags: '', pinned: 0 })

function openEdit(n?: NoteRow) {
  editForm.value = n
    ? { ...n }
    : { title: '', content: '', tags: '', pinned: 0, textbookId: books.value[0]?.id ?? null }
  editVisible.value = true
}

async function doSave() {
  if (!editForm.value.title.trim() && !(editForm.value.content || '').trim()) {
    ElMessage.warning('标题和内容至少填一项')
    return
  }
  editSaving.value = true
  try {
    await saveNote({ ...editForm.value, title: editForm.value.title.trim() || '未命名笔记' })
    ElMessage.success('已保存')
    editVisible.value = false
    await loadAll()
  } finally { editSaving.value = false }
}

async function doDelete(n: NoteRow) {
  if (!n.id) return
  await ElMessageBox.confirm(`删除笔记「${n.title}」？`, '提示', { type: 'warning' })
  await deleteNote(n.id)
  ElMessage.success('已删除')
  await loadAll()
}

async function doPin(n: NoteRow) {
  if (!n.id) return
  await saveNote({ ...n, pinned: n.pinned ? 0 : 1 })
  await loadAll()
}

async function unfav(f: FavoriteRow) {
  await toggleFavorite(f.bizType, f.bizId, f.title)
  ElMessage.success('已取消收藏')
  await loadAll()
}

function goStudy(bookId?: number | null) {
  if (bookId) router.push(`/learn/study/${bookId}`)
  else router.push('/learn/courses')
}

onMounted(loadAll)
</script>

<template>
  <div v-loading="loading" class="notes-page">
    <header class="np-head">
      <div>
        <h2>我的笔记与收藏</h2>
        <p class="np-sub">
          边学边记的内容都在这里，共 <b>{{ notes.length }}</b> 条笔记（置顶 {{ pinnedCount }}）、
          <b>{{ favs.length }}</b> 个收藏
        </p>
      </div>
      <el-button type="primary" :icon="'Plus'" @click="openEdit()">新建笔记</el-button>
    </header>

    <el-tabs v-model="tab" class="np-tabs">
      <el-tab-pane :label="`我的笔记 ${notes.length}`" name="notes">
        <div class="np-tool">
          <el-input v-model="keyword" placeholder="搜索标题、内容、标签或教材名" clearable
                    :prefix-icon="'Search'" class="np-search" />
          <span class="np-tip">按教材分组展示</span>
        </div>

        <div v-for="g in groups" :key="g.bookId" class="np-group">
          <div class="np-gh">
            <div class="np-gt">
              <span class="np-dot"></span>
              {{ g.title }}
              <span class="np-gc">{{ g.items.length }} 条</span>
            </div>
            <el-button v-if="g.bookId" link type="primary" size="small" @click="goStudy(g.bookId)">
              去学习 <el-icon><ArrowRight /></el-icon>
            </el-button>
          </div>
          <div class="np-grid">
            <article v-for="n in g.items" :key="n.id" class="np-card" :class="{ pinned: n.pinned }">
              <div class="np-ch">
                <span class="np-title">
                  <el-icon v-if="n.pinned" class="pin"><StarFilled /></el-icon>{{ n.title }}
                </span>
                <span v-if="n.minuteSec" class="np-time">{{ fmtPoint(n.minuteSec) }}</span>
              </div>
              <p class="np-content">{{ n.content || '（无正文）' }}</p>
              <div class="np-foot">
                <div class="np-meta">
                  <template v-for="t in (n.tags || '').split(',').filter((x) => x.trim())" :key="t">
                    <el-tag size="small" effect="plain">{{ t.trim() }}</el-tag>
                  </template>
                  <span class="np-date">{{ fmtDate(n.createTime) }}</span>
                </div>
                <div class="np-acts">
                  <button class="mini" @click="doPin(n)">{{ n.pinned ? '取消置顶' : '置顶' }}</button>
                  <button class="mini" @click="openEdit(n)">编辑</button>
                  <button class="mini danger" @click="doDelete(n)">删除</button>
                </div>
              </div>
            </article>
          </div>
        </div>

        <el-empty v-if="!loading && !groups.length"
                  :description="keyword ? '没有匹配的笔记' : '还没有笔记，去学习页边看边记一条吧'"
                  :image-size="110">
          <el-button type="primary" plain @click="router.push('/learn/courses')">去选教材</el-button>
        </el-empty>
      </el-tab-pane>

      <el-tab-pane :label="`我的收藏 ${favs.length}`" name="favs">
        <div v-if="favs.length" class="np-favs">
          <article v-for="f in favs" :key="f.id" class="np-fav">
            <div class="np-fmark"><el-icon><StarFilled /></el-icon></div>
            <div class="np-fbody">
              <div class="np-ftitle">{{ f.title || `#${f.bizId}` }}</div>
              <div class="np-fmeta">
                <el-tag size="small" effect="plain">{{ f.bizType }}</el-tag>
                <span>{{ fmtDate(f.createTime) }} 收藏</span>
              </div>
            </div>
            <div class="np-facts">
              <el-button size="small" type="primary" plain @click="goStudy(f.bizId)">继续学习</el-button>
              <el-button size="small" @click="unfav(f)">取消</el-button>
            </div>
          </article>
        </div>
        <el-empty v-else description="还没有收藏，学习页右上角可以一键收藏教材" :image-size="110" />
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="editVisible" :title="editForm.id ? '编辑笔记' : '新建笔记'" width="560px">
      <el-form label-position="top">
        <el-form-item label="标题">
          <el-input v-model="editForm.title" placeholder="给这条笔记起个名字" maxlength="80" show-word-limit />
        </el-form-item>
        <el-form-item label="所属教材">
          <el-select v-model="editForm.textbookId" placeholder="选择教材（可选）" clearable style="width: 100%">
            <el-option v-for="b in books" :key="b.id" :label="b.title" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="editForm.content" type="textarea" :rows="7" maxlength="1000" show-word-limit
                    placeholder="记录学习要点、疑问、自己的理解…" />
        </el-form-item>
        <el-form-item label="标签">
          <el-input v-model="editForm.tags" placeholder="逗号分隔，如：重点,待复习" />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="editForm.pinned" :true-value="1" :false-value="0">置顶这条笔记</el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="doSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.notes-page { display: flex; flex-direction: column; gap: 16px; }
.np-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.np-head h2 { margin: 0; font-size: 19px; font-weight: 750; }
.np-sub { margin: 6px 0 0; font-size: 12.5px; color: var(--c-text-sub); }
.np-sub b { color: var(--c-primary); }

.np-tabs :deep(.el-tabs__header) { margin-bottom: 14px; }
.np-tool { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.np-search { max-width: 340px; }
.np-tip { font-size: 12px; color: #94a3b8; }

.np-group { margin-bottom: 20px; }
.np-gh { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.np-gt { display: flex; align-items: center; gap: 8px; font-size: 13.5px; font-weight: 700; }
.np-dot { width: 3px; height: 14px; border-radius: 2px; background: var(--c-primary); }
.np-gc { font-size: 11.5px; font-weight: 400; color: #94a3b8; }

.np-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(310px, 1fr)); gap: 12px; }
.np-card {
  display: flex; flex-direction: column; gap: 8px; padding: 13px 14px;
  border: 1px solid var(--c-border); border-radius: 12px; background: #fff;
  transition: box-shadow 0.16s, border-color 0.16s, transform 0.16s;
}
.np-card:hover { border-color: #c7d2fe; box-shadow: 0 6px 20px rgba(99, 102, 241, 0.1); transform: translateY(-1px); }
.np-card.pinned { background: #fffdf6; border-color: #fde68a; }
.np-ch { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.np-title {
  display: inline-flex; align-items: center; gap: 4px; font-size: 13.5px; font-weight: 680;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.pin { color: #f59e0b; font-size: 12px; }
.np-time {
  flex: none; font-size: 11px; color: #94a3b8; background: #f1f5f9;
  border-radius: 5px; padding: 1px 6px; font-variant-numeric: tabular-nums;
}
.np-content {
  margin: 0; font-size: 12.5px; line-height: 1.7; color: #475569; white-space: pre-wrap;
  display: -webkit-box; -webkit-line-clamp: 5; -webkit-box-orient: vertical; overflow: hidden;
  min-height: 44px;
}
.np-foot { display: flex; align-items: flex-end; justify-content: space-between; gap: 8px; margin-top: auto; }
.np-meta { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
.np-meta :deep(.el-tag) { height: 19px; font-size: 10.5px; }
.np-date { font-size: 11px; color: #b0b7c3; }
.np-acts { display: flex; gap: 2px; flex: none; }
.mini {
  border: 0; background: none; padding: 2px 6px; border-radius: 5px; cursor: pointer;
  font-size: 11.5px; color: var(--c-text-sub);
}
.mini:hover { background: #f1f5f9; color: var(--c-primary); }
.mini.danger:hover { background: #fef2f2; color: #ef4444; }

.np-favs { display: flex; flex-direction: column; gap: 10px; }
.np-fav {
  display: flex; align-items: center; gap: 14px; padding: 14px 16px;
  border: 1px solid var(--c-border); border-radius: 12px; background: #fff;
}
.np-fav:hover { border-color: #fcd34d; box-shadow: 0 4px 16px rgba(245, 158, 11, 0.09); }
.np-fmark {
  width: 40px; height: 40px; border-radius: 11px; display: grid; place-items: center; flex: none;
  background: #fffbeb; color: #f59e0b; font-size: 18px;
}
.np-fbody { flex: 1; min-width: 0; }
.np-ftitle { font-size: 14px; font-weight: 680; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.np-fmeta { display: flex; align-items: center; gap: 8px; margin-top: 5px; font-size: 11.5px; color: #94a3b8; }
.np-facts { display: flex; gap: 8px; flex: none; }
</style>
