<!--
  返回按钮（全局统一）
  - 默认行为：返回上一页（处理了「直接打开链接/刷新」时的 fallback 到父级菜单或工作台）
  - 也支持显式指定目标：<PageBack to="/studio/works" label="作品库" />
-->
<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const props = withDefaults(
  defineProps<{
    /** 指定返回目标路由；不传则返回上一页 */
    to?: string
    /** 按钮文案，默认「返回」 */
    label?: string
    /** 是否显示为文字链接样式 */
    link?: boolean
    /** 深色/彩色横幅上使用（玻璃态浅色） */
    onBanner?: boolean
  }>(),
  { to: '', label: '返回', link: false, onBanner: false }
)

const route = useRoute()
const router = useRouter()

/** 父级路由映射：多级页面直接打开时也能回到合理位置 */
const PARENT: Record<string, string> = {
  libraryDetail: '/libraries',
  memberIntro: '/member-center',
  memberDetail: '/member-center',
  myMemberCard: '/member-center',
  studioWorks: '/creation'
}

const target = computed(() => {
  if (props.to) return props.to
  return PARENT[String(route.name || '')] || ''
})

/** 父组件可用 @click.prevent 接管返回动作（如步骤回退） */
const emit = defineEmits<{ (e: 'back'): void }>()

function go(e: MouseEvent) {
  emit('back')
  // 被父级阻止默认行为 → 交给父组件处理
  if (e.defaultPrevented) return
  // 有明确父级 → 优先去父级（保证层级语义正确）
  if (target.value) {
    router.push(target.value)
    return
  }
  // 无父级：能后退就后退，否则回工作台
  if (window.history.length > 1) router.back()
  else router.push('/workbench')
}
</script>

<template>
  <button class="page-back" type="button" :class="{ link, 'on-banner': onBanner }"
          :title="`${label}（Alt+←）`" @click="go">
    <svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true">
      <path d="M15 18l-6-6 6-6" fill="none" stroke="currentColor" stroke-width="2"
            stroke-linecap="round" stroke-linejoin="round" />
    </svg>
    <span>{{ label }}</span>
  </button>
</template>

<style scoped>
.page-back {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  height: 30px;
  padding: 0 11px 0 7px;
  border: 1px solid var(--c-border, #e2e8f0);
  background: #fff;
  color: #475569;
  border-radius: 8px;
  font-size: 13px;
  line-height: 1;
  cursor: pointer;
  transition: all 0.16s;
  flex: none;
}
.page-back:hover {
  color: var(--c-primary, #14b8a6);
  border-color: var(--c-primary, #14b8a6);
  background: #f0fdfa;
}
.page-back:active { transform: translateX(-1px); }
.page-back.link {
  border-color: transparent;
  background: transparent;
  padding: 0 4px;
  height: 26px;
}
.page-back.link:hover { background: transparent; text-decoration: underline; }

/* ── 深色 / 彩色横幅上使用时（浅色描边玻璃态） ── */
.page-back.on-banner {
  margin-bottom: 10px;
  background: rgba(255, 255, 255, 0.16);
  border-color: rgba(255, 255, 255, 0.38);
  color: #fff;
  backdrop-filter: blur(4px);
}
.page-back.on-banner:hover {
  background: rgba(255, 255, 255, 0.32);
  border-color: #fff;
  color: #fff;
}
</style>
