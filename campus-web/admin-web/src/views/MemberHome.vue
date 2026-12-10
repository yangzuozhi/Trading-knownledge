<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  memberCards, memberCenterFilters, memberHome,
  type MemberCard, type MemberFilters, type MemberHomeData
} from '@/api/memberCenter'

const router = useRouter()
const loading = ref(false)
const home = ref<MemberHomeData | null>(null)
const filters = ref<MemberFilters>({ teams: [], levels: [], stages: [], industries: [] })
const cards = ref<MemberCard[]>([])
const total = ref(0)
const query = reactive({ keyword: '', teamCode: '', industry: '', stage: '', level: '', page: 1, size: 12 })

const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}
const teamColor = (c?: string) => TEAM_COLORS[c ?? ''] ?? '#64748b'
const initial = (m: MemberCard) => (m.nickname || m.realName || '?').slice(0, 1)
const teamMax = computed(() => Math.max(1, ...(home.value?.teamDistribution ?? []).map((t) => Number(t.cnt))))

async function load() {
  loading.value = true
  try {
    const res = await memberCards({ ...query })
    cards.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function resetQuery() {
  Object.assign(query, { keyword: '', teamCode: '', industry: '', stage: '', level: '', page: 1 })
  load()
}

function pickTeam(code: string) {
  query.teamCode = query.teamCode === code ? '' : code
  search()
}

onMounted(async () => {
  const [h, f] = await Promise.all([memberHome(), memberCenterFilters()])
  home.value = h
  filters.value = f
  await load()
})
</script>

<template>
  <div class="mc-home">
    <!-- 概览条 -->
    <PageBack style="margin-bottom: 10px" />
    <div class="page-card hero">
      <div class="hero-main">
        <div class="hero-title-row">
          <h3 class="page-title">会员主页</h3>
          <el-tag size="small" effect="plain" type="success">五团会员 · 统一档案</el-tag>
        </div>
        <p class="page-desc">
          教练、讲师、人才、流量、决策五个团的成员统一以会员身份管理。在这里按团、行业、创业阶段检索会员名片，
          点击进入会员简介或完整档案。
        </p>
        <div class="kpis">
          <div v-for="k in [
            { label: '会员总数', value: home?.stats.total ?? 0, unit: '人' },
            { label: '在册活跃', value: home?.stats.active ?? 0, unit: '人' },
            { label: '本月新增', value: home?.stats.monthNew ?? 0, unit: '人' },
            { label: '覆盖行业', value: home?.stats.industryCount ?? 0, unit: '个' },
            { label: '推荐名片', value: home?.stats.featuredCount ?? 0, unit: '位' },
            { label: '累计积分', value: home?.stats.points ?? 0, unit: '分' }
          ]" :key="k.label" class="kpi">
            <div class="kpi-val">{{ k.value }}<span class="kpi-unit">{{ k.unit }}</span></div>
            <div class="kpi-label">{{ k.label }}</div>
          </div>
        </div>
      </div>
      <div class="hero-actions">
        <el-button type="primary" :icon="'Postcard'" @click="router.push('/member-center/me')">我的名片</el-button>
        <el-button :icon="'User'" @click="router.push('/members')">会员管理</el-button>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="17">
        <!-- 筛选 -->
        <div class="page-card filter-bar">
          <el-input v-model="query.keyword" placeholder="搜索姓名 / 昵称 / 头衔 / 公司 / 擅长领域 / 标签"
                    :prefix-icon="'Search'" clearable style="width: 320px" @keyup.enter="search" />
          <el-select v-model="query.teamCode" placeholder="所属团" clearable style="width: 120px" @change="search">
            <el-option v-for="t in filters.teams" :key="t.code" :label="t.name" :value="t.code" />
          </el-select>
          <el-select v-model="query.industry" placeholder="行业" clearable style="width: 150px" @change="search">
            <el-option v-for="i in filters.industries" :key="i.industry" :label="`${i.industry}（${i.cnt}）`"
                       :value="i.industry" />
          </el-select>
          <el-select v-model="query.stage" placeholder="创业阶段" clearable style="width: 130px" @change="search">
            <el-option v-for="s in filters.stages" :key="s.code" :label="s.name" :value="s.code" />
          </el-select>
          <el-select v-model="query.level" placeholder="会员等级" clearable style="width: 120px" @change="search">
            <el-option v-for="l in filters.levels" :key="l.code" :label="l.name" :value="l.code" />
          </el-select>
          <el-button type="primary" @click="search">搜索</el-button>
          <el-button text @click="resetQuery">重置</el-button>
          <span class="filter-total">共 {{ total }} 位会员</span>
        </div>

        <!-- 名片墙 -->
        <div v-loading="loading" class="card-wall">
          <div v-for="m in cards" :key="m.id" class="mcard" @click="router.push(`/member-center/${m.id}`)">
            <div class="mcard-top" :style="{ background: `linear-gradient(135deg, ${teamColor(m.teamCode)}22, ${teamColor(m.teamCode)}08)` }">
              <div class="av" :style="{ background: teamColor(m.teamCode) }">
                <img v-if="m.avatar" :src="m.avatar" alt="" />
                <span v-else>{{ initial(m) }}</span>
              </div>
              <div class="mcard-id">
                <div class="nm">
                  {{ m.realName }}
                  <span v-if="m.nickname" class="nick">@{{ m.nickname }}</span>
                </div>
                <div class="tt">{{ m.title || m.position || '—' }}</div>
              </div>
              <el-tag v-if="m.featured" size="small" type="warning" effect="dark" class="feat">推荐</el-tag>
            </div>
            <div class="mcard-body">
              <div class="headline">{{ m.headline || '这位会员还没有写一句话介绍' }}</div>
              <div class="mcard-tags">
                <el-tag size="small" :style="{ color: teamColor(m.teamCode), borderColor: teamColor(m.teamCode) + '55', background: teamColor(m.teamCode) + '12' }"
                        effect="plain">{{ m.teamName }}</el-tag>
                <el-tag v-if="m.industry" size="small" type="info" effect="plain">{{ m.industry }}</el-tag>
                <el-tag v-if="m.stageName" size="small" type="info" effect="plain">{{ m.stageName }}</el-tag>
                <el-tag v-if="m.level !== 'normal'" size="small" type="warning" effect="plain">{{ m.levelName }}</el-tag>
              </div>
              <div class="mcard-meta">
                <span v-if="m.company">{{ m.company }}</span>
                <span v-if="m.city">· {{ m.city }}</span>
              </div>
              <div class="mcard-foot">
                <span class="stat"><el-icon><View /></el-icon>{{ m.viewCount ?? 0 }}</span>
                <span class="stat"><el-icon><Calendar /></el-icon>{{ m.joinDate || '—' }} 加入</span>
                <span class="go">简介 →</span>
              </div>
            </div>
          </div>
          <el-empty v-if="!loading && !cards.length" description="没有符合条件的会员" style="width: 100%" />
        </div>

        <div class="pager">
          <el-pagination background layout="prev, pager, next, total" :total="total"
                         :page-size="query.size" :current-page="query.page"
                         @current-change="(p: number) => { query.page = p; load() }" />
        </div>
      </el-col>

      <el-col :span="7">
        <!-- 五团分布 -->
        <div class="page-card side">
          <h4>五团分布</h4>
          <div v-for="t in home?.teamDistribution ?? []" :key="t.teamCode" class="team-row"
               :class="{ on: query.teamCode === t.teamCode }" @click="pickTeam(t.teamCode)">
            <span class="dot" :style="{ background: teamColor(t.teamCode) }" />
            <span class="tname">{{ t.teamName }}</span>
            <div class="bar"><i :style="{ width: (Number(t.cnt) / teamMax) * 100 + '%', background: teamColor(t.teamCode) }" /></div>
            <span class="cnt">{{ t.cnt }}</span>
          </div>
        </div>

        <!-- 推荐会员 -->
        <div class="page-card side">
          <h4>推荐名片</h4>
          <div v-for="m in home?.featured ?? []" :key="m.id" class="mini" @click="router.push(`/member-center/${m.id}`)">
            <div class="av sm" :style="{ background: teamColor(m.teamCode) }">
              <img v-if="m.avatar" :src="m.avatar" alt="" />
              <span v-else>{{ initial(m) }}</span>
            </div>
            <div class="mini-main">
              <div class="mini-nm">{{ m.realName }} <span class="mini-team">{{ m.teamName }}</span></div>
              <div class="mini-hl">{{ m.headline || m.title }}</div>
            </div>
          </div>
          <el-empty v-if="!home?.featured?.length" description="暂无推荐" :image-size="56" />
        </div>

        <!-- 最新入会 -->
        <div class="page-card side">
          <h4>最新入会</h4>
          <div v-for="m in (home?.latest ?? []).slice(0, 6)" :key="m.id" class="mini"
               @click="router.push(`/member-center/${m.id}`)">
            <div class="av sm" :style="{ background: teamColor(m.teamCode) }">
              <img v-if="m.avatar" :src="m.avatar" alt="" />
              <span v-else>{{ initial(m) }}</span>
            </div>
            <div class="mini-main">
              <div class="mini-nm">{{ m.realName }}</div>
              <div class="mini-hl">{{ m.teamName }} · {{ m.joinDate || '待定' }}</div>
            </div>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.mc-home { display: flex; flex-direction: column; gap: 16px; }
.hero { display: flex; justify-content: space-between; gap: 20px; align-items: flex-start; }
.hero-title-row { display: flex; align-items: center; gap: 10px; }
.kpis { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 10px; margin-top: 14px; }
.kpi { background: #f8fafc; border: 1px solid var(--c-border); border-radius: 8px; padding: 10px 12px; }
.kpi-val { font-size: 20px; font-weight: 700; color: var(--c-text); line-height: 1.2; }
.kpi-unit { font-size: 11px; font-weight: 400; color: var(--c-text-sub); margin-left: 2px; }
.kpi-label { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }
.hero-actions { display: flex; gap: 8px; flex: none; }

.filter-bar { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.filter-total { margin-left: auto; font-size: 12px; color: var(--c-text-sub); }

.card-wall { display: grid; grid-template-columns: repeat(auto-fill, minmax(258px, 1fr)); gap: 14px; margin-top: 14px; }
.mcard {
  background: #fff; border: 1px solid var(--c-border); border-radius: 10px; overflow: hidden;
  cursor: pointer; transition: box-shadow .2s, transform .2s;
}
.mcard:hover { box-shadow: 0 8px 24px rgba(15, 23, 42, .1); transform: translateY(-2px); }
.mcard-top { display: flex; gap: 10px; padding: 14px 14px 10px; align-items: center; position: relative; }
.av {
  width: 44px; height: 44px; border-radius: 10px; color: #fff; flex: none;
  display: grid; place-items: center; font-size: 18px; font-weight: 600; overflow: hidden;
}
.av img { width: 100%; height: 100%; object-fit: cover; }
.av.sm { width: 32px; height: 32px; border-radius: 8px; font-size: 13px; }
.mcard-id { min-width: 0; flex: 1; }
.nm { font-size: 15px; font-weight: 600; color: var(--c-text); display: flex; align-items: baseline; gap: 4px; }
.nick { font-size: 12px; font-weight: 400; color: var(--c-text-sub); }
.tt { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.feat { position: absolute; right: 10px; top: 10px; }
.mcard-body { padding: 0 14px 12px; }
.headline {
  font-size: 13px; color: #334155; line-height: 1.5; min-height: 39px;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.mcard-tags { display: flex; flex-wrap: wrap; gap: 4px; margin: 8px 0 6px; }
.mcard-meta { font-size: 12px; color: var(--c-text-sub); min-height: 17px; }
.mcard-foot {
  display: flex; align-items: center; gap: 10px; margin-top: 8px; padding-top: 8px;
  border-top: 1px dashed var(--c-border); font-size: 12px; color: var(--c-text-sub);
}
.mcard-foot .stat { display: inline-flex; align-items: center; gap: 3px; }
.mcard-foot .go { margin-left: auto; color: var(--c-primary); }

.pager { display: flex; justify-content: center; margin: 16px 0 4px; }

.side { margin-bottom: 14px; }
.side h4 { margin: 0 0 12px; font-size: 14px; }
.team-row { display: flex; align-items: center; gap: 8px; padding: 6px 6px; border-radius: 6px; cursor: pointer; }
.team-row:hover { background: #f8fafc; }
.team-row.on { background: #eff6ff; }
.dot { width: 8px; height: 8px; border-radius: 50%; flex: none; }
.tname { font-size: 13px; width: 62px; flex: none; }
.bar { flex: 1; height: 6px; background: #eef2f7; border-radius: 4px; overflow: hidden; }
.bar i { display: block; height: 100%; border-radius: 4px; }
.cnt { font-size: 12px; color: var(--c-text-sub); width: 22px; text-align: right; }
.mini { display: flex; gap: 8px; align-items: center; padding: 6px; border-radius: 6px; cursor: pointer; }
.mini:hover { background: #f8fafc; }
.mini-main { min-width: 0; }
.mini-nm { font-size: 13px; font-weight: 500; }
.mini-team { font-size: 11px; color: var(--c-text-sub); font-weight: 400; }
.mini-hl { font-size: 12px; color: var(--c-text-sub); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
