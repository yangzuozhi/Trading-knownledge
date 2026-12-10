<template>
  <div class="works">
    <div class="banner">
      <PageBack on-banner />
      <div class="b-left">
        <div class="b-title">🎬 作品库 · 创作产物管理</div>
        <div class="b-desc">文档创作的讲解视频 / 音频 / 讲义 PPT，以及视频解读的文字稿与提炼 PPT，可在线查看或下载</div>
      </div>
      <div class="b-right">
        <el-input v-model="keyword" placeholder="搜索作品标题" clearable style="width: 220px"
                  @keydown.enter="load" @clear="load">
          <template #append><el-button :icon="'Search'" @click="load" /></template>
        </el-input>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 120px" @change="load">
          <el-option label="已完成" value="SUCCESS" />
          <el-option label="生成中" value="RUNNING" />
          <el-option label="失败" value="FAILED" />
        </el-select>
        <el-button type="primary" :icon="'Plus'" @click="router.push('/studio')">去创作</el-button>
      </div>
    </div>

    <div v-loading="loading" class="grid">
      <div v-for="w in works" :key="w.id" class="work" :class="{ running: w.status === 'RUNNING' }">
        <div class="cover" @click="open(w)">
          <img v-if="w.coverUrl" :src="w.coverUrl" />
          <div v-else class="cover-fallback" :class="'t-' + w.sourceType">{{ typeLabel(w.sourceType) }}</div>
          <div v-if="w.status === 'SUCCESS' && w.videoUrl" class="play-icon">▶</div>
          <el-tag class="status" size="small" :type="statusType(w.status)" effect="dark">{{ statusLabel(w.status) }}</el-tag>
          <span v-if="w.status === 'SUCCESS' && w.durationSec" class="dur">{{ fmtDur(w.durationSec) }}</span>
          <div v-if="w.status === 'RUNNING'" class="prog">
            <el-progress :percentage="w.progress" :show-text="false" :stroke-width="8" striped striped-flow />
            <span class="prog-text">{{ w.stageText }}</span>
          </div>
        </div>
        <div class="info">
          <div class="w-title" :title="w.title">{{ w.title }}</div>
          <div class="w-meta">
            <el-tag size="small" effect="plain">{{ typeLabel(w.sourceType) }}</el-tag>
            <el-tag size="small" effect="plain"
                    :type="w.docKind === 'SLIDES' ? 'success' : w.docKind === 'VIDEO' ? 'warning' : 'primary'">
              {{ w.docKind === 'SLIDES' ? '逐页讲解' : w.docKind === 'VIDEO' ? '视频提炼' : '逐段讲解' }}
            </el-tag>
            <span class="w-page">{{ w.pageCount }} {{ w.docKind === 'VIDEO' ? '段' : '单元' }}</span>
            <span class="w-time">{{ (w.createTime || '').replace('T', ' ').slice(0, 16) }}</span>
          </div>
          <div class="w-ops">
            <el-button size="small" type="primary" :icon="'View'" @click="open(w)">浏览</el-button>
            <a v-if="w.videoUrl" :href="w.videoUrl" download class="mini-dl">MP4</a>
            <a v-if="w.audioUrl" :href="w.audioUrl" download class="mini-dl">MP3</a>
            <a v-if="w.pptUrl" :href="w.pptUrl" download class="mini-dl">PPT</a>
            <a v-if="w.transcriptUrl" :href="w.transcriptUrl" download class="mini-dl">TXT</a>
            <el-button size="small" text type="danger" :icon="'Delete'" class="del-btn" @click="remove(w)" />
          </div>
        </div>
      </div>
      <el-empty v-if="!loading && !works.length" description="还没有作品，去创作工坊生成第一个吧" />
    </div>

    <!-- 作品浏览：成片播放 / 逐段演说词 / 文字稿 / 讲义预览 / 产物下载 -->
    <WorkViewer v-model="viewerVisible" :work-id="viewingId" />
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { studioDelete, studioWorks, type CreationWork } from '@/api/creation'
import WorkViewer from '@/components/WorkViewer.vue'

const router = useRouter()
const keyword = ref('')
const status = ref('')
const loading = ref(false)
const works = ref<CreationWork[]>([])
const viewerVisible = ref(false)
const viewingId = ref<number | undefined>(undefined)
let pollTimer: number | null = null

function typeLabel(t: string) {
  return t === 'ppt' ? 'PPT' : t === 'doc' ? 'Word' : t === 'video' ? '视频' : 'PDF'
}

