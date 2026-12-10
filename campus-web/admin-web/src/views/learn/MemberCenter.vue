<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { memberCenter, type MemberCenterResp } from '@/api/learnCenter'

const router = useRouter()
const loading = ref(true)
const data = ref<MemberCenterResp | null>(null)

async function load() {
  loading.value = true
  try { data.value = await memberCenter() } finally { loading.value = false }
}
onMounted(load)

const currentLevelRow = computed(() =>
  data.value?.levels?.rows?.find(r => r.level === data.value?.level) || null)

const toNextPoints = computed(() => {
  if (!data.value?.nextNeed) return 0
  return Math.max(0, data.value.nextNeed - data.value.points)
})

function claim(item: { name: string; price: number }) {
  if ((data.value?.points || 0) < item.price) {
    ElMessage.warning(`积分不足，还差 ${item.price - (data.value?.points || 0)} 分`)
    return
  }
  ElMessage.success(`已提交「${item.name}」兑换申请，教练会在 1 个工作日内联系你`)
}
</script>

<template>
  <div v-loading="loading" class="mc">
    <!-- 等级卡 -->
    <section v-if="data" class="hero">
      <div class="hero-bg" />
      <div class="hero-main">
        <div class="hero-icon">{{ data.levelIcon }}</div>
        <div class="hero-txt">
          <div class="hero-name">
            {{ data.levelName }}
            <span class="hero-badge">Lv.{{ data.level }}</span>
          </div>
          <div class="hero-sub">
            {{ data.memberNo || '学员' }}
            <template v-if="data.joinDate"> · {{ data.joinDate }} 入营</template>
            <template v-if="data.rank"> · 全营排名第 {{ data.rank }} 名</template>
          </div>
        </div>
        <div class="hero-points">
          <b>{{ data.points }}</b>
          <span>可用积分</span>
        </div>
      </div>

      <div class="hero-progress">
        <div class="hp-head">
          <span>成长进度</span>
          <span v-if="data.nextNeed">
            再积 <b>{{ toNextPoints }}</b> 分升级「{{ data.nextLevelName }}」
          </span>
          <span v-else>已达最高等级</span>
        </div>
        <div class="hp-bar">
          <div class="hp-fill" :style="{ width: data.toNext + '%' }">
            <span class="hp-knob" />
          </div>
        </div>
        <div class="hp-scale">
          <span>{{ currentLevelRow?.name }}（{{ data.currentBase }} 分）</span>
          <span v-if="data.nextNeed">{{ data.nextLevelName }}（{{ data.nextNeed }} 分）</span>
        </div>
      </div>
    </section>

    <div class="grid">
      <!-- 等级阶梯 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Medal /></el-icon> 等级阶梯</h3>
        <div class="ladder">
          <div v-for="lv in data?.levels?.rows || []" :key="lv.level" class="lad"
               :class="{ cur: lv.level === data?.level, done: lv.level < (data?.level || 0) }">
            <div class="lad-icon">{{ lv.icon }}</div>
            <div class="lad-body">
              <div class="lad-name">{{ lv.name }}</div>
              <div class="lad-need">需 {{ lv.base }} 积分</div>
            </div>
            <el-icon v-if="lv.level === data?.level" class="lad-cur"><LocationFilled /></el-icon>
            <el-icon v-else-if="lv.level < (data?.level || 0)" class="lad-done"><CircleCheckFilled /></el-icon>
          </div>
        </div>
      </section>

      <!-- 权益 -->
      <section class="card span2">
        <h3 class="card-title"><el-icon class="t-ico"><Present /></el-icon> 我的权益</h3>
        <div class="rights">
          <div v-for="r in data?.rights || []" :key="r.name" class="right" :class="{ locked: !r.unlocked }">
            <div class="rt-ico">
              <el-icon :size="17"><component :is="r.icon" /></el-icon>
            </div>
            <div class="rt-body">
              <div class="rt-name">{{ r.name }}</div>
              <div class="rt-state">{{ r.state }}</div>
            </div>
            <el-icon v-if="!r.unlocked" class="rt-lock"><Lock /></el-icon>
          </div>
        </div>
      </section>

      <!-- 成长任务 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Flag /></el-icon> 成长任务</h3>
        <div class="missions">
          <div v-for="m in data?.missions || []" :key="m.name" class="ms">
            <div class="ms-top">
              <span class="ms-name">{{ m.name }}</span>
              <span class="ms-pts">+{{ m.points }}</span>
            </div>
            <div class="ms-desc">{{ m.desc }}</div>
            <div class="ms-state" :class="{ done: m.state === '已完成' }">{{ m.state }}</div>
          </div>
        </div>
      </section>

      <!-- 积分商城 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><ShoppingCart /></el-icon> 积分兑换</h3>
        <div class="shop">
          <div v-for="s in data?.shop || []" :key="s.name" class="sp">
            <div class="sp-ico"><el-icon :size="18"><component :is="s.icon" /></el-icon></div>
            <div class="sp-body">
              <div class="sp-name">{{ s.name }}</div>
              <div class="sp-desc">{{ s.desc }}</div>
            </div>
            <div class="sp-right">
              <div class="sp-price">{{ s.price }}<span>分</span></div>
              <button class="sp-btn" :disabled="(data?.points || 0) < s.price" @click="claim(s)">
                兑换
              </button>
            </div>
          </div>
        </div>
      </section>

      <!-- 排行榜 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Trophy /></el-icon> 积分排行榜</h3>
        <div class="rank">
          <div v-for="r in data?.leaderboard || []" :key="r.userId" class="rk"
               :class="{ me: Number(r.userId) === Number(data?.leaderboard?.find(x => x.realName)?.userId || 0) }">
            <div class="rk-no" :class="'n' + r.rank">{{ r.rank }}</div>
            <div class="rk-name">{{ r.realName || '学员' }}</div>
            <div class="rk-pts">{{ r.points }} 分</div>
          </div>
        </div>
        <div class="rk-foot" @click="router.push('/learn/data')">
          查看我的学习数据 <el-icon><Right /></el-icon>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.mc { display: flex; flex-direction: column; gap: 16px; }

