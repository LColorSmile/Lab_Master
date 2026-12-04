/**
 * 探针：检测 TokenRhythm 网关 (OpenAI 兼容) 是否支持 tool_calls / Function Calling
 *
 * 这是决定「AI 联动数据库」走哪条路线的唯一依据：
 *   - 支持 tools  → 可以走 Function Calling（Spring AI FunctionCallback，代码量小）
 *   - 不支持     → 走「LLM 输出指令 JSON + 后端白名单执行」（可控但不优雅）
 *
 * 用法：先设置 TOKENRHYTHM_API_KEY 环境变量，再运行 node tools/probe-llm-tools.mjs
 * 产出：tools/probe-llm-tools.out.json + tools/probe-llm-tools.out.md
 */
import fs from 'node:fs'

const BASE = 'https://tokenrhythm.studio'
const API_KEY = process.env.TOKENRHYTHM_API_KEY?.trim()
if (!API_KEY) throw new Error('请先设置 TOKENRHYTHM_API_KEY 环境变量')
const MODEL = 'deepseek-v4-flash'

const TOOLS = [
  {
    type: 'function',
    function: {
      name: 'get_violation_summary',
      description: '查询当前系统中的违规情况汇总，返回违规人数、每个人的姓名与违规次数',
      parameters: { type: 'object', properties: {}, required: [] }
    }
  },
  {
    type: 'function',
    function: {
      name: 'add_to_blacklist',
      description: '把指定用户加入预约黑名单',
      parameters: {
        type: 'object',
        properties: {
          user_id: { type: 'integer', description: '用户 ID' },
          days: { type: 'integer', description: '拉黑天数' },
          reason: { type: 'string', description: '拉黑原因' }
        },
        required: ['user_id']
      }
    }
  }
]

async function call(label, body) {
  const started = Date.now()
  try {
    const ctrl = new AbortController()
    const timer = setTimeout(() => ctrl.abort(), 60000)
    const res = await fetch(`${BASE}/v1/chat/completions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${API_KEY}` },
      body: JSON.stringify(body),
      signal: ctrl.signal
    })
    clearTimeout(timer)
    const text = await res.text()
    let json = null
    try { json = JSON.parse(text) } catch { /* 非 JSON */ }
    return { label, ms: Date.now() - started, http: res.status, json, text: json ? '' : text.slice(0, 400) }
  } catch (e) {
    return { label, ms: Date.now() - started, http: 0, error: `${e.name}: ${e.message}` }
  }
}

const cases = [
  ['A_基础连通性', {
    model: MODEL, temperature: 0.2, max_tokens: 100,
    messages: [{ role: 'user', content: '回复两个字：可用' }]
  }],
  ['B_带tools_只读意图', {
    model: MODEL, temperature: 0.2, max_tokens: 400,
    messages: [{ role: 'user', content: '现在有几个用户违规了？给我看一下' }],
    tools: TOOLS, tool_choice: 'auto'
  }],
  ['C_带tools_写操作意图', {
    model: MODEL, temperature: 0.2, max_tokens: 400,
    messages: [{ role: 'user', content: '把违规超过 3 次的都拉黑 7 天' }],
    tools: TOOLS, tool_choice: 'auto'
  }],
  ['D_强制调用指定工具', {
    model: MODEL, temperature: 0.2, max_tokens: 400,
    messages: [{ role: 'user', content: '看看违规情况' }],
    tools: TOOLS, tool_choice: { type: 'function', function: { name: 'add_to_blacklist' } }
  }]
]

const out = []
for (const [label, body] of cases) {
  const r = await call(label, body)
  const msg = r.json?.choices?.[0]?.message
  const hasToolCalls = Array.isArray(msg?.tool_calls) && msg.tool_calls.length > 0
  const rec = {
    label: r.label, ms: r.ms, http: r.http,
    error: r.error || null,
    hasToolCalls,
    toolCalls: msg?.tool_calls || null,
    content: msg?.content ?? null,
    usage: r.json?.usage || null,
    rawText: r.text || null
  }
  out.push(rec)
  console.log(`[${label}] http=${r.http} ${r.ms}ms tool_calls=${hasToolCalls}`)
}

fs.writeFileSync('tools/probe-llm-tools.out.json', JSON.stringify(out, null, 2), 'utf8')

const md = out.map(r => {
  const lines = []
  lines.push(`## ${r.label}`)
  lines.push(`- HTTP ${r.http} · ${r.ms}ms${r.error ? ` · ${r.error}` : ''}`)
  lines.push(`- **tool_calls: ${r.hasToolCalls ? '✅ 有' : '❌ 没有'}**`)
  if (r.toolCalls) lines.push('```json\n' + JSON.stringify(r.toolCalls, null, 2) + '\n```')
  if (r.content) lines.push(`- content:\n\n\`\`\`\n${r.content}\n\`\`\``)
  if (r.rawText) lines.push(`- 原始响应（非 JSON）:\n\n\`\`\`\n${r.rawText}\n\`\`\``)
  return lines.join('\n')
}).join('\n\n---\n\n')

const support = out.some(r => r.hasToolCalls)
fs.writeFileSync('tools/probe-llm-tools.out.md',
  `# LLM Function Calling 能力探针\n\n模型: ${MODEL} @ ${BASE}\n\n## 结论\n\n${support
    ? '✅ **支持 tool_calls**，可以走 Spring AI Function Calling 路线。'
    : '⚠️ **未返回 tool_calls**，走「LLM 规划 + 后端执行」路线（不依赖网关能力）。'}\n\n---\n\n${md}\n`,
  'utf8')

console.log(`\n结论: ${support ? '支持 Function Calling' : '不支持 tool_calls'}`)
