<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageBack from '@/components/PageBack.vue'
import {
  getAiConfig, saveAiConfig, testAiConfig,
  type AiConfigResp, type AiPreset
} from '@/api/ai'

const loading = ref(true)
const saving = ref(false)
const testing = ref(false)
const data = ref<AiConfigResp | null>(null)
const testResult = ref<{ ok: boolean; costMs: number; message: string; reply?: string } | null>(null)

const form = reactive({
  enabled: true,
  provider: 'openai',
  baseUrl: '',
  model: '',
  apiKey: '',
  temperature: 0.3,
  timeoutSec: 60,
  graderEnabled: true,
  generatorEnabled: true
})

const presets = computed<AiPreset[]>(() => data.value?.presets || [])
const runtime = computed(() => data.value?.config)

const statusTone = computed(() => {
  if (!runtime.value) return 'idle'
  if (runtime.value.readyForGrader) return 'on'
  if (runtime.value.enabled && runtime.value.hasKey) return 'warn'
  return 'off'
})

const statusText = computed(() => {
  const c = runtime.value
  if (!c) return '未配置'
  if (c.readyForGrader) return `已接入 ${c.model}`
  if (c.enabled && c.hasKey) return '配置不完整，暂用规则引擎'
  return '未启用，使用内置规则引擎'
})

function applyPreset(key: string) {
  const p = presets.value.find((x) => x.key === key)
  if (!p) return
  form.provider = p.key
  if (p.baseUrl) form.baseUrl = p.baseUrl
  if (p.model) form.model = p.model
}

async function load() {
  loading.value = true
  try {
    data.value = await getAiConfig()
    const d = data.value.dbRow
    form.enabled = d.enabled === 1
    form.provider = d.provider || 'openai'
    form.baseUrl = d.baseUrl || ''
    form.model = d.model || ''
    form.temperature = d.temperature ?? 0.3
    form.timeoutSec = d.timeoutSec ?? 60
    form.graderEnabled = d.graderEnabled !== 0
    form.generatorEnabled = d.generatorEnabled !== 0
    form.apiKey = ''
    testResult.value = data.value.lastTestAt
      ? {
          ok: data.value.lastTestOk === 1,
          costMs: 0,
          message: data.value.lastTestMsg || '',
        }
      : null
  } finally { loading.value = false }
}

function payload(includeKey = true) {
  const p: Record<string, unknown> = {
    enabled: form.enabled ? 1 : 0,
    provider: form.provider,
    baseUrl: form.baseUrl.trim(),
    model: form.model.trim(),
    temperature: form.temperature,
    timeoutSec: form.timeoutSec,
    graderEnabled: form.graderEnabled ? 1 : 0,
    generatorEnabled: form.generatorEnabled ? 1 : 0
  }
  if (includeKey && form.apiKey.trim()) p.apiKey = form.apiKey.trim()
  return p
}

async function doTest() {
  testing.value = true
  testResult.value = null
  try {
    const r = await testAiConfig(payload())
    testResult.value = r
    if (r.ok) ElMessage.success(`连通正常（${r.costMs} ms）`)
    else ElMessage.error('连接失败，请检查地址 / Key / 模型名')
  } finally { testing.value = false }
}

async function doSave() {
  if (form.enabled && (!form.baseUrl.trim() || !form.model.trim())) {
    ElMessage.warning('启用前请填写 Base URL 与模型名')
    return
  }
  saving.value = true
  try {
    data.value = await saveAiConfig(payload())
    form.apiKey = ''
    ElMessage.success(form.enabled ? '已保存，新配置立即生效' : '已保存，当前使用规则引擎')
  } finally { saving.value = false }
}

