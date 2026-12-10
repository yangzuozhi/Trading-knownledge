<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import PageBack from '@/components/PageBack.vue'

const route = useRoute()
const router = useRouter()
const user = useUserStore()

interface MenuItem { path: string; title: string; perm: string; icon: string }
interface MenuGroup { key: string; title: string; icon: string; perm?: string; items: MenuItem[] }

/**
 * 运营端左侧菜单统一规划（七大中心）：
 * 工作台（一级）/ 看板中心 / 素材中心 / 创作中心 / 教材中心 / 数据中心 / 设置中心
 */
const allGroups: MenuGroup[] = [
  {
    key: 'workbench', title: '工作台', icon: 'HomeFilled',
    items: [{ path: '/workbench', title: '我的工作台', perm: '', icon: 'HomeFilled' }]
  },
  {
    key: 'kanban', title: '看板中心', icon: 'Odometer', perm: 'material:audit',
    items: [{ path: '/dashboard', title: '运营数据看板', perm: 'material:audit', icon: 'DataLine' }]
  },
  {
    key: 'material', title: '素材中心', icon: 'FolderOpened', perm: 'material:upload',
    items: [
      { path: '/libraries', title: '素材库', perm: 'material:upload', icon: 'FolderOpened' },
      { path: '/materials', title: '素材上传', perm: 'material:upload', icon: 'UploadFilled' },
      { path: '/my-materials', title: '我的上传', perm: 'material:upload', icon: 'Files' },
      { path: '/audit', title: '审核工作台', perm: 'material:audit', icon: 'Stamp' }
    ]
  },
  {
    key: 'creation', title: '创作中心', icon: 'MagicStick', perm: 'teach:all',
    items: [
      { path: '/creation', title: '智能体创作', perm: 'teach:all', icon: 'MagicStick' },
      { path: '/studio', title: '创作工坊', perm: 'teach:all', icon: 'Microphone' },
      { path: '/studio/works', title: '作品库', perm: 'teach:all', icon: 'Film' },
      { path: '/agent-tasks', title: '智能体建议', perm: 'material:audit', icon: 'MagicStick' }
    ]
  },
  {
    key: 'teaching', title: '教学端', icon: 'School', perm: 'teach:all',
    items: [
      { path: '/teacher-studio', title: '教练端 / 讲师端', perm: 'teach:all', icon: 'School' },
      { path: '/textbooks', title: '教材库', perm: '', icon: 'Notebook' },
      { path: '/prep', title: '备课中心', perm: 'teach:all', icon: 'Reading' },
      { path: '/teach', title: '授课系统', perm: 'teach:all', icon: 'Calendar' },
      { path: '/homework-review', title: '作业批改台', perm: 'teach:all', icon: 'EditPen' },
      { path: '/record', title: '录课系统', perm: 'teach:all', icon: 'VideoCamera' }
    ]
  },
  {
    key: 'data', title: '数据中心', icon: 'Histogram',
    items: [{ path: '/data-center', title: '数据报表', perm: '', icon: 'Histogram' }]
  },
  {
    key: 'member', title: '会员中心', icon: 'Avatar',
    items: [
      { path: '/member-center', title: '会员主页', perm: '', icon: 'Avatar' },
      { path: '/member-center/me', title: '我的名片', perm: '', icon: 'Postcard' },
      { path: '/members', title: '会员管理', perm: 'member:manage', icon: 'User' },
      { path: '/member-fields', title: '会员字段', perm: 'member:manage', icon: 'SetUp' }
    ]
  },
  {
    key: 'learnSide', title: '学习端', icon: 'Reading',
    items: [
      { path: '/learn/workbench', title: '学员工作台', perm: 'learn:study', icon: 'HomeFilled' },
      { path: '/learn/center', title: '学习中心', perm: 'learn:study', icon: 'Reading' },
      { path: '/learn/data', title: '学习数据', perm: 'learn:study', icon: 'TrendCharts' }
    ]
  },
  {
    key: 'settings', title: '设置中心', icon: 'Setting',
    items: [
      { path: '/users', title: '用户管理', perm: 'user:manage', icon: 'User' },
      { path: '/ai-settings', title: 'AI 批改设置', perm: 'user:manage', icon: 'MagicStick' },
      { path: '/profile', title: '我的中心', perm: '', icon: 'UserFilled' }
    ]
  }
]

/** 组级过滤：只按组内可见项判断（组 perm 仅作参考，避免单项权限被整组隐藏） */
const groups = computed(() =>
  allGroups
    .map((g) => ({ ...g, items: g.items.filter((m) => !m.perm || user.hasPerm(m.perm)) }))
    .filter((g) => g.items.length > 0)
)

/** 子页面高亮父菜单（如 /libraries/3 高亮 /libraries） */
const activePath = computed(() => {
  const all = allGroups.flatMap((g) => g.items)
  const hit = all
    .filter((m) => route.path === m.path || route.path.startsWith(m.path + '/'))
    .sort((a, b) => b.path.length - a.path.length)[0]
  return hit ? hit.path : route.path
})
/** 当前激活项所在分组，默认展开 */
const activeGroup = computed(() =>
  groups.value.find((g) => g.items.some((m) => m.path === activePath.value))?.key
)

async function logout() {
  await ElMessageBox.confirm('确认退出登录？', '提示', { type: 'warning' })
  user.logout()
  router.push('/login')
}

