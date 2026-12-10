<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import { myProfile, type MeResp } from '@/api/learn'
import { TEAM_LABELS } from '@/utils/format'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const user = useUserStore()
const loading = ref(true)
const me = ref<MeResp | null>(null)

const medal = (i: number) => (i === 0 ? '🥇' : i === 1 ? '🥈' : i === 2 ? '🥉' : `${i + 1}`)

async function load() {
  loading.value = true
  try { me.value = await myProfile() } finally { loading.value = false }
}

async function logout() {
  await ElMessageBox.confirm('确认退出学习端？', '提示', { type: 'warning' })
  user.logout()
  router.push('/login')
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="profile">
    <!-- 名片 -->
    <section class="hero">
      <div class="ava">{{ (me?.realName || user.realName || '学').slice(0, 1) }}</div>
      <div class="hero-body">
        <div class="h-name">{{ me?.realName || user.realName }}</div>
        <div class="h-sub">
          <el-tag size="small" effect="dark" round type="primary">{{ TEAM_LABELS[me?.teamCode || ''] || '学员' }}</el-tag>
          <span v-if="me?.company">· {{ me.company }}</span>
          <span v-if="me?.position">· {{ me.position }}</span>
        </div>
        <div class="h-line">{{ me?.headline || '在这里记录你的学习成长轨迹' }}</div>
      </div>
      <div class="hero-right">
        <div class="hr-item">
          <b>{{ me?.points ?? 0 }}</b>
          <span>学习积分</span>
        </div>
        <div class="hr-item">
          <b>{{ me?.rank ? '第 ' + me.rank : '—' }}</b>
          <span>积分排名</span>
        </div>
      </div>
    </section>

    <div class="cols">
      <!-- 积分排行榜 -->
      <section class="card">
        <h3 class="card-title"><el-icon><Trophy /></el-icon> 积分排行榜 TOP 10</h3>
        <div v-if="me?.leaderboard?.length" class="rank">
          <div v-for="(r, i) in me.leaderboard" :key="r.userId" class="rk"
               :class="{ self: r.userId === user.userId, top3: i < 3 }">
            <div class="rk-no">{{ medal(i) }}</div>
            <div class="rk-name">{{ r.userName || '学员 ' + r.userId }}</div>
            <div class="rk-bar">
              <div class="rk-fill" :style="{ width: Math.min(100, ((r.points || 0) / (me.leaderboard[0]?.points || 1)) * 100) + '%' }" />
            </div>
            <div class="rk-pts">{{ r.points || 0 }}</div>
          </div>
        </div>
        <el-empty v-else description="暂无积分记录" :image-size="70" />
      </section>

      <!-- 学习记录 / 设置 -->
      <aside class="side">
        <section class="card">
          <h3 class="card-title"><el-icon><DataLine /></el-icon> 我的学习</h3>
          <div class="rows">
            <div class="row" @click="router.push('/learn/courses')">
              <el-icon><Reading /></el-icon><span>我的课程</span>
              <el-icon class="chev"><ArrowRight /></el-icon>
            </div>
            <div class="row" @click="router.push('/learn/center?tab=HOMEWORK')">
              <el-icon><EditPen /></el-icon><span>我的作业</span>
              <el-icon class="chev"><ArrowRight /></el-icon>
            </div>
            <div class="row" @click="router.push('/learn/grades')">
              <el-icon><TrendCharts /></el-icon><span>我的成绩</span>
              <el-icon class="chev"><ArrowRight /></el-icon>
            </div>
          </div>
        </section>

        <section class="card">
          <h3 class="card-title"><el-icon><Setting /></el-icon> 账号</h3>
          <div class="rows">
            <div class="row">
              <el-icon><User /></el-icon>
              <span>登录账号</span>
              <b class="row-val">{{ user.role ? '学员' : '—' }}</b>
            </div>
            <div class="row danger" @click="logout">
              <el-icon><SwitchButton /></el-icon><span>退出登录</span>
            </div>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.profile { display: flex; flex-direction: column; gap: 16px; }

.hero {
  display: flex; align-items: center; gap: 18px; padding: 24px 26px; border-radius: 18px; color: #fff;
  background: linear-gradient(115deg, #4338ca, #6d28d9 58%, #0e7490);
  position: relative; overflow: hidden;
}
.hero::after {
  content: ''; position: absolute; inset: 0;
  background: radial-gradient(400px 240px at 92% 0%, rgba(255, 255, 255, .22), transparent 70%);
}
.ava {
  width: 62px; height: 62px; border-radius: 18px; flex: none; display: grid; place-items: center;
  font-size: 25px; font-weight: 700; background: rgba(255, 255, 255, .2);
  border: 1px solid rgba(255, 255, 255, .35);
}
.hero-body { flex: 1; min-width: 0; position: relative; z-index: 1; }
.h-name { font-size: 21px; font-weight: 700; }
.h-sub { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: rgba(255, 255, 255, .88); margin-top: 6px; }
.h-line { font-size: 12.5px; color: rgba(255, 255, 255, .8); margin-top: 7px; }
.hero-right { display: flex; gap: 26px; position: relative; z-index: 1; }
.hr-item { text-align: center; }
.hr-item b { display: block; font-size: 22px; font-weight: 800; }
.hr-item span { font-size: 11px; color: rgba(255, 255, 255, .78); }

.cols { display: grid; grid-template-columns: 1fr 340px; gap: 16px; align-items: start; }
.side { display: flex; flex-direction: column; gap: 14px; }

.rank { display: flex; flex-direction: column; gap: 7px; }
.rk {
  display: grid; grid-template-columns: 30px 110px 1fr 46px; align-items: center; gap: 10px;
  padding: 8px 8px; border-radius: 9px;
}
.rk.self { background: #eef2ff; }
.rk-no { font-size: 12.5px; font-weight: 700; color: #94a3b8; text-align: center; }
.rk.top3 .rk-no { font-size: 15px; }
.rk-name { font-size: 12.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.rk-bar { height: 7px; background: #f1f5f9; border-radius: 99px; overflow: hidden; }
.rk-fill { height: 100%; border-radius: 99px; background: linear-gradient(90deg, #818cf8, #06b6d4); }
.rk-pts { font-size: 12px; color: #64748b; text-align: right; }

.rows { display: flex; flex-direction: column; }
.row {
  display: flex; align-items: center; gap: 10px; padding: 11px 8px; border-radius: 9px;
  font-size: 13px; color: #334155; cursor: pointer; border-bottom: 1px solid #f4f6fa;
}
.row:last-child { border-bottom: 0; }
.row:hover { background: #fafbff; }
.row-val { margin-left: auto; font-size: 12px; color: #94a3b8; font-weight: 500; }
.chev { margin-left: auto; color: #cbd5e1; font-size: 12px; }
.row.danger { color: #ef4444; }
</style>