function resetKey() {
  form.apiKey = ''
  ElMessage.info('清空输入框后保存即可清除已存 Key')
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="ai">
    <header class="head">
      <div class="h-left">
        <PageBack />
        <div>
          <h2>AI 批改设置</h2>
          <p class="sub">作业批改与出题走哪个引擎，由这里决定；模型不可用时自动回落到内置规则引擎，不影响业务</p>
        </div>
      </div>
      <div class="h-right">
        <el-button :icon="'Connection'" :loading="testing" @click="doTest">测试连通性</el-button>
        <el-button type="primary" :icon="'Check'" :loading="saving" @click="doSave">保存</el-button>
      </div>
    </header>

    <!-- 状态条 -->
    <section class="status" :class="statusTone">
      <div class="st-icon">
        <el-icon :size="20"><component :is="statusTone === 'on' ? 'MagicStick' : 'Cpu'" /></el-icon>
      </div>
      <div class="st-body">
        <div class="st-title">{{ statusText }}</div>
        <div class="st-sub">
          <template v-if="statusTone === 'on'">
            批改：{{ runtime?.readyForGrader ? '大模型' : '规则引擎' }} ·
            出题：{{ runtime?.readyForGenerator ? '大模型' : '模板引擎' }} ·
            超时 {{ runtime?.timeoutSec }}s
          </template>
          <template v-else>
            大模型通道未打通，所有批改与出题使用内置规则/模板，结果依然可解释、可复核
          </template>
        </div>
      </div>
      <div class="st-actions">
        <el-switch v-model="form.enabled" active-text="启用大模型" />
      </div>
    </section>

    <div v-if="testResult" class="test-card" :class="{ ok: testResult.ok }">
      <el-icon><component :is="testResult.ok ? 'CircleCheckFilled' : 'CircleCloseFilled'" /></el-icon>
      <div class="tc-body">
        <div class="tc-t">{{ testResult.ok ? '连通正常' : '连接失败' }}
          <span v-if="testResult.costMs" class="tc-time">{{ testResult.costMs }} ms</span>
        </div>
        <div class="tc-m">{{ testResult.message }}</div>
        <div v-if="testResult.reply" class="tc-r">模型回复：{{ testResult.reply }}</div>
      </div>
    </div>

    <div class="grid">
      <!-- 左：配置 -->
      <section class="card">
        <div class="c-title">模型服务</div>

        <el-form label-position="top" class="form">
          <el-form-item label="服务商（选择后自动填入推荐地址）">
            <el-select v-model="form.provider" style="width: 100%" @change="applyPreset">
              <el-option v-for="p in presets" :key="p.key" :label="p.label" :value="p.key" />
            </el-select>
          </el-form-item>

          <el-form-item label="Base URL（OpenAI 兼容地址，末尾不带 /chat/completions）">
            <el-input v-model="form.baseUrl" placeholder="https://api.deepseek.com/v1" />
          </el-form-item>

          <el-form-item label="API Key">
            <el-input v-model="form.apiKey" type="password" show-password
                      :placeholder="runtime?.hasKey ? `已保存 ${runtime?.apiKeyMasked}，留空则保持不变` : 'sk-...'" />
            <div class="hint">
              <span>Key 只写不读，保存后接口只返回打码值</span>
              <el-button link type="info" size="small" @click="resetKey">清除方式</el-button>
            </div>
          </el-form-item>

          <div class="two">
            <el-form-item label="模型名">
              <el-input v-model="form.model" placeholder="deepseek-chat" />
            </el-form-item>
            <el-form-item label="超时（秒）">
              <el-input-number v-model="form.timeoutSec" :min="5" :max="300" :step="5" controls-position="right"
                               style="width: 100%" />
            </el-form-item>
          </div>

          <el-form-item :label="`温度 ${form.temperature.toFixed(2)}（越低越稳定，批改建议 0.2~0.4）`">
            <el-slider v-model="form.temperature" :min="0" :max="1" :step="0.05" />
          </el-form-item>

          <div class="switches">
            <div class="sw">
              <div>
                <div class="sw-t">作业批改走大模型</div>
                <div class="sw-d">关闭则批改固定使用规则引擎</div>
              </div>
              <el-switch v-model="form.graderEnabled" />
            </div>
            <div class="sw">
              <div>
                <div class="sw-t">课后出题走大模型</div>
                <div class="sw-d">关闭则按教材章节套用四段式模板</div>
              </div>
              <el-switch v-model="form.generatorEnabled" />
            </div>
          </div>
        </el-form>
      </section>

      <!-- 右：说明 -->
      <aside class="side">
        <section class="card tips">
          <div class="c-title">怎么拿到 Key</div>
          <ul>
            <li><b>DeepSeek</b>：platform.deepseek.com → API Keys，模型填 <code>deepseek-chat</code></li>
            <li><b>Kimi</b>：platform.moonshot.cn，模型填 <code>moonshot-v1-8k</code></li>
            <li><b>通义千问</b>：DashScope 控制台，用兼容模式地址，模型填 <code>qwen-plus</code></li>
            <li><b>OpenAI</b>：platform.openai.com，模型填 <code>gpt-4o-mini</code></li>
            <li><b>本地</b>：Ollama 启动后填 <code>http://localhost:11434/v1</code>，Key 随便填</li>
          </ul>
        </section>

        <section class="card tips">
          <div class="c-title">降级策略</div>
          <p class="p">
            模型超时、返回非 JSON、Key 失效等情况，系统会自动切回规则引擎并在批改结果里标注
            <code>engineNote</code>，教师端与学生端都能看到「本次由规则引擎批改」。
          </p>
          <p class="p">
            规则引擎按「要点覆盖 45% + 充分度 30% + 结构 15% + 证据 10%」打分，结论可追溯到命中要点，
            与教师复核口径一致。
          </p>
        </section>

        <section class="card tips warn">
          <div class="c-title">数据提示</div>
          <p class="p">启用后，学员答案会发送给所选模型服务商用于批改。若涉及敏感内容，请使用私有化部署或本地 Ollama。</p>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.ai { display: flex; flex-direction: column; gap: 14px; }
.head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.h-left { display: flex; align-items: flex-start; gap: 12px; }
.head h2 { margin: 0; font-size: 19px; font-weight: 750; }
.sub { margin: 6px 0 0; font-size: 12.5px; color: var(--c-text-sub); max-width: 720px; }
.h-right { display: flex; gap: 8px; flex: none; }

.status {
  display: flex; align-items: center; gap: 14px; padding: 15px 18px;
  border-radius: 13px; border: 1px solid var(--c-border); background: #fff;
}
.status.on { background: linear-gradient(96deg, #eef2ff, #faf5ff); border-color: #ddd6fe; }
.status.warn { background: #fffbeb; border-color: #fde68a; }
.status.off { background: #f8fafc; }
.st-icon {
  width: 40px; height: 40px; border-radius: 11px; display: grid; place-items: center; flex: none;
  background: #fff; color: var(--c-primary); box-shadow: 0 1px 4px rgba(99, 102, 241, 0.14);
}
.status.on .st-icon { color: #7c3aed; }
.status.warn .st-icon { color: #d97706; }
.status.off .st-icon { color: #94a3b8; box-shadow: none; }
.st-body { flex: 1; }
.st-title { font-size: 14.5px; font-weight: 700; }
.st-sub { font-size: 12px; color: var(--c-text-sub); margin-top: 4px; }
.st-actions { flex: none; }

.test-card {
  display: flex; gap: 11px; padding: 12px 15px; border-radius: 11px;
  background: #fef2f2; border: 1px solid #fecaca; color: #b91c1c;
}
.test-card.ok { background: #ecfdf5; border-color: #a7f3d0; color: #047857; }
.tc-body { flex: 1; min-width: 0; }
.tc-t { font-size: 13px; font-weight: 700; display: flex; align-items: center; gap: 8px; }
.tc-time { font-weight: 400; font-size: 11.5px; opacity: 0.8; }
.tc-m { font-size: 12px; margin-top: 4px; line-height: 1.6; word-break: break-all; }
.tc-r { font-size: 11.5px; margin-top: 4px; opacity: 0.85; }

.grid { display: grid; grid-template-columns: 1fr 340px; gap: 14px; align-items: start; }
.card { background: #fff; border: 1px solid var(--c-border); border-radius: 12px; padding: 16px 18px; }
.c-title { font-size: 13.5px; font-weight: 700; margin-bottom: 12px; }
.form :deep(.el-form-item) { margin-bottom: 16px; }
.form :deep(.el-form-item__label) { font-size: 12.5px; padding-bottom: 4px; }
.two { display: grid; grid-template-columns: 1fr 130px; gap: 12px; }
.hint { display: flex; align-items: center; justify-content: space-between; width: 100%; font-size: 11.5px; color: #94a3b8; margin-top: 3px; }
.switches { display: flex; flex-direction: column; gap: 10px; margin-top: 4px; }
.sw {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 11px 13px; border: 1px solid var(--c-border); border-radius: 10px; background: #fafbff;
}
.sw-t { font-size: 12.8px; font-weight: 600; }
.sw-d { font-size: 11.5px; color: #94a3b8; margin-top: 3px; }

.side { display: flex; flex-direction: column; gap: 12px; }
.tips ul { margin: 0; padding-left: 18px; }
.tips li { font-size: 12.2px; line-height: 1.85; color: #475569; }
.tips code {
  background: #f1f5f9; border-radius: 4px; padding: 1px 5px; font-size: 11.5px; color: #6366f1;
}
.tips .p { margin: 0; font-size: 12.2px; line-height: 1.75; color: #475569; }
.tips .p + .p { margin-top: 8px; }
.tips.warn { background: #fffbeb; border-color: #fde68a; }
</style>
