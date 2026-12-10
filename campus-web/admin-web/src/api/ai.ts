import { get, post } from '@/utils/request'

export interface AiRuntimeConfig {
  enabled: boolean
  provider: string
  baseUrl: string
  apiKeyMasked: string
  hasKey: boolean
  model: string
  temperature: number
  timeoutSec: number
  graderEnabled: boolean
  generatorEnabled: boolean
  ready: boolean
  readyForGrader: boolean
  readyForGenerator: boolean
}

export interface AiPreset {
  key: string
  label: string
  baseUrl: string
  model: string
}

export interface AiConfigResp {
  config: AiRuntimeConfig
  presets: AiPreset[]
  lastTestAt?: string | null
  lastTestOk?: number | null
  lastTestMsg?: string | null
  dbRow: {
    provider: string
    baseUrl: string
    model: string
    temperature: number
    timeoutSec: number
    enabled: number
    graderEnabled: number
    generatorEnabled: number
    hasKey: boolean
  }
}

export function getAiConfig() {
  return get<AiConfigResp>('/ai/config')
}

export function saveAiConfig(body: Record<string, unknown>) {
  return post<AiConfigResp>('/ai/config', body)
}

export function testAiConfig(body: Record<string, unknown>) {
  return post<{ ok: boolean; costMs: number; message: string; reply?: string }>('/ai/test', body)
}
