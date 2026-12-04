/**
 * 统计页图表渲染自检
 *
 * 背景：Statistics.vue 里曾出现「图表整块空白」——renderDonut 的 emphasis.label.rich
 * 里引用了 formatter 的形参 p，构造 option 时抛 ReferenceError，setOption 从未执行。
 * 这类错误 npm run build 查不出来（是运行期异常），浏览器又不好自动化截图，
 * 所以用这个脚本把 .vue 里**真实的函数源码**抽出来，喂真实接口数据跑一遍。
 *
 * 用法：node tools/chart-render-check.mjs
 * 产出：tools/chart-preview.html（把渲染出的 SVG 拼成一页，可直接打开看效果）
 */
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'

const ROOT = 'C:/Users/Administrator/Desktop/Lab_Master'
const VUE = path.join(ROOT, 'frontend/src/views/statistics/Statistics.vue')
const require = createRequire(path.join(ROOT, 'frontend/package.json'))
const echarts = require('echarts')

const src = fs.readFileSync(VUE, 'utf8')

/** 从 .vue 源码里按大括号配平抽出一个具名函数（含函数体） */
function extract(name) {
  const start = src.indexOf(`function ${name}(`)
  if (start < 0) throw new Error(`源码里找不到函数 ${name}`)
  let depth = 0
  let i = src.indexOf('{', start)
  for (let k = i; k < src.length; k++) {
    const ch = src[k]
    if (ch === '{') depth++
    else if (ch === '}') {
      depth--
      if (depth === 0) return src.slice(start, k + 1)
    }
  }
  throw new Error(`函数 ${name} 大括号不配平`)
}

// —— 用 echarts 的 SSR 模式冒充真实图表实例，setOption 走的是同一份代码 ——
const rendered = {}
function getChart(key) {
  const chart = echarts.init(null, null, { renderer: 'svg', ssr: true, width: 420, height: 300 })
  rendered[key] = chart
  return chart
}

const code = ['avgOf', 'maxOf', 'hexToRgba', 'renderTrend', 'renderDonut', 'renderTopEquipment']
  .map(extract)
  .join('\n\n')
const build = new Function('echarts', 'getChart', `${code}\nreturn { renderTrend, renderDonut, renderTopEquipment }`)
const { renderTrend, renderDonut, renderTopEquipment } = build(echarts, getChart)

// —— 真实接口返回（2026-09-23 实测） ——
const equipmentStatus = [
  { name: '闲置', value: 56 }, { name: '在用', value: 0 },
  { name: '故障', value: 5 }, { name: '停用', value: 5 }
]
const repairStatus = [
  { name: '待处理', value: 0 }, { name: '维修中', value: 0 },
  { name: '已完成', value: 6 }, { name: '已关闭', value: 0 }
]
const topList = [
  { name: '高速离心机 S-3000', count: 4 }, { name: 'CO2 培养箱', count: 2 },
  { name: '光学显微镜 XYZ-200', count: 2 }, { name: '倒置显微镜', count: 2 },
  { name: '凝胶成像系统', count: 1 }, { name: 'PCR 仪 ABI 7500', count: 1 },
  { name: '荧光显微镜', count: 1 }, { name: '体视显微镜', count: 1 },
  { name: '便携式等温扩增仪', count: 1 }, { name: '光照培养箱', count: 1 }
]
const reservationTrend = [
  ['2026-08-25', 0], ['2026-08-26', 0], ['2026-08-27', 0], ['2026-08-28', 0], ['2026-08-29', 0],
  ['2026-08-30', 0], ['2026-08-31', 0], ['2026-09-01', 0], ['2026-09-02', 0], ['2026-09-03', 0],
  ['2026-09-04', 0], ['2026-09-05', 0], ['2026-09-06', 0], ['2026-09-07', 4], ['2026-09-08', 0],
  ['2026-09-09', 0], ['2026-09-10', 0], ['2026-09-11', 8], ['2026-09-12', 0], ['2026-09-13', 0],
  ['2026-09-14', 7], ['2026-09-15', 1], ['2026-09-16', 4], ['2026-09-17', 1], ['2026-09-18', 0],
  ['2026-09-19', 0], ['2026-09-20', 0], ['2026-09-21', 0], ['2026-09-22', 0], ['2026-09-23', 0]
].map(([date, count]) => ({ date, count }))
const repairTrend = reservationTrend.map((d, i) => ({ ...d, count: i % 11 === 0 ? 2 : 0 }))

