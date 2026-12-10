<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const user = useUserStore()

const form = reactive({ username: '', password: '' })
const loading = ref(false)

const DEMO = [
  { u: 'talent01', label: '人才团学员', desc: '完整体验学习 / 作业 / 成绩' },
  { u: 'traffic01', label: '流量团学员', desc: '看另一份学习数据' }
]

function fill(u: string) {
  form.username = u
  form.password = 'Admin@2024'
}

async function submit() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  loading.value = true
  try {
    const data = await user.doLogin(form.username.trim(), form.password)
    if (!(data.perms || []).includes('learn:study')) {
      user.logout()
      ElMessage.error('该账号不是学员账号，无法进入学习端（请用 talent01 / traffic01 登录）')
      return
    }
    ElMessage.success(`欢迎回来，${data.realName}`)
    router.push((route.query.redirect as string) || '/home')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <div class="bg-orb o1" />
    <div class="bg-orb o2" />

    <div class="panel">
      <!-- 左：品牌 -->
      <section class="brand-side">
        <div class="logo">学</div>
        <h1 class="bt">创业训练营<br />学习空间</h1>
        <p class="bd">
          教材在线学、章节逐关过、作业交给 AI 初评、老师复核给分。<br />
          你的每一次学习都会沉淀成进度、积分与能力成长记录。
        </p>
        <ul class="feats">
          <li><el-icon><Reading /></el-icon> 教材逐章学习，进度自动保存</li>
          <li><el-icon><EditPen /></el-icon> 作业在线作答，提交即得 AI 反馈</li>
          <li><el-icon><Trophy /></el-icon> 积分与排名，学得越多排得越前</li>
        </ul>
      </section>

      <!-- 右：登录 -->
      <section class="form-side">
        <h2 class="ft">学员登录</h2>
        <p class="fs">使用平台下发的学员账号进入学习端</p>

        <el-form label-position="top" class="form" @submit.prevent="submit">
          <el-form-item label="账号">
            <el-input v-model="form.username" size="large" placeholder="如 talent01" :prefix-icon="'User'" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" type="password" size="large" show-password
                      placeholder="请输入密码" :prefix-icon="'Lock'" @keydown.enter="submit" />
          </el-form-item>
          <button class="btn-primary submit" type="button" :disabled="loading" @click="submit">
            <el-icon v-if="loading" class="is-loading"><Loading /></el-icon>
            {{ loading ? '登录中…' : '进入学习空间' }}
          </button>
        </el-form>

        <div class="demo">
          <div class="demo-t">演示账号（密码 Admin@2024）</div>
          <div class="demo-list">
            <button v-for="d in DEMO" :key="d.u" class="demo-item" type="button" @click="fill(d.u)">
              <span class="d-u">{{ d.u }}</span>
              <span class="d-l">{{ d.label }}</span>
            </button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login {
  height: 100%; display: grid; place-items: center; position: relative; overflow: hidden;
  background: radial-gradient(1200px 600px at 15% 0%, #eef2ff, #f6f7fb 55%, #f0fdfa);
}
.bg-orb { position: absolute; border-radius: 50%; filter: blur(70px); opacity: .5; }
.o1 { width: 420px; height: 420px; background: #c7d2fe; left: -120px; top: -140px; }
.o2 { width: 380px; height: 380px; background: #a5f3fc; right: -110px; bottom: -130px; }

.panel {
  position: relative; width: 960px; max-width: calc(100% - 40px); min-height: 540px;
  background: #fff; border-radius: 24px; box-shadow: 0 30px 80px -40px rgba(15, 23, 42, .35);
  display: grid; grid-template-columns: 1.05fr 1fr; overflow: hidden; border: 1px solid #fff;
}

.brand-side {
  padding: 42px 40px; color: #fff; position: relative;
  background: linear-gradient(150deg, #4338ca, #6d28d9 55%, #0891b2);
}
.brand-side::after {
  content: ''; position: absolute; inset: 0;
  background: radial-gradient(360px 240px at 90% 100%, rgba(255, 255, 255, .18), transparent 70%);
}
.logo {
  width: 46px; height: 46px; border-radius: 13px; display: grid; place-items: center;
  background: rgba(255, 255, 255, .18); font-size: 22px; font-weight: 700;
  border: 1px solid rgba(255, 255, 255, .3);
}
.bt { font-size: 30px; line-height: 1.32; margin: 22px 0 12px; font-weight: 700; letter-spacing: .5px; }
.bd { font-size: 13px; line-height: 1.85; color: rgba(255, 255, 255, .84); margin: 0 0 26px; }
.feats { list-style: none; padding: 0; margin: 0; display: flex; flex-direction: column; gap: 12px; }
.feats li { display: flex; align-items: center; gap: 9px; font-size: 12.8px; color: rgba(255, 255, 255, .92); }

.form-side { padding: 46px 44px; display: flex; flex-direction: column; justify-content: center; }
.ft { font-size: 22px; font-weight: 700; margin: 0; }
.fs { font-size: 12.8px; color: var(--c-text-sub); margin: 6px 0 22px; }
.form :deep(.el-form-item__label) { font-size: 12.5px; color: #475569; padding-bottom: 4px; }
.submit { width: 100%; height: 42px; justify-content: center; margin-top: 4px; font-size: 14px; }

.demo { margin-top: 26px; border-top: 1px dashed var(--c-border); padding-top: 16px; }
.demo-t { font-size: 11.5px; color: #94a3b8; margin-bottom: 8px; }
.demo-list { display: flex; gap: 8px; }
.demo-item {
  flex: 1; text-align: left; padding: 8px 10px; border-radius: 10px; cursor: pointer;
  border: 1px solid var(--c-border); background: #fafbff; transition: all .15s;
}
.demo-item:hover { border-color: var(--c-primary); background: #f5f3ff; }
.d-u { display: block; font-size: 12.5px; font-weight: 600; color: var(--c-primary); }
.d-l { display: block; font-size: 10.5px; color: #94a3b8; margin-top: 1px; }
</style>
