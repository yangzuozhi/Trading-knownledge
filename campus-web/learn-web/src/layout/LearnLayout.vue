<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const user = useUserStore()

/** 五大中心导航；学习中心带二级 tab（含作业中心） */
const NAV = [
  { key: 'workbench', path: '/workbench', label: '工作台', icon: 'HomeFilled', children: null as null | { tab: string; label: string; path: string }[] },
  { key: 'learn', path: '/learn', label: '学习中心', icon: 'Reading',
    children: [
      { tab: 'TODO', label: '应学任务', path: '/learn?tab=TODO' },
      { tab: 'DOING', label: '在学任务', path: '/learn?tab=DOING' },
      { tab: 'DONE', label: '已学任务', path: '/learn?tab=DONE' },
      { tab: 'HOMEWORK', label: '作业中心', path: '/learn?tab=HOMEWORK' },
      { tab: 'NOTES', label: '笔记与收藏', path: '/notes' }
    ] },
  { key: 'data', path: '/data', label: '数据中心', icon: 'DataAnalysis', children: null },
  { key: 'member', path: '/member', label: '会员中心', icon: 'Trophy', children: null },
  { key: 'settings', path: '/settings', label: '设置中心', icon: 'Setting', children: null }
]

/** 当前高亮：取 meta.nav（沉浸页也能正确高亮所属中心） */
const activeNav = computed(() => String(route.meta.nav || 'workbench'))
/** 学习中心 / 作业中心 当前 tab（笔记页单独高亮） */
const activeTab = computed(() => {
  if (route.path === '/notes') return 'NOTES'
  // 沉浸页（作业作答等）用 meta.tab 指回所属 tab
  if (activeNav.value === 'learn' && route.meta.tab) return String(route.meta.tab)
  return String(route.query.tab || 'TODO').toUpperCase()
})

/** 顶部副标题 */
const SUB = computed(() => {
  if (activeNav.value === 'learn') {
    if (activeTab.value === 'HOMEWORK') return '作业中心'
    return activeTab.value === 'TODO' ? '应学任务' : activeTab.value === 'DOING' ? '在学任务' : activeTab.value === 'DONE' ? '已学任务' : ''
  }
  return ''
})

const collapsed = ref(false)
/** 移动端（窄屏）侧栏抽屉 */
const isMobile = ref(false)
const drawer = ref(false)
function syncViewport() {
  isMobile.value = window.innerWidth <= 900
  if (!isMobile.value) drawer.value = false
}
onMounted(() => {
  syncViewport()
  window.addEventListener('resize', syncViewport)
})
onBeforeUnmount(() => window.removeEventListener('resize', syncViewport))
watch(() => route.fullPath, () => { if (isMobile.value) drawer.value = false })

const expanded = ref(true)

function goto(n: (typeof NAV)[number]) {
  router.push(n.path)
  if (n.key === 'learn') expanded.value = true
  if (isMobile.value) drawer.value = false
}
const openOf = () => expanded.value
function toggleSub() {
  expanded.value = !expanded.value
}

async function logout() {
  await ElMessageBox.confirm('确认退出学习端？', '提示', { type: 'warning' })
  user.logout()
  router.push('/login')
}
</script>