function fmtDur(sec: number) {
  const m = Math.floor(sec / 60)
  const s = Math.round(sec % 60)
  return m ? `${m}:${String(s).padStart(2, '0')}` : `0:${String(s).padStart(2, '0')}`
}

function statusType(s: string) {
  return s === 'SUCCESS' ? 'success' : s === 'FAILED' ? 'danger' : s === 'RUNNING' ? 'warning' : 'info'
}

function statusLabel(s: string) {
  return { PENDING: '排队中', RUNNING: '生成中', SUCCESS: '已完成', FAILED: '失败' }[s] ?? s
}

async function load() {
  loading.value = true
  try {
    const r = await studioWorks({ page: 1, size: 60, keyword: keyword.value || undefined, status: status.value || undefined })
    works.value = r.records ?? []
    schedulePoll()
  } catch (e) {
    ElMessage.error((e as { msg?: string }).msg || '加载失败')
  } finally {
    loading.value = false
  }
}

function schedulePoll() {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
  if (works.value.some((w) => w.status === 'RUNNING' || w.status === 'PENDING')) {
    pollTimer = window.setInterval(load, 3000)
  }
}

function open(w: CreationWork) {
  viewingId.value = w.id
  viewerVisible.value = true
}

async function remove(w: CreationWork) {
  await ElMessageBox.confirm(`确定删除作品「${w.title}」？生成文件将一并清理。`, '删除确认', { type: 'warning' })
  await studioDelete(w.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
onBeforeUnmount(() => {
  if (pollTimer) {
    window.clearInterval(pollTimer)
  }
})
</script>

<style scoped>
.works { display: flex; flex-direction: column; }
.banner {
  display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap;
  background: linear-gradient(120deg, #0f766e, #14b8a6 55%, #99f6e4);
  color: #fff; border-radius: 12px; padding: 18px 22px; margin-bottom: 14px;
}
.b-title { font-size: 18px; font-weight: 700; }
.b-desc { font-size: 12.5px; opacity: .93; margin-top: 6px; }
.b-right { display: flex; gap: 10px; align-items: center; }

.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 14px; }
.work { background: #fff; border: 1px solid #eef2f7; border-radius: 12px; overflow: hidden; transition: all .15s; }
.work:hover { box-shadow: 0 6px 18px rgba(15, 23, 42, .08); }
.cover { position: relative; aspect-ratio: 16/9; background: #0b1220; cursor: pointer; }
.cover img { width: 100%; height: 100%; object-fit: cover; }
.cover-fallback { width: 100%; height: 100%; display: grid; place-items: center; color: #fff; font-size: 30px; font-weight: 800; letter-spacing: 4px; }
.cover-fallback.t-ppt { background: linear-gradient(135deg, #7f1d1d, #dc2626); }
.cover-fallback.t-doc { background: linear-gradient(135deg, #3730a3, var(--c-primary)); }
.cover-fallback.t-pdf { background: linear-gradient(135deg, #92400e, #d97706); }
.cover-fallback.t-video { background: linear-gradient(135deg, #134e4a, #0d9488); }
.play-icon {
  position: absolute; inset: 0; margin: auto; width: 54px; height: 54px; border-radius: 50%;
  background: rgba(15, 23, 42, .55); color: #fff; display: grid; place-items: center; font-size: 20px;
  padding-left: 4px; transition: all .15s;
}
.cover:hover .play-icon { background: rgba(234, 88, 12, .85); }
.status { position: absolute; top: 8px; left: 8px; }
.dur { position: absolute; bottom: 8px; right: 8px; background: rgba(15, 23, 42, .75); color: #fff; font-size: 11.5px; padding: 2px 8px; border-radius: 5px; }
.prog { position: absolute; left: 12px; right: 12px; bottom: 10px; }
.prog-text { display: block; font-size: 11px; color: #e2e8f0; margin-top: 4px; }

.info { padding: 10px 12px 12px; }
.w-title { font-size: 13.5px; font-weight: 700; color: #1e293b; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.w-meta { display: flex; gap: 6px; align-items: center; margin-top: 6px; font-size: 11.5px; color: #94a3b8; }
.w-time { margin-left: auto; }
.w-ops { display: flex; gap: 8px; align-items: center; margin-top: 8px; }
.mini-dl { font-size: 12px; color: #ea580c; text-decoration: none; border: 1px solid #fdba74; padding: 3px 8px; border-radius: 5px; }
.mini-dl:hover { background: #fff7ed; }
.del-btn { margin-left: auto; }

</style>
