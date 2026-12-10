import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'

/**
 * 学员端路由：五大中心
 *  - 工作台     /workbench
 *  - 学习中心   /learn（应学 / 在学 / 已学）
 *  - 作业中心   已合并进学习中心（/learn?tab=HOMEWORK），不再占用一级菜单
 *  - 数据中心   /data
 *  - 会员中心   /member
 *  - 设置中心   /settings
 * 学习、作答等沉浸页保留为独立路由（不进侧边栏，从任务卡进入；meta.nav 指回所属中心）
 */
const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { public: true } },
  {
    path: '/',
    component: () => import('@/layout/LearnLayout.vue'),
    redirect: '/workbench',
    children: [
      { path: 'workbench', name: 'workbench', component: () => import('@/views/Workbench.vue'), meta: { title: '工作台', nav: 'workbench' } },
      { path: 'learn', name: 'learnCenter', component: () => import('@/views/LearnCenter.vue'), meta: { title: '学习中心', nav: 'learn' } },
      { path: 'data', name: 'dataCenter', component: () => import('@/views/DataCenter.vue'), meta: { title: '数据中心', nav: 'data' } },
      { path: 'member', name: 'memberCenter', component: () => import('@/views/MemberCenter.vue'), meta: { title: '会员中心', nav: 'member' } },
      { path: 'settings', name: 'settings', component: () => import('@/views/Settings.vue'), meta: { title: '设置中心', nav: 'settings' } },
      { path: 'notes', name: 'notes', component: () => import('@/views/Notes.vue'), meta: { title: '我的笔记', nav: 'learn' } },
      // 作业中心已合并进学习中心（第四个 tab），旧地址跳转保持兼容
      { path: 'homeworks', redirect: '/learn?tab=HOMEWORK' },

      // ---- 沉浸页（不在侧边栏，meta.nav 用于高亮所属中心） ----
      { path: 'study/:id', name: 'study', component: () => import('@/views/Study.vue'), meta: { title: '学习中', nav: 'learn' } },
      { path: 'homeworks/:id', name: 'homeworkDo', component: () => import('@/views/HomeworkDo.vue'), meta: { title: '作业作答', nav: 'learn', tab: 'HOMEWORK' } },
      { path: 'courses', name: 'courses', component: () => import('@/views/Courses.vue'), meta: { title: '全部课程', nav: 'learn' } },
      { path: 'grades', name: 'grades', component: () => import('@/views/Grades.vue'), meta: { title: '我的成绩', nav: 'data' } },
      { path: 'profile', name: 'profile', component: () => import('@/views/Profile.vue'), meta: { title: '我的名片', nav: 'member' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/workbench' }
]

const router = createRouter({ history: createWebHashHistory(), routes })

router.beforeEach((to) => {
  const token = localStorage.getItem('campus_token')
  if (to.meta.public) return true
  if (!token) return { path: '/login', query: { redirect: to.fullPath } }
  return true
})

export default router
