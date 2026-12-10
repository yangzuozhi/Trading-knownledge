import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'

/**
 * 统一门户：运营端 + 教学端 + 学习端 三端合一（单应用 / 单登录 / 单域名）。
 *  - 运营端（/workbench、/libraries、/audit…）  权限 material:* / user:manage
 *  - 教学端（/teacher-studio、/prep、/teach…）   权限 teach:all
 *  - 学习端（/learn/*）                          权限 learn:study
 * 侧栏按权限自动聚合，学员账号只看到学习端，教练看到教学端，管理员可全部切换。
 */

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { public: true } },
  { path: '/register', name: 'register', component: () => import('@/views/Register.vue'), meta: { public: true } },
  {
    path: '/',
    component: () => import('@/layout/MainLayout.vue'),
    redirect: '/workbench',
    children: [
      { path: 'workbench', name: 'workbench', component: () => import('@/views/MyWorkbench.vue'),
        meta: { title: '我的工作台', icon: 'HomeFilled' } },
      { path: 'dashboard', name: 'dashboard', component: () => import('@/views/Dashboard.vue'),
        meta: { title: '数据看板', perm: 'material:audit', icon: 'DataLine' } },
      { path: 'libraries', name: 'libraries', component: () => import('@/views/MaterialLibrary.vue'),
        meta: { title: '素材库', perm: 'material:upload', icon: 'FolderOpened' } },
      { path: 'libraries/:id', name: 'libraryDetail', component: () => import('@/views/MaterialLibraryDetail.vue'),
        meta: { title: '素材列表', perm: 'material:upload', icon: 'Files' } },
      { path: 'materials', name: 'materials', component: () => import('@/views/MaterialUpload.vue'),
        meta: { title: '素材上传', perm: 'material:upload', icon: 'UploadFilled' } },
      { path: 'my-materials', name: 'myMaterials', component: () => import('@/views/MyMaterials.vue'),
        meta: { title: '我的上传', perm: 'material:upload', icon: 'Files' } },
      { path: 'audit', name: 'audit', component: () => import('@/views/AuditWorkbench.vue'),
        meta: { title: '审核工作台', perm: 'material:audit', icon: 'Stamp' } },
      { path: 'textbooks', name: 'textbooks', component: () => import('@/views/TextbookManage.vue'),
        meta: { title: '教材库', icon: 'Notebook' } },
      { path: 'teacher-studio', name: 'teacherStudio', component: () => import('@/views/TeacherStudio.vue'),
        meta: { title: '教练端 / 讲师端', perm: 'teach:all', icon: 'Reading' } },
      { path: 'prep', name: 'prep', component: () => import('@/views/PrepCenter.vue'),
        meta: { title: '备课中心', perm: 'teach:all', icon: 'Reading' } },
      { path: 'teach', name: 'teach', component: () => import('@/views/TeachSystem.vue'),
        meta: { title: '授课系统', perm: 'teach:all', icon: 'Calendar' } },
      { path: 'record', name: 'record', component: () => import('@/views/RecordSystem.vue'),
        meta: { title: '录课系统', perm: 'teach:all', icon: 'VideoCamera' } },
      { path: 'homework-review', name: 'homeworkReview', component: () => import('@/views/HomeworkReview.vue'),
        meta: { title: '作业批改台', perm: 'teach:all', icon: 'EditPen' } },
      { path: 'ai-settings', name: 'aiSettings', component: () => import('@/views/AiSettings.vue'),
        meta: { title: 'AI 批改设置', perm: 'user:manage', icon: 'MagicStick' } },
      { path: 'creation', name: 'creation', component: () => import('@/views/CreationCenter.vue'),
        meta: { title: '智能体创作', perm: 'teach:all', icon: 'MagicStick' } },
      { path: 'studio', name: 'studio', component: () => import('@/views/CreationStudio.vue'),
        meta: { title: '创作工坊', perm: 'teach:all', icon: 'Microphone' } },
      { path: 'studio/works', name: 'studioWorks', component: () => import('@/views/CreationWorks.vue'),
        meta: { title: '作品库', perm: 'teach:all', icon: 'Film' } },
      { path: 'agent-tasks', name: 'agentTasks', component: () => import('@/views/AgentTask.vue'),
        meta: { title: '智能体建议', perm: 'material:audit', icon: 'MagicStick' } },
      { path: 'data-center', name: 'dataCenter', component: () => import('@/views/DataCenter.vue'),
        meta: { title: '数据报表', icon: 'Histogram' } },
      { path: 'member-center', name: 'memberCenterHome', component: () => import('@/views/MemberHome.vue'),
        meta: { title: '会员主页', icon: 'Avatar' } },
      { path: 'member-center/me', name: 'myMemberCard', component: () => import('@/views/MemberIntro.vue'),
        meta: { title: '我的名片', icon: 'Postcard' } },
      { path: 'member-center/:id', name: 'memberIntro', component: () => import('@/views/MemberIntro.vue'),
        meta: { title: '会员简介', icon: 'Postcard' } },
      { path: 'member-center/:id/detail', name: 'memberDetail', component: () => import('@/views/MemberDetail.vue'),
        meta: { title: '会员详情', icon: 'Document' } },
      { path: 'members', name: 'members', component: () => import('@/views/MemberCenter.vue'),
        meta: { title: '会员管理', perm: 'member:manage', icon: 'Avatar' } },
      { path: 'users', name: 'users', component: () => import('@/views/UserManage.vue'),
        meta: { title: '用户管理', perm: 'user:manage', icon: 'User' } },
      { path: 'member-fields', name: 'memberFields', component: () => import('@/views/MemberFields.vue'),
        meta: { title: '会员字段管理', perm: 'member:manage', icon: 'SetUp' } },
      { path: 'profile', name: 'profile', component: () => import('@/views/Profile.vue'),
        meta: { title: '我的中心', icon: 'UserFilled' } }
    ]
  },
  {
    path: '/learn',
    component: () => import('@/layout/LearnLayout.vue'),
    redirect: '/learn/workbench',
    meta: { perm: 'learn:study' },
    children: [
      { path: 'workbench', name: 'learnWorkbench', component: () => import('@/views/learn/Workbench.vue'),
        meta: { title: '工作台', nav: 'workbench', perm: 'learn:study' } },
      { path: 'center', name: 'learnCenter', component: () => import('@/views/learn/LearnCenter.vue'),
        meta: { title: '学习中心', nav: 'learn', perm: 'learn:study' } },
      { path: 'notes', name: 'learnNotes', component: () => import('@/views/learn/Notes.vue'),
        meta: { title: '我的笔记', nav: 'learn', perm: 'learn:study' } },
      { path: 'data', name: 'learnData', component: () => import('@/views/learn/DataCenter.vue'),
        meta: { title: '数据中心', nav: 'data', perm: 'learn:study' } },
      { path: 'member', name: 'learnMember', component: () => import('@/views/learn/MemberCenter.vue'),
        meta: { title: '会员中心', nav: 'member', perm: 'learn:study' } },
      { path: 'settings', name: 'learnSettings', component: () => import('@/views/learn/Settings.vue'),
        meta: { title: '设置中心', nav: 'settings', perm: 'learn:study' } },
      // 沉浸页：不进侧栏，从任务卡/作业卡进入
      { path: 'study/:id', name: 'learnStudy', component: () => import('@/views/learn/Study.vue'),
        meta: { title: '学习中', nav: 'learn', perm: 'learn:study' } },
      { path: 'homeworks/:id', name: 'learnHomeworkDo', component: () => import('@/views/learn/HomeworkDo.vue'),
        meta: { title: '作业作答', nav: 'learn', tab: 'HOMEWORK', perm: 'learn:study' } },
      { path: 'courses', name: 'learnCourses', component: () => import('@/views/learn/Courses.vue'),
        meta: { title: '全部课程', nav: 'learn', perm: 'learn:study' } },
      { path: 'grades', name: 'learnGrades', component: () => import('@/views/learn/Grades.vue'),
        meta: { title: '我的成绩', nav: 'data', perm: 'learn:study' } },
      { path: 'profile', name: 'learnProfile', component: () => import('@/views/learn/Profile.vue'),
        meta: { title: '我的名片', nav: 'member', perm: 'learn:study' } }
    ]
  },
  { path: '/404', name: 'notFound', component: () => import('@/views/NotFound.vue'), meta: { public: true } },
  { path: '/:pathMatch(.*)*', redirect: '/404' }
]

const router = createRouter({ history: createWebHashHistory(), routes })

router.beforeEach((to) => {
  const token = localStorage.getItem('campus_token')
  if (to.meta.public) return true
  if (!token) return { path: '/login', query: { redirect: to.fullPath } }
  const need = to.meta.perm as string | undefined
  if (need) {
    const perms: string[] = JSON.parse(localStorage.getItem('campus_perms') || '[]')
    if (!perms.includes(need)) {
      // 学员误入运营/教学端 → 回学习端；其余越权 → 404
      const onlyLearn = perms.includes('learn:study')
      const hasWork = ['material:audit', 'material:upload', 'user:manage', 'teach:all'].some((p) => perms.includes(p))
      if (onlyLearn && !hasWork) return { path: '/learn/workbench' }
      return { path: '/404' }
    }
  }
  return true
})

export default router
