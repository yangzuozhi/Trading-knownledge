<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const user = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

/** 演示账号：密码统一 Admin@2024 */
const DEMO_PWD = 'Admin@2024'
interface DemoAccount {
  username: string
  realName: string
  role: string
  roleName: string
  tag: string
  desc: string
  icon: string
  color: string
}

const demoAccounts: DemoAccount[] = [
  {
    username: 'admin', realName: '平台管理员', role: 'admin', roleName: '系统管理员',
    tag: '全量权限', icon: 'Setting', color: '#6366f1',
    desc: '用户/角色/字典/系统参数，全平台数据看板'
  },
  {
    username: 'auditor', realName: '李审核', role: 'auditor', roleName: '内容审核专家',
    tag: '审核流水线', icon: 'Stamp', color: '#f59e0b',
    desc: '素材待审池、六维打标校验、通过/驳回留痕'
  },
  {
    username: 'coach01', realName: '王教练', role: 'coach', roleName: '创业教练',
    tag: '创作中心', icon: 'MagicStick', color: '#10b981',
    desc: '智能体按素材生成教材建议，人工精审后入库'
  },
  {
    username: 'teacher01', realName: '张讲师', role: 'teacher', roleName: '课程讲师',
    tag: '教材编排', icon: 'Notebook', color: '#3b82f6',
    desc: '六维分类教材库、章节编排、录课与数字人配置'
  },
  {
    username: 'talent01', realName: '刘同学', role: 'talent', roleName: '创业学员',
    tag: '学员视图', icon: 'Reading', color: '#a855f7',
    desc: '学习闯关路径、积分排行、考试与我的教材'
  },
  {
    username: 'traffic01', realName: '陈运营', role: 'traffic', roleName: '流量运营',
    tag: '流量内容', icon: 'Promotion', color: '#ec4899',
    desc: '私域/公域流量类教材生产与分发数据'
  },
  {
    username: 'decision01', realName: '赵决策', role: 'decision', roleName: '决策者',
    tag: '经营看板', icon: 'DataAnalysis', color: '#0ea5e9',
    desc: '学习转化、素材供给、团队积分等经营指标'
  }
]

async function doLogin(username: string, password: string) {
  loading.value = true
  try {
    await user.login(username, password)
    ElMessage.success(`登录成功，欢迎 ${username}`)
    // 三端合一：只带学习权限的账号直接进学习端，其余进工作端
    const onlyLearn = user.hasPerm('learn:study')
      && !['material:audit', 'material:upload', 'user:manage', 'teach:all'].some((p) => user.hasPerm(p))
    const fallback = onlyLearn ? '/learn/workbench' : '/workbench'
    router.push((route.query.redirect as string) || fallback)
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    await doLogin(form.username, form.password)
  })
}

/** 一键登录：直接带演示密码登录 */
function quickLogin(acc: DemoAccount) {
  form.username = acc.username
  form.password = DEMO_PWD
  doLogin(acc.username, DEMO_PWD)
}
</script>

<template>
  <div class="login-page">
    <div class="brand-panel">
      <div class="brand-inner">
        <div class="logo">创</div>
        <h1>训练营知识库<br />管理平台</h1>
        <p class="slogan">双库三端 · 六维分类 · 人机协同</p>
        <ul class="feature-list">
          <li><el-icon><UploadFilled /></el-icon> 原始素材统一汇聚与分片上传</li>
          <li><el-icon><Stamp /></el-icon> 审核状态机全流程留痕</li>
          <li><el-icon><Notebook /></el-icon> 道法术器势心六维教材编排</li>
          <li><el-icon><MagicStick /></el-icon> 智能体建议 + 人工精审确认</li>
        </ul>
      </div>
    </div>

    <div class="form-panel">
      <div class="form-wrap">
        <div class="form-box">
          <h2>统一登录入口</h2>
          <p class="sub">运营端 / 教学端 / 学员端 同一账号体系，按角色进入各自工作台</p>
          <el-form ref="formRef" :model="form" :rules="rules" size="large" @keyup.enter="submit">
            <el-form-item prop="username">
              <el-input v-model="form.username" placeholder="用户名" :prefix-icon="'User'" />
            </el-form-item>
            <el-form-item prop="password">
              <el-input v-model="form.password" type="password" show-password
                        placeholder="密码" :prefix-icon="'Lock'" />
            </el-form-item>
            <el-button type="primary" class="submit" :loading="loading" @click="submit">
              登录
            </el-button>
            <div class="reg-entry">
              还没有账号？<el-button link type="primary" @click="router.push('/register')">立即注册成为会员</el-button>
            </div>
          </el-form>
        </div>

        <div class="demo-block">
          <div class="demo-head">
            <span class="demo-title">演示账号 · 点击卡片一键登录</span>
            <span class="demo-pwd">统一密码 {{ DEMO_PWD }}</span>
          </div>
          <div class="demo-grid">
            <div v-for="a in demoAccounts" :key="a.username" class="demo-card"
                 :class="{ disabled: loading }" @click="!loading && quickLogin(a)">
              <div class="dc-top">
                <div class="dc-avatar" :style="{ background: a.color }">
                  <el-icon><component :is="a.icon" /></el-icon>
                </div>
                <div class="dc-id">
                  <div class="dc-name">{{ a.realName }}</div>
                  <div class="dc-user">{{ a.username }}</div>
                </div>
              </div>
              <div class="dc-role">
                <span class="dc-role-name">{{ a.roleName }}</span>
                <span class="dc-tag" :style="{ color: a.color, borderColor: a.color + '55', background: a.color + '12' }">
                  {{ a.tag }}
                </span>
              </div>
              <div class="dc-desc">{{ a.desc }}</div>
            </div>
          </div>
          <p class="hint">演示环境密码统一为 Admin@2024，正式上线请重置全部账号密码并关闭本区块</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.reg-entry { font-size: 12px; color: var(--c-text-sub); text-align: center; margin-top: 8px; padding: 0; }