<template>
  <div class="shell">
    <!-- 移动端遮罩 -->
    <div v-if="isMobile && drawer" class="mask" @click="drawer = false" />

    <!-- 左侧导航（窄屏为抽屉） -->
    <aside class="side" :class="{ mini: collapsed && !isMobile, open: isMobile && drawer }">
      <div class="brand">
        <div class="logo">学</div>
        <div v-if="!collapsed" class="brand-txt">
          <div class="b1">创业训练营</div>
          <div class="b2">LEARNING SPACE</div>
        </div>
      </div>

      <nav class="nav">
        <div v-for="n in NAV" :key="n.key" class="nav-group">
          <a class="nav-item" :class="{ on: activeNav === n.key }" @click="goto(n)">
            <el-icon :size="17"><component :is="n.icon" /></el-icon>
            <template v-if="!collapsed">
              <span class="nv-label">{{ n.label }}</span>
              <el-icon v-if="n.children" class="nv-arrow" @click.stop="toggleSub()">
                <component :is="openOf() ? 'ArrowDown' : 'ArrowRight'" />
              </el-icon>
            </template>
          </a>
          <!-- 学习中心二级 tab（应学 / 在学 / 已学 / 作业 / 笔记） -->
          <div v-if="n.children && !collapsed && (openOf() || activeNav === n.key)" class="sub">
            <router-link v-for="c in n.children" :key="c.tab" :to="c.path" class="sub-item"
                         :class="{ on: activeNav === n.key && activeTab === c.tab }">
              <i class="dot" />{{ c.label }}
            </router-link>
          </div>
        </div>
      </nav>

      <div v-if="!collapsed" class="side-tip">
        <div class="st-t">每天进步一点点</div>
        <div class="st-d">学完章节记得点「标记完成」，进度才会保存</div>
      </div>

      <div class="side-foot">
        <router-link to="/profile" class="me" :class="{ on: route.path === '/profile' }">
          <div class="ava">{{ (user.realName || '学').slice(0, 1) }}</div>
          <div v-if="!collapsed" class="me-txt">
            <div class="me-name">{{ user.realName || '学员' }}</div>
            <div class="me-role">学员</div>
          </div>
        </router-link>
        <button v-if="!isMobile" class="collapse" @click="collapsed = !collapsed">
          <el-icon><component :is="collapsed ? 'DArrowRight' : 'DArrowLeft'" /></el-icon>
        </button>
      </div>
    </aside>

    <!-- 主区 -->
    <div class="main">
      <header class="top">
        <div class="top-left">
          <button v-if="isMobile" class="burger" @click="drawer = true">
            <el-icon :size="18"><Menu /></el-icon>
          </button>
          <h1 class="page-title">{{ route.meta.title || '学习端' }}</h1>
          <span v-if="SUB" class="top-sub">{{ SUB }}</span>
        </div>
        <div class="top-right">
          <router-link to="/member" class="top-chip">
            <el-icon><Trophy /></el-icon> 我的积分与等级
          </router-link>
          <el-button link @click="logout">退出</el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell { height: 100%; display: flex; background: var(--c-bg); }

