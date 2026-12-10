<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { myBooks, type BookRow } from '@/api/learn'
import { ATTR_LABELS, DIFFICULTY_LABELS, formatMinutes } from '@/utils/format'

const router = useRouter()
const loading = ref(true)
const books = ref<BookRow[]>([])
const keyword = ref('')
const tab = ref<'all' | 'doing' | 'done'>('all')

const COVERS: Record<string, string> = {
  dao: 'linear-gradient(135deg, #7c3aed, #c4b5fd)',
  fa: 'linear-gradient(135deg, var(--c-primary), #93c5fd)',
  shu: 'linear-gradient(135deg, #0891b2, #67e8f9)',
  qi: 'linear-gradient(135deg, #059669, #6ee7b7)',
  shi: 'linear-gradient(135deg, #ea580c, #fdba74)',
  xin: 'linear-gradient(135deg, #db2777, #f9a8d4)'
}
const cover = (a: string) => COVERS[a] || 'linear-gradient(135deg, #4f46e5, #22d3ee)'

const shown = computed(() => {
  let list = books.value
  if (tab.value === 'doing') list = list.filter((b) => b.progress > 0 && b.progress < 100)
  if (tab.value === 'done') list = list.filter((b) => b.progress >= 100)
  return list
})

async function load() {
  loading.value = true
  try { books.value = await myBooks(keyword.value || undefined) } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div class="courses">
    <div class="bar">
      <el-radio-group v-model="tab" size="default">
        <el-radio-button value="all">全部课程（{{ books.length }}）</el-radio-button>
        <el-radio-button value="doing">学习中</el-radio-button>
        <el-radio-button value="done">已完成</el-radio-button>
      </el-radio-group>
      <div class="sp" />
      <el-input v-model="keyword" placeholder="搜索课程名称" clearable style="width: 240px"
                :prefix-icon="'Search'" @keydown.enter="load" @clear="load" />
    </div>

    <div v-loading="loading" class="grid">
      <div v-for="b in shown" :key="b.id" class="book" @click="router.push(`/learn/study/${b.id}`)">
        <div class="cover" :style="{ background: cover(b.mainAttr) }">
          <span class="tag-attr">{{ ATTR_LABELS[b.mainAttr] || b.mainAttr }}</span>
          <el-tag v-if="b.progress >= 100" size="small" effect="dark" type="success" class="tag-done">已完成</el-tag>
          <div class="cover-txt">{{ b.title }}</div>
        </div>
        <div class="body">
          <div class="b-title">{{ b.title }}</div>
          <div class="b-desc">{{ b.description || '暂无简介' }}</div>
          <div class="b-meta">
            <el-tag size="small" effect="plain">{{ DIFFICULTY_LABELS[b.difficulty] || b.difficulty }}</el-tag>
            <span>{{ b.chapterCount }} 章</span>
            <span v-if="b.studyMinutes">· {{ formatMinutes(b.studyMinutes) }}</span>
          </div>
          <div class="b-prog">
            <el-progress :percentage="b.progress" :stroke-width="7" :show-text="false"
                         :color="b.progress >= 100 ? '#10b981' : '#4f46e5'" />
            <span class="b-pct">{{ b.learnedChapters }}/{{ b.chapterCount }} 章</span>
          </div>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && !shown.length" description="这里还没有课程" :image-size="90" />
  </div>
</template>

<style scoped>
.courses { display: flex; flex-direction: column; gap: 16px; }
.bar { display: flex; align-items: center; gap: 12px; }
.sp { flex: 1; }
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 16px; }
.book {
  background: #fff; border: 1px solid var(--c-border); border-radius: 16px; overflow: hidden;
  cursor: pointer; transition: all .18s; display: flex; flex-direction: column;
}
.book:hover { transform: translateY(-3px); box-shadow: 0 18px 36px -24px rgba(15, 23, 42, .45); border-color: #c7d2fe; }
.cover { height: 118px; position: relative; padding: 12px; display: flex; align-items: flex-end; }
.cover::after {
  content: ''; position: absolute; inset: 0;
  background: radial-gradient(220px 130px at 85% 0%, rgba(255, 255, 255, .3), transparent 70%);
}
.tag-attr {
  position: absolute; top: 10px; left: 10px; font-size: 11px; color: #fff;
  background: rgba(0, 0, 0, .2); padding: 1px 8px; border-radius: 99px; z-index: 1;
}
.tag-done { position: absolute; top: 8px; right: 8px; z-index: 1; }
.cover-txt {
  position: relative; z-index: 1; color: #fff; font-size: 15px; font-weight: 700;
  line-height: 1.35; text-shadow: 0 2px 10px rgba(0, 0, 0, .2);
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.body { padding: 14px; display: flex; flex-direction: column; gap: 8px; flex: 1; }
.b-title { font-size: 14px; font-weight: 700; }
.b-desc {
  font-size: 12px; color: var(--c-text-sub); line-height: 1.6; height: 38px;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.b-meta { display: flex; align-items: center; gap: 8px; font-size: 11.5px; color: #94a3b8; }
.b-prog { display: flex; align-items: center; gap: 8px; margin-top: auto; }
.b-prog :deep(.el-progress) { flex: 1; }
.b-pct { font-size: 11px; color: #94a3b8; white-space: nowrap; }
</style>