.reg-entry :deep(.el-button) { font-size: 12px; padding: 0 2px; vertical-align: baseline; }

.login-page { display: grid; grid-template-columns: 1fr 1.25fr; height: 100vh; }
.brand-panel {
  background: linear-gradient(135deg, #0f172a 0%, #312e81 100%);
  color: #e2e8f0; display: grid; place-items: center; padding: 40px;
}
.brand-inner { max-width: 420px; }
.logo {
  width: 52px; height: 52px; border-radius: 12px; background: var(--c-primary);
  display: grid; place-items: center; font-size: 24px; font-weight: 700; color: #fff;
  margin-bottom: 24px;
}
h1 { font-size: 30px; line-height: 1.4; margin: 0 0 12px; color: #f8fafc; }
.slogan { color: #a5b4fc; font-size: 14px; margin: 0 0 32px; letter-spacing: 1px; }
.feature-list { list-style: none; padding: 0; margin: 0; display: grid; gap: 14px; }
.feature-list li { display: flex; align-items: center; gap: 10px; font-size: 14px; color: #cbd5e1; }

.form-panel {
  background: #fff; display: grid; place-items: center;
  padding: 32px 48px; overflow-y: auto;
}
.form-wrap { width: 100%; max-width: 620px; }
.form-box { max-width: 380px; }
h2 { font-size: 22px; margin: 0 0 6px; }
.sub { color: var(--c-text-sub); font-size: 13px; margin: 0 0 24px; }
.submit { width: 100%; margin-top: 6px; }

.demo-block { margin-top: 28px; border-top: 1px dashed #e5e7eb; padding-top: 20px; }
.demo-head { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 14px; }
.demo-title { font-size: 14px; font-weight: 600; color: #111827; }
.demo-pwd {
  font-size: 12px; color: #6b7280; background: #f3f4f6;
  padding: 2px 8px; border-radius: 4px; font-family: ui-monospace, Menlo, monospace;
}
.demo-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(276px, 1fr)); gap: 12px; }
.demo-card {
  border: 1px solid #e5e7eb; border-radius: 10px; padding: 12px 14px;
  cursor: pointer; transition: all .18s ease; background: #fff;
}
.demo-card:hover {
  border-color: var(--c-primary); box-shadow: 0 6px 18px rgba(79, 70, 229, .12);
  transform: translateY(-2px);
}
.demo-card.disabled { opacity: .55; cursor: not-allowed; transform: none; box-shadow: none; }
.dc-top { display: flex; align-items: center; gap: 10px; }
.dc-avatar {
  width: 34px; height: 34px; border-radius: 9px; display: grid; place-items: center;
  color: #fff; font-size: 17px; flex: none;
}
.dc-id { min-width: 0; }
.dc-name { font-size: 14px; font-weight: 600; color: #111827; line-height: 1.3; }
.dc-user { font-size: 11px; color: #9ca3af; font-family: ui-monospace, Menlo, monospace; }
.dc-role { display: flex; align-items: center; gap: 6px; margin: 9px 0 6px; }
.dc-role-name { font-size: 12px; color: #374151; font-weight: 500; }
.dc-tag { font-size: 11px; padding: 1px 6px; border-radius: 4px; border: 1px solid transparent; }
.dc-desc { font-size: 12px; color: #6b7280; line-height: 1.5; }
.hint { margin-top: 16px; font-size: 12px; color: #9ca3af; }

@media (max-width: 1100px) {
  .login-page { grid-template-columns: 1fr; height: auto; min-height: 100vh; }
  .brand-panel { display: none; }
  .form-panel { padding: 28px 20px; }
  .form-box { max-width: none; }
}
</style>