.side {
  width: 222px; flex: none; background: #fff; border-right: 1px solid var(--c-border);
  display: flex; flex-direction: column; transition: width .18s;
}
.side.mini { width: 74px; }
.brand { display: flex; align-items: center; gap: 10px; padding: 18px 16px 14px; }
.logo {
  width: 36px; height: 36px; border-radius: 11px; flex: none;
  background: linear-gradient(135deg, var(--c-primary), var(--c-primary-2));
  color: #fff; display: grid; place-items: center; font-weight: 700; font-size: 17px;
  box-shadow: 0 8px 18px -8px rgba(79, 70, 229, .9);
}
.b1 { font-size: 13.5px; font-weight: 700; color: #0f172a; white-space: nowrap; }
.b2 { font-size: 9.5px; color: #94a3b8; letter-spacing: .8px; }

.nav { flex: 1; padding: 6px 10px; display: flex; flex-direction: column; gap: 2px; overflow-y: auto; }
.nav-item {
  display: flex; align-items: center; gap: 10px; height: 40px; padding: 0 12px;
  border-radius: 10px; color: #475569; text-decoration: none; font-size: 13.5px;
  transition: all .15s; white-space: nowrap; cursor: pointer;
}
.nav-item:hover { background: #f4f5fb; color: var(--c-primary); }
.nav-item.on {
  background: linear-gradient(100deg, rgba(79, 70, 229, .1), rgba(6, 182, 212, .1));
  color: var(--c-primary); font-weight: 600;
}
.nv-label { flex: 1; }
.nv-arrow { font-size: 12px; color: #cbd5e1; padding: 2px; }
.nv-arrow:hover { color: var(--c-primary); }

.sub { padding: 2px 0 4px 0; display: flex; flex-direction: column; gap: 1px; }
.sub-item {
  display: flex; align-items: center; height: 32px; padding-left: 38px;
  border-radius: 8px; font-size: 12.5px; color: #64748b; text-decoration: none; transition: all .14s;
  position: relative;
}
.sub-item .dot {
  width: 4px; height: 4px; border-radius: 50%; background: #cbd5e1; flex: none;
  position: absolute; left: 26px; transition: all .14s;
}
.sub-item:hover { background: #f7f8fd; color: var(--c-primary); }
.sub-item.on { color: var(--c-primary); font-weight: 600; background: rgba(79, 70, 229, .06); }
.sub-item.on .dot { background: var(--c-primary); width: 6px; height: 6px; left: 25px; }

.side-tip {
  margin: 8px 12px 12px; padding: 12px; border-radius: 12px;
  background: linear-gradient(135deg, #eef2ff, #ecfeff); border: 1px solid #e0e7ff;
}
.st-t { font-size: 12px; font-weight: 700; color: #4338ca; }
.st-d { font-size: 11px; line-height: 1.7; color: #6366f1; margin-top: 4px; }

.side-foot { border-top: 1px solid var(--c-border); padding: 10px; display: flex; align-items: center; gap: 6px; }
.me {
  flex: 1; display: flex; align-items: center; gap: 9px; padding: 6px; border-radius: 10px;
  text-decoration: none; color: inherit; min-width: 0;
}
.me:hover, .me.on { background: #f4f5fb; }
.ava {
  width: 30px; height: 30px; border-radius: 50%; flex: none; display: grid; place-items: center;
  background: linear-gradient(135deg, #6366f1, #06b6d4); color: #fff; font-size: 13px; font-weight: 600;
}
.me-txt { min-width: 0; }
.me-name { font-size: 12.5px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.me-role { font-size: 10.5px; color: #94a3b8; }
.collapse {
  width: 26px; height: 26px; border: 1px solid var(--c-border); background: #fff; border-radius: 7px;
  color: #94a3b8; cursor: pointer; display: grid; place-items: center; flex: none;
}
.collapse:hover { color: var(--c-primary); border-color: var(--c-primary); }

.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.top {
  height: 58px; flex: none; display: flex; align-items: center; justify-content: space-between;
  padding: 0 24px; background: #fff; border-bottom: 1px solid var(--c-border);
}
.top-left { display: flex; align-items: center; gap: 10px; }
.page-title { font-size: 16px; font-weight: 700; margin: 0; }
.top-sub { font-size: 12px; color: var(--c-primary); background: #eef2ff; padding: 2px 9px; border-radius: 99px; }
.top-right { display: flex; align-items: center; gap: 14px; }
.top-chip {
  display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--c-warn);
  background: #fffbeb; border: 1px solid #fde68a; border-radius: 99px; padding: 5px 12px; text-decoration: none;
}
.content { flex: 1; overflow-y: auto; padding: 20px 24px 32px; }

.burger {
  width: 32px; height: 32px; border: 1px solid var(--c-border); background: #fff; border-radius: 9px;
  display: grid; place-items: center; color: #475569; cursor: pointer; flex: none;
}
.mask { position: fixed; inset: 0; background: rgba(15, 23, 42, .38); z-index: 40; }

/* ---------- 移动端（≤900px）：侧栏抽屉化，内容单列 ---------- */
@media (max-width: 900px) {
  .side {
    position: fixed; left: 0; top: 0; bottom: 0; z-index: 50; width: 232px !important;
    transform: translateX(-100%); transition: transform .22s ease; box-shadow: 0 0 0 1px rgba(15,23,42,.06);
  }
  .side.open { transform: translateX(0); }
  .top { padding: 0 14px; height: 54px; }
  .page-title { font-size: 15px; }
  .content { padding: 14px 14px 28px; }
  .top-chip { display: none; }
}
@media (max-width: 560px) {
  .top-sub { display: none; }
}
</style>