const cases = [
  ['reservationTrend', '预约趋势', () => renderTrend('reservationTrend', null, '预约量', reservationTrend, '#4f7cff')],
  ['repairTrend', '报修趋势', () => renderTrend('repairTrend', null, '报修量', repairTrend, '#f59e0b')],
  ['equipmentStatus', '设备状态分布', () => renderDonut('equipmentStatus', null, equipmentStatus, ['#22c55e', '#4f7cff', '#ef4444', '#c0c4cc'])],
  ['repairStatus', '报修状态分布', () => renderDonut('repairStatus', null, repairStatus, ['#f59e0b', '#4f7cff', '#22c55e', '#c0c4cc'])],
  ['topEquipment', '高频预约设备 Top10', () => renderTopEquipment('topEquipment', null, topList)]
]

const out = []
let failed = 0
for (const [key, label, fn] of cases) {
  try {
    fn()
    const svg = rendered[key].renderToSVGString()
    const textNodes = (svg.match(/<text/g) || []).length
    const paths = (svg.match(/<path/g) || []).length
    const ok = textNodes > 0 || paths > 0
    if (!ok) failed++
    out.push({ label, ok: ok ? 'PASS' : 'EMPTY', textNodes, paths, svg })
    console.log(`[${ok ? 'PASS' : 'EMPTY'}] ${label}  text=${textNodes} path=${paths} svg=${svg.length}B`)
  } catch (e) {
    failed++
    out.push({ label, ok: 'THROW', err: `${e.name}: ${e.message}`, svg: '' })
    console.log(`[THROW] ${label}  ${e.name}: ${e.message}`)
  }
}

// 反向验证：确认这就是刚才那个 bug（旧写法在构造 option 时就炸）
let oldBug = 'NOT REPRODUCED'
try {
  // eslint-disable-next-line no-new-func
  new Function('p', 'return { rich: { v: { color: p.color } } }')
  new Function('return { emphasis: { label: { formatter: (p) => p.value, rich: { v: { color: p.color } } } } }')()
} catch (e) {
  oldBug = `${e.name}: ${e.message}`
}
console.log(`\n旧写法复现: ${oldBug}`)

const html = `<title>统计页图表渲染自检</title>
<style>
  body{font:13px/1.6 -apple-system,"Segoe UI","Microsoft YaHei",sans-serif;background:#f5f7fa;margin:0;padding:24px;color:#303133}
  h1{font-size:18px;margin:0 0 4px}p.sub{color:#909399;margin:0 0 18px;font-size:12px}
  .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(360px,1fr));gap:14px}
  .card{background:#fff;border:1px solid #ebeef5;border-radius:10px;padding:12px 14px}
  .card h2{font-size:13px;font-weight:500;margin:0 0 8px;display:flex;align-items:center;gap:8px}
  .tag{font-size:11px;padding:1px 7px;border-radius:9px;background:#e8f7ee;color:#16a34a}
  .tag.bad{background:#fdecec;color:#dc2626}
  svg{width:100%;height:auto;display:block}
</style>
<h1>统计页图表渲染自检</h1>
<p class="sub">数据取自 2026-09-23 真实接口返回 · 渲染代码直接抽取自 Statistics.vue · 旧写法复现：${oldBug}</p>
<div class="grid">
${out.map(o => `  <div class="card"><h2>${o.label}<span class="tag${o.ok === 'PASS' ? '' : ' bad'}">${o.ok}</span></h2>${o.svg || `<p>${o.err}</p>`}</div>`).join('\n')}
</div>`

fs.writeFileSync(path.join(ROOT, 'tools/chart-preview.html'), html, 'utf8')
console.log(`\n结果: ${cases.length - failed}/${cases.length} 通过`)
console.log(`预览: ${path.join(ROOT, 'tools/chart-preview.html')}`)
process.exit(failed ? 1 : 0)