.hero {
  position: relative; overflow: hidden; border-radius: 18px; padding: 24px 28px; color: #fff;
  background: linear-gradient(120deg, #1e1b4b, #4c1d95 55%, #0e7490);
}
.hero-bg {
  position: absolute; inset: 0;
  background: radial-gradient(400px 220px at 90% 0%, rgba(255, 255, 255, .2), transparent 70%);
}
.hero-main { position: relative; display: flex; align-items: center; gap: 16px; }
.hero-icon {
  width: 62px; height: 62px; border-radius: 18px; background: rgba(255, 255, 255, .16);
  display: grid; place-items: center; font-size: 32px; flex: none;
  border: 1px solid rgba(255, 255, 255, .22);
}
.hero-txt { flex: 1; }
.hero-name { font-size: 20px; font-weight: 700; display: flex; align-items: center; gap: 8px; }
.hero-badge {
  font-size: 11px; background: rgba(255, 255, 255, .2); padding: 2px 9px; border-radius: 99px;
  font-weight: 600; letter-spacing: .3px;
}
.hero-sub { font-size: 12px; color: rgba(255, 255, 255, .75); margin-top: 6px; }
.hero-points { text-align: right; }
.hero-points b { font-size: 32px; font-weight: 700; display: block; line-height: 1.1; }
.hero-points span { font-size: 11px; color: rgba(255, 255, 255, .7); }

.hero-progress { position: relative; margin-top: 20px; }
.hp-head {
  display: flex; justify-content: space-between; font-size: 11.5px; color: rgba(255, 255, 255, .8);
}
.hp-head b { color: #fde68a; }
.hp-bar {
  height: 9px; border-radius: 99px; background: rgba(255, 255, 255, .16); margin-top: 8px;
  position: relative; overflow: visible;
}
.hp-fill {
  height: 100%; border-radius: 99px; position: relative;
  background: linear-gradient(90deg, #a5b4fc, #22d3ee); transition: width .45s;
}
.hp-knob {
  position: absolute; right: -5px; top: 50%; transform: translateY(-50%);
  width: 15px; height: 15px; border-radius: 50%; background: #fff;
  box-shadow: 0 0 0 4px rgba(255, 255, 255, .22);
}
.hp-scale {
  display: flex; justify-content: space-between; font-size: 10.5px; color: rgba(255, 255, 255, .6);
  margin-top: 7px;
}

.grid { display: grid; grid-template-columns: 1fr 1.15fr; gap: 16px; align-items: start; }
.span2 { grid-column: span 2; }
@media (max-width: 1180px) { .grid { grid-template-columns: 1fr; } .span2 { grid-column: span 1; } }

.card-title { display: flex; align-items: center; gap: 8px; }
.t-ico { color: var(--c-primary); }

.ladder { display: flex; flex-direction: column; gap: 6px; }
.lad {
  display: flex; align-items: center; gap: 3px; padding: 9px 11px; border-radius: 11px;
  border: 1px solid transparent; transition: all .15s;
}
.lad:hover { background: #fafbff; }
.lad.cur { background: linear-gradient(100deg, #eef2ff, #ecfeff); border-color: #c7d2fe; }
.lad.done { opacity: .72; }
.lad-icon { font-size: 19px; width: 30px; text-align: center; }
.lad-body { flex: 1; }
.lad-name { font-size: 13px; font-weight: 600; }
.lad-need { font-size: 10.5px; color: #94a3b8; }
.lad-cur { color: var(--c-primary); }
.lad-done { color: var(--c-ok); }

.rights { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px; }
.right {
  display: flex; align-items: center; gap: 11px; padding: 12px 14px; border-radius: 12px;
  background: #f8fafc; border: 1px solid #eef2f7; transition: all .15s;
}
.right:hover { border-color: #c7d2fe; background: #f5f7ff; }
.right.locked { opacity: .62; }
.rt-ico {
  width: 34px; height: 34px; border-radius: 10px; background: #eef2ff; color: #4f46e5;
  display: grid; place-items: center; flex: none;
}
.right.locked .rt-ico { background: #f1f5f9; color: #94a3b8; }
.rt-body { flex: 1; min-width: 0; }
.rt-name { font-size: 12.5px; font-weight: 600; }
.rt-state { font-size: 10.5px; color: #94a3b8; margin-top: 2px; }
.right:not(.locked) .rt-state { color: var(--c-ok); }

.missions { display: flex; flex-direction: column; gap: 8px; }
.ms {
  padding: 11px 13px; border-radius: 11px; background: #fafbff; border: 1px solid #eef2f7;
  position: relative;
}
.ms-top { display: flex; align-items: center; justify-content: space-between; }
.ms-name { font-size: 12.5px; font-weight: 600; }
.ms-pts { font-size: 11.5px; color: #d97706; font-weight: 700; }
.ms-desc { font-size: 11px; color: #94a3b8; margin-top: 3px; }
.ms-state {
  position: absolute; right: 12px; bottom: 9px; font-size: 10.5px; color: var(--c-warn);
  background: #fffbeb; padding: 1px 7px; border-radius: 6px;
}
.ms-state.done { color: var(--c-ok); background: #ecfdf5; }

.shop { display: flex; flex-direction: column; gap: 8px; }
.sp {
  display: flex; align-items: center; gap: 11px; padding: 11px 13px; border-radius: 11px;
  border: 1px solid #eef2f7; background: #fff;
}
.sp:hover { border-color: #c7d2fe; }
.sp-ico {
  width: 36px; height: 36px; border-radius: 11px; flex: none; display: grid; place-items: center;
  background: linear-gradient(135deg, #fffbeb, #fef3c7); color: #d97706;
}
.sp-body { flex: 1; min-width: 0; }
.sp-name { font-size: 12.5px; font-weight: 600; }
.sp-desc { font-size: 10.5px; color: #94a3b8; margin-top: 2px; }
.sp-right { text-align: right; flex: none; }
.sp-price { font-size: 13px; font-weight: 700; color: #d97706; }
.sp-price span { font-size: 10px; font-weight: 400; margin-left: 1px; }
.sp-btn {
  margin-top: 4px; height: 25px; padding: 0 11px; border-radius: 7px; cursor: pointer;
  border: 1px solid #fde68a; background: #fffbeb; color: #b45309; font-size: 11.5px; font-weight: 600;
}
.sp-btn:hover:not(:disabled) { background: #fef3c7; }
.sp-btn:disabled { opacity: .45; cursor: not-allowed; }

.rank { display: flex; flex-direction: column; gap: 5px; }
.rk { display: flex; align-items: center; gap: 10px; padding: 8px 10px; border-radius: 10px; }
.rk:nth-child(odd) { background: #fafbfe; }
.rk-no {
  width: 22px; height: 22px; border-radius: 7px; display: grid; place-items: center;
  font-size: 11.5px; font-weight: 700; background: #f1f5f9; color: #64748b; flex: none;
}
.rk-no.n1 { background: linear-gradient(135deg, #fbbf24, #f59e0b); color: #fff; }
.rk-no.n2 { background: linear-gradient(135deg, #cbd5e1, #94a3b8); color: #fff; }
.rk-no.n3 { background: linear-gradient(135deg, #fdba74, #fb923c); color: #fff; }
.rk-name { flex: 1; font-size: 12.5px; }
.rk-pts { font-size: 12.5px; font-weight: 600; color: var(--c-primary); }
.rk-foot {
  margin-top: 10px; padding-top: 10px; border-top: 1px solid #f1f5f9; font-size: 12px;
  color: #94a3b8; display: flex; align-items: center; justify-content: space-between; cursor: pointer;
}
.rk-foot:hover { color: var(--c-primary); }
</style>