/** 需要返回按钮的二级/详情页（访问路径以「非工作台」为前提，统一由 PageBack 处理回退逻辑） */
const DETAIL_ROUTES = ['libraryDetail', 'memberIntro', 'memberDetail', 'myMemberCard']
/** 顶栏不显示全局返回的页面（页面内部已自带上下文返回，如 breadcrumb / 弹窗） */
const NO_GLOBAL_BACK = ['workbench', 'login', 'register', 'notFound', 'profile']
const showGlobalBack = computed(() => {
  const name = String(route.name || '')
  if (!name || NO_GLOBAL_BACK.includes(name)) return false
  return DETAIL_ROUTES.includes(name) || route.matched.length > 2
})

/** Alt + ← 全局快捷键返回 */
function onKey(e: KeyboardEvent) {
  if (e.altKey && e.key === 'ArrowLeft') {
    e.preventDefault()
    window.history.length > 1 ? router.back() : router.push('/workbench')
  }
}
onMounted(() => window.addEventListener('keydown', onKey))
onBeforeUnmount(() => window.removeEventListener('keydown', onKey))
</script>

<template>
  <el-container class="layout">
    <el-aside width="232px" class="aside">
      <div class="brand">
        <span class="brand-mark">创</span>
        <div>
          <div class="brand-title">训练营知识库管理平台</div>
          <div class="brand-sub">KNOWLEDGE HUB · 运营端</div>
        </div>
      </div>
      <el-menu :default-active="activePath" :default-openeds="activeGroup ? [activeGroup] : []" router class="menu">
        <template v-for="g in groups" :key="g.key">
          <!-- 单项组直接渲染为菜单项 -->
          <el-menu-item v-if="g.key === 'workbench'" :index="g.items[0].path">
            <el-icon><component :is="g.icon" /></el-icon>
            <span>{{ g.title }}</span>
          </el-menu-item>
          <!-- 多项组渲染为分组子菜单 -->
          <el-sub-menu v-else :index="g.key">
            <template #title>
              <el-icon><component :is="g.icon" /></el-icon>
              <span>{{ g.title }}</span>
            </template>
            <el-menu-item v-for="m in g.items" :key="m.path" :index="m.path">
              <el-icon><component :is="m.icon" /></el-icon>
              <span>{{ m.title }}</span>
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>

      <div class="aside-foot">
        <span class="ver">v3.2 · 运营端</span>
      </div>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="crumb-area">
          <PageBack v-if="showGlobalBack" class="hdr-back" />
          <div class="crumb">{{ route.meta.title }}</div>
        </div>
        <div class="user-area">
          <el-tag size="small" type="info">{{ user.role }}</el-tag>
          <span class="uname" style="cursor: pointer" @click="router.push('/profile')">{{ user.realName || '未登录' }}</span>
          <el-button link type="primary" @click="logout">退出</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout { height: 100%; }
.aside { background: var(--c-sider-bg); color: #e2e8f0; display: flex; flex-direction: column; }
.brand { display: flex; gap: 10px; align-items: center; padding: 18px 16px; border-bottom: 1px solid var(--c-sider-line); }
.brand-mark {
  width: 34px; height: 34px; border-radius: 10px;
  background: linear-gradient(135deg, var(--c-primary), var(--c-primary-2));
  color: #fff; display: grid; place-items: center; font-weight: 700; flex: none;
  box-shadow: 0 8px 18px -8px rgba(79, 70, 229, .95);
}
.brand-title { font-size: 13.5px; font-weight: 700; color: #f8fafc; letter-spacing: 0.2px; white-space: nowrap; }
.brand-sub { font-size: 10.5px; color: #94a3b8; letter-spacing: .4px; }
.menu { border-right: none; background: transparent; flex: 1; overflow-y: auto; padding: 6px 8px; }
.menu :deep(.el-menu-item),
.menu :deep(.el-sub-menu__title) {
  border-radius: var(--radius-sm); margin-bottom: 2px; color: #cbd5e1;
}
.menu :deep(.el-menu-item) { height: 40px; font-size: 13.5px; }
.menu :deep(.el-sub-menu__title) { color: #e2e8f0; height: 42px; font-weight: 600; }
.menu :deep(.el-menu-item:hover),
.menu :deep(.el-sub-menu__title:hover) { background: var(--c-sider-line); color: #fff; }
.menu :deep(.el-sub-menu .el-menu-item) { padding-left: 44px !important; font-size: 12.5px; height: 36px; }
/* 选中态：品牌渐变 + 圆角，与学习端侧栏一致 */
.menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(100deg, rgba(79, 70, 229, .95), rgba(124, 58, 237, .85));
  color: #fff; font-weight: 600;
  box-shadow: 0 10px 22px -16px rgba(79, 70, 229, 1);
}
.menu :deep(.el-sub-menu.is-opened > .el-sub-menu__title) { color: #fff; }
.aside-foot { padding: 10px 16px; border-top: 1px solid var(--c-sider-line); }
.ver { font-size: 11px; color: #64748b; }
.header {
  background: var(--c-surface); border-bottom: 1px solid var(--c-border);
  display: flex; align-items: center; justify-content: space-between; height: 58px; padding: 0 20px;
}
.crumb-area { display: flex; align-items: center; gap: 10px; }
.hdr-back { margin-right: 2px; }
.crumb { font-size: 16px; font-weight: 700; }
.user-area { display: flex; align-items: center; gap: 10px; }
.uname { font-size: 14px; font-weight: 500; }
.main { padding: 20px 22px 30px; overflow-y: auto; }
</style>
