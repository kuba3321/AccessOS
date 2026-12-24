import { createOpenAI } from './openai.mjs'
import { createGemini, GEMINI_MODEL } from './gemini.mjs'

// A project owner must also approve data, destination, terms and cost before
// enabling a run. A fixture-only choice must never unlock emulator traffic.
export function cloudProvider(mode, scope, env) {
  if (!['openai', 'gemini'].includes(mode) || !['SYNTHETIC', 'FIXTURES'].includes(scope) ||
      env.ACCESSOS_CONFIRM !== mode.toUpperCase() + '_' + scope + '_ONLY' ||
      !/^[1-9]\d{0,14}$/.test(env.ACCESSOS_BUDGET_MICRO_USD ?? '')) throw Error()
  const budgetMicroUsd = Number(env.ACCESSOS_BUDGET_MICRO_USD)
  if (mode === 'gemini') {
    return createGemini({ apiKey: env.GEMINI_API_KEY, model: env.ACCESSOS_MODEL ?? GEMINI_MODEL, budgetMicroUsd })
  }
  return createOpenAI({ apiKey: env.OPENAI_API_KEY, model: env.ACCESSOS_MODEL ?? 'gpt-6.2-sol', budgetMicroUsd })
}

export function helperEnvironment(env) {
  return Object.fromEntries(Object.entries(env)
    .filter(([name]) => !/^(?:OPENAI_|GEMINI_|GOOGLE_|ACCESSOS_|DASHSCOPE_|QWEN_)/i.test(name)))
}

export function disallowProxy() {
  if (process.env.NODE_USE_ENV_PROXY === '1' || process.execArgv.includes('--use-env-proxy') ||
      process.env.NODE_OPTIONS?.includes('--use-env-proxy')) throw Error()
}
