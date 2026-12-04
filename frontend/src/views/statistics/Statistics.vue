<template>
  <div class="stats-page page-container">
    <!-- 页面头部 -->
    <div class="page-header">
      <div class="header-left">
        <h2>数据统计</h2>
        <span class="header-sub">按所选时间区间统计，数据实时刷新</span>
      </div>
      <div class="header-actions">
        <el-select v-model="rangeDays" style="width:130px" @change="loadAll">
          <el-option label="近 7 天" :value="7" />
          <el-option label="近 30 天" :value="30" />
          <el-option label="近 90 天" :value="90" />
        </el-select>
        <el-dropdown @command="handleExport">
          <el-button type="primary">
            导出数据
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="statistics">统计报表 Excel</el-dropdown-item>
              <el-dropdown-item command="reservations">预约记录 Excel</el-dropdown-item>
              <el-dropdown-item command="auditLogs">审计日志 Excel</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>

    <!-- 指标卡片 -->
    <el-row :gutter="14" class="kpi-row">
      <el-col :xs="12" :sm="8" :md="4" :lg="4" v-for="item in statCards" :key="item.label">
        <div class="kpi-card">
          <div class="kpi-icon" :style="{ background: item.gradient }">
            <el-icon :size="20"><component :is="item.icon" /></el-icon>
          </div>
          <div class="kpi-body">
            <div class="kpi-label">{{ item.label }}</div>
            <div class="kpi-value">{{ displayValue(item.value) }}</div>
            <div class="kpi-foot">
              <span v-if="item.trend !== null && item.trend !== undefined" class="kpi-trend" :class="item.trend >= 0 ? 'up' : 'down'">
                <el-icon :size="12"><component :is="item.trend >= 0 ? 'CaretTop' : 'CaretBottom'" /></el-icon>
                {{ Math.abs(item.trend) }}%
              </span>
              <span v-else class="kpi-sub">{{ item.sub }}</span>
              <span class="kpi-hint">{{ item.hint }}</span>
            </div>
          </div>
        </div>
      </el-col>

      <!-- 设备健康度：由设备状态分布真实计算，不是写死的假数据 -->
      <el-col :xs="12" :sm="8" :md="4" :lg="4">
        <div class="kpi-card health-card">
          <div class="health-ring" :style="ringStyle">
            <div class="health-inner">
              <div class="health-value">{{ healthRate }}%</div>
              <div class="health-label">可用率</div>
            </div>
          </div>
          <div class="kpi-body">
            <div class="kpi-label">设备健康度</div>
            <div class="kpi-value">{{ availableCount }}<span class="kpi-unit">/{{ totalFromStatus }}</span></div>
            <div class="kpi-foot">
              <span class="kpi-sub">闲置 + 在用 / 全部设备</span>
            </div>
          </div>
        </div>
      </el-col>
    </el-row>

    <!-- 趋势图 -->
    <el-row :gutter="14">
      <el-col :xs="24" :lg="12">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-bar" style="background:#4f7cff"></span>
            <h3>预约趋势</h3>
            <div class="panel-meta">
              <span>合计 <b>{{ reservationTotal }}</b></span>
              <span>日均 <b>{{ reservationAvg }}</b></span>
              <span>峰值 <b>{{ reservationMax }}</b></span>
            </div>
          </div>
          <div v-loading="loading" class="chart-box">
            <div ref="reservationTrendRef" class="chart-inner"></div>
            <div v-if="!loading && !reservationTotal" class="chart-empty">暂无数据</div>
          </div>
        </div>
      </el-col>
      <el-col :xs="24" :lg="12">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-bar" style="background:#f59e0b"></span>
            <h3>报修趋势</h3>
            <div class="panel-meta">
              <span>合计 <b>{{ repairTotal }}</b></span>
              <span>日均 <b>{{ repairAvg }}</b></span>
              <span>峰值 <b>{{ repairMax }}</b></span>
            </div>
          </div>
          <div v-loading="loading" class="chart-box">
            <div ref="repairTrendRef" class="chart-inner"></div>
            <div v-if="!loading && !repairTotal" class="chart-empty">暂无数据</div>
          </div>
        </div>
      </el-col>
    </el-row>

    <!-- 分布图 -->
    <el-row :gutter="14">
      <el-col :xs="24" :lg="8">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-bar" style="background:#22c55e"></span>
            <h3>设备状态分布</h3>
          </div>
          <div v-loading="loading" class="chart-box">
            <div ref="equipmentStatusRef" class="chart-inner"></div>
            <div v-if="!loading && !totalFromStatus" class="chart-empty">暂无数据</div>
          </div>
        </div>
      </el-col>
      <el-col :xs="24" :lg="8">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-bar" style="background:#8b5cf6"></span>
            <h3>报修状态分布</h3>
          </div>
          <div v-loading="loading" class="chart-box">
            <div ref="repairStatusRef" class="chart-inner"></div>
            <div v-if="!loading && !repairStatusTotal" class="chart-empty">暂无数据</div>
          </div>
        </div>
      </el-col>
      <el-col :xs="24" :lg="8">
        <div class="panel">
          <div class="panel-head">
            <span class="panel-bar" style="background:#06b6d4"></span>
            <h3>高频预约设备 Top10</h3>
            <div class="panel-meta">
              <span>统计口径：已通过预约</span>
            </div>
          </div>
          <div v-loading="loading" class="chart-box">
            <div ref="topEquipmentRef" class="chart-inner"></div>
            <div v-if="!loading && !topList.length" class="chart-empty">暂无数据</div>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from '@/utils/charts'
import { ElMessage } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import {
  getOverview,
  getReservationTrend,
  getRepairTrend,
  getEquipmentCategoryStats,
  getRepairStatusStats,
  getTopEquipment
} from '@/api/statistics'
import { exportStatistics, exportReservations, exportAuditLogs } from '@/api/system'
import { downloadBlob, extractFilename } from '@/utils/download'

const rangeDays = ref(30)
const loading = ref(false)

const reservationTrendRef = ref(null)
const repairTrendRef = ref(null)
const equipmentStatusRef = ref(null)
const repairStatusRef = ref(null)
const topEquipmentRef = ref(null)

// 用 key 管理实例，避免旧代码里 charts.push 重复入栈导致 dispose 不干净
const chartMap = {}
const overview = ref({})
const reservationList = ref([])
const repairList = ref([])
const equipmentStatus = ref([])
const repairStatus = ref([])
const topList = ref([])

// 数字滚动：从 0 递增到目标值，纯展示动效
const animated = ref({})
function displayValue(v) {
  const target = Number(v) || 0
  const shown = animated.value[target]
  return shown === undefined ? target : Math.round(shown)
}
let rafId = null
function animateTo(key, target) {
  const from = Number(animated.value[key]) || 0
  const delta = target - from
  if (delta === 0) { animated.value[key] = target; return }
  const duration = 600
  const start = performance.now()
  const step = (now) => {
    const p = Math.min((now - start) / duration, 1)
    const eased = 1 - Math.pow(1 - p, 3)
    animated.value[key] = from + delta * eased
    if (p < 1) rafId = requestAnimationFrame(step)
  }
  rafId = requestAnimationFrame(step)
}

const reservationCounts = computed(() => reservationList.value.map(d => d.count ?? 0))
const repairCounts = computed(() => repairList.value.map(d => d.count ?? 0))

const reservationTotal = computed(() => reservationCounts.value.reduce((a, b) => a + b, 0))
const repairTotal = computed(() => repairCounts.value.reduce((a, b) => a + b, 0))
const reservationAvg = computed(() => avgOf(reservationCounts.value))
const repairAvg = computed(() => avgOf(repairCounts.value))
const reservationMax = computed(() => maxOf(reservationCounts.value))
const repairMax = computed(() => maxOf(repairCounts.value))
const repairStatusTotal = computed(() => repairStatus.value.reduce((a, b) => a + (b.value || 0), 0))
const totalFromStatus = computed(() => equipmentStatus.value.reduce((a, b) => a + (b.value || 0), 0))
const availableCount = computed(() => {
  const idle = equipmentStatus.value.find(d => d.name === '闲置')?.value || 0
  const working = equipmentStatus.value.find(d => d.name === '在用')?.value || 0
  return idle + working
})
const healthRate = computed(() => {
  const t = totalFromStatus.value
  if (!t) return 0
  return Math.round((availableCount.value / t) * 100)
})
const ringStyle = computed(() => ({
  background: `conic-gradient(${healthColor.value} ${healthRate.value * 3.6}deg, #eef1f6 0deg)`
}))
const healthColor = computed(() => {
  const r = healthRate.value
  if (r >= 80) return '#22c55e'
  if (r >= 50) return '#f59e0b'
  return '#ef4444'
})

function avgOf(arr) {
  if (!arr.length) return 0
  const s = arr.reduce((a, b) => a + b, 0)
  return Math.round((s / arr.length) * 10) / 10
}
function maxOf(arr) {
  return arr.length ? Math.max(...arr) : 0
}

/**
 * 环比：把区间切成前后两半比较。
 * 至少有 4 个数据点才算，否则样本太少没有意义。
 */
function growthOf(arr) {
  if (!arr || arr.length < 4) return null
  const half = Math.floor(arr.length / 2)
  const prev = arr.slice(0, half).reduce((a, b) => a + b, 0)
  const curr = arr.slice(half).reduce((a, b) => a + b, 0)
  if (prev === 0) return curr === 0 ? 0 : null
  return Math.round(((curr - prev) / prev) * 100)
}

/** 日环比：今天 vs 昨天，用于「今日预约」这种即时指标 */
function dayGrowthOf(arr) {
  if (!arr || arr.length < 2) return null
  const today = arr[arr.length - 1]
  const yesterday = arr[arr.length - 2]
  if (yesterday === 0) return today === 0 ? 0 : null
  return Math.round(((today - yesterday) / yesterday) * 100)
}

const statCards = computed(() => {
  const total = overview.value.totalEquipment ?? 0
  const fault = overview.value.faultEquipment ?? 0
  const today = overview.value.todayReservations ?? 0
  const pending = overview.value.pendingReservations ?? 0
  const open = overview.value.openRepairs ?? 0
  const month = overview.value.repairMonth ?? 0
  return [
    {
      label: '设备总数', value: total, icon: 'Monitor',
      gradient: 'linear-gradient(135deg,#4f7cff,#7aa2ff)',
      trend: null, sub: `故障 ${fault} 台`, hint: '全部在册设备'
    },
    {
      label: '今日预约', value: today, icon: 'Calendar',
      gradient: 'linear-gradient(135deg,#22c55e,#5fd68a)',
      trend: dayGrowthOf(reservationCounts.value), hint: '较昨日'
    },
    {
      label: '待处理预约', value: pending, icon: 'Clock',
      gradient: 'linear-gradient(135deg,#f59e0b,#fbc55c)',
      trend: null, sub: today ? `占今日 ${Math.round((pending / today) * 100)}%` : '待审批', hint: '需管理员处理'
    },
    {
      label: '未完成报修', value: open, icon: 'Tools',
      gradient: 'linear-gradient(135deg,#ef4444,#f98181)',
      trend: null, sub: `本月新增 ${month}`, hint: '待处理 + 维修中'
    },
    {
      label: '本月报修', value: month, icon: 'DataAnalysis',
      gradient: 'linear-gradient(135deg,#8b5cf6,#b18cff)',
      trend: growthOf(repairCounts.value), hint: '区间环比'
    }
  ]
})

function getChart(key, el) {
  if (!el) return null
  let c = chartMap[key]
  if (!c || c.isDisposed()) {
    c = echarts.init(el)
    chartMap[key] = c
  }
  return c
}

let resizeTimer = null
function onResize() {
  clearTimeout(resizeTimer)
  resizeTimer = setTimeout(() => {
    Object.values(chartMap).forEach(c => { if (!c.isDisposed()) c.resize() })
  }, 150)
}

async function loadAll() {
  loading.value = true
  await nextTick()
  try {
    const [ov, rt, rp, es, rs, top] = await Promise.all([
      getOverview().catch(() => ({})),
      getReservationTrend({ days: rangeDays.value }).catch(() => []),
      getRepairTrend({ days: rangeDays.value }).catch(() => []),
      getEquipmentCategoryStats().catch(() => []),
      getRepairStatusStats().catch(() => []),
      getTopEquipment({ days: rangeDays.value }).catch(() => [])
    ])
    const arr = v => Array.isArray(v) ? v : (v?.data && Array.isArray(v.data) ? v.data : [])
    overview.value = ov?.data ?? ov ?? {}
    reservationList.value = arr(rt?.data ?? rt)
    repairList.value = arr(rp?.data ?? rp)
    equipmentStatus.value = arr(es?.data ?? es)
    repairStatus.value = arr(rs?.data ?? rs)
    topList.value = arr(top?.data ?? top)

    statCards.value.forEach(c => animateTo(c.value, c.value))

    // 每个图表独立 try/catch：任何一个渲染出错都不该把后面的图表一起拖成空白。
    // 之前没有这层保护，环形图里一个 ReferenceError 就让三块图全黑且毫无线索。
    const safe = (name, fn) => {
      try {
        fn()
      } catch (e) {
        console.error(`[统计页] 渲染「${name}」失败:`, e)
      }
    }
    safe('预约趋势', () => renderTrend('reservation', reservationTrendRef.value, '预约量', reservationList.value, '#4f7cff'))
    safe('报修趋势', () => renderTrend('repair', repairTrendRef.value, '报修量', repairList.value, '#f59e0b'))
    safe('设备状态分布', () => renderDonut('equipmentStatus', equipmentStatusRef.value, equipmentStatus.value, ['#22c55e', '#4f7cff', '#ef4444', '#c0c4cc']))
    safe('报修状态分布', () => renderDonut('repairStatus', repairStatusRef.value, repairStatus.value, ['#f59e0b', '#4f7cff', '#22c55e', '#c0c4cc']))
    safe('高频预约设备 Top10', () => renderTopEquipment('topEquipment', topEquipmentRef.value, topList.value))
  } finally {
    loading.value = false
  }
}

function renderTrend(key, el, name, data, color) {
  const chart = getChart(key, el)
  if (!chart) return
  const dates = (data || []).map(d => String(d.date || '').slice(5))
  const counts = (data || []).map(d => d.count ?? 0)
  const avg = avgOf(counts)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#c7cbd6', type: 'dashed' } }
    },
    grid: { left: 12, right: 16, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      data: dates,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#e4e7ed' } },
      axisTick: { show: false },
      axisLabel: { fontSize: 11, color: '#909399', hideOverlap: true }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#f2f4f7' } },
      axisLabel: { fontSize: 11, color: '#909399' }
    },
    series: [{
      name,
      type: 'line',
      smooth: true,
      showSymbol: false,
      symbol: 'circle',
      symbolSize: 7,
      lineStyle: { width: 2.5, color },
      itemStyle: { color, borderColor: '#fff', borderWidth: 2 },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: hexToRgba(color, 0.28) },
          { offset: 1, color: hexToRgba(color, 0) }
        ])
      },
      emphasis: { focus: 'series' },
      markLine: {
        silent: true,
        symbol: 'none',
        lineStyle: { color: '#c0c4cc', type: 'dashed', width: 1 },
        label: { formatter: `均值 ${avg}`, fontSize: 11, color: '#909399', position: 'insideEndTop' },
        data: [{ yAxis: avg }]
      },
      data: counts
    }]
  }, true)
}

/** 环形图：中心显示总数，图例带数值与占比 */
function renderDonut(key, el, data, palette) {
  const chart = getChart(key, el)
  if (!chart) return
  const total = (data || []).reduce((a, b) => a + (b.value || 0), 0)

  // hover 时让数值用「该扇区自己的颜色」，所以要按调色板下标预定义 rich 样式。
  // 坑（v3.8.9 修复）：不能写成 rich: { v: { color: p.color } } —— 那个 p 是
  // emphasis.formatter 的形参，而 rich 是同级的兄弟属性、构造 option 时就会求值，
  // 于是抛 ReferenceError: p is not defined，setOption 从未执行成功，图表整块空白。
  const rich = {
    v: { fontSize: 24, fontWeight: 600, color: '#303133', lineHeight: 30 },
    l: { fontSize: 11, color: '#909399' }
  }
  const colors = palette || []
  for (let i = 0; i < colors.length; i++) {
    rich['v' + i] = { fontSize: 24, fontWeight: 600, color: colors[i], lineHeight: 30 }
  }
  // 取到对应下标就用带色样式，取不到退回中性色，避免渲染出字面的 "vundefined"
  const valueTag = (p) => (rich['v' + p.dataIndex] ? 'v' + p.dataIndex : 'v')

  chart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: {
      orient: 'vertical',
      right: 8,
      top: 'center',
      itemWidth: 8,
      itemHeight: 8,
      itemGap: 12,
      icon: 'circle',
      textStyle: { fontSize: 12, color: '#606266' },
      formatter: (name) => {
        const item = (data || []).find(d => d.name === name)
        const pct = total ? Math.round((item.value / total) * 100) : 0
        return `${name}  ${item.value} (${pct}%)`
      }
    },
    color: palette,
    series: [{
      type: 'pie',
      radius: ['52%', '74%'],
      center: ['32%', '50%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
      label: {
        show: true,
        position: 'center',
        formatter: () => `{v|${total}}\n{l}总计`,
        rich
      },
      emphasis: {
        label: {
          show: true,
          formatter: (p) => `{${valueTag(p)}|${p.value}}\n{l}${p.name}`,
          rich
        }
      },
      data: data || []
    }]
  }, true)
}

function renderTopEquipment(key, el, data) {
  const chart = getChart(key, el)
  if (!chart) return
  const list = (data || []).slice().reverse()
  const max = maxOf(list.map(d => d.count || 0)) || 1
  chart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 8, right: 46, top: 8, bottom: 4, containLabel: true },
    xAxis: { type: 'value', show: false, max },
    yAxis: {
      type: 'category',
      data: list.map(d => d.name),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: {
        fontSize: 11,
        color: '#606266',
        width: 96,
        overflow: 'truncate'
      }
    },
    series: [{
      type: 'bar',
      barWidth: 12,
      showBackground: true,
      backgroundStyle: { color: '#f2f4f7', borderRadius: 6 },
      itemStyle: {
        borderRadius: 6,
        color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
          { offset: 0, color: '#06b6d4' },
          { offset: 1, color: '#4f7cff' }
        ])
      },
      label: {
        show: true,
        position: 'right',
        fontSize: 11,
        color: '#606266',
        formatter: '{c} 次'
      },
      data: list.map(d => d.count)
    }]
  }, true)
}

function hexToRgba(hex, alpha) {
  const h = hex.replace('#', '')
  const r = parseInt(h.substring(0, 2), 16)
  const g = parseInt(h.substring(2, 4), 16)
  const b = parseInt(h.substring(4, 6), 16)
  return `rgba(${r},${g},${b},${alpha})`
}

async function handleExport(type) {
  try {
    let resp, defaultName
    if (type === 'statistics') {
      resp = await exportStatistics({ days: rangeDays.value })
      defaultName = `统计报表_${rangeDays.value}天.xlsx`
    } else if (type === 'reservations') {
      resp = await exportReservations({})
      defaultName = '预约记录.xlsx'
    } else if (type === 'auditLogs') {
      resp = await exportAuditLogs({})
      defaultName = '审计日志.xlsx'
    }
    if (resp && resp.data instanceof Blob) {
      const filename = extractFilename(resp.headers) || defaultName
      downloadBlob(resp.data, filename)
      ElMessage.success('导出成功')
    } else {
      ElMessage.error('导出失败：响应格式异常')
    }
  } catch (e) {
    ElMessage.error('导出失败：' + (e?.message || '网络错误'))
  }
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  loadAll()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  clearTimeout(resizeTimer)
  if (rafId) cancelAnimationFrame(rafId)
  Object.values(chartMap).forEach(c => { if (!c.isDisposed()) c.dispose() })
})
</script>

<style scoped>
.stats-page { padding: 20px; }

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-bottom: 16px;
}
.header-left h2 { font-size: 20px; color: #303133; margin: 0; }
.header-sub { display: block; font-size: 12px; color: #909399; margin-top: 4px; }
.header-actions { display: flex; gap: 10px; }

/* 指标卡片 */
.kpi-row { margin-bottom: 14px; }
.kpi-card {
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  margin-bottom: 14px;
  display: flex;
  align-items: center;
  gap: 12px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04), 0 1px 2px rgba(0, 0, 0, 0.02);
  border: 1px solid #f0f2f5;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}
.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.08);
}
.kpi-icon {
  width: 40px; height: 40px;
  border-radius: 10px;
  display: flex; align-items: center; justify-content: center;
  color: #fff; flex-shrink: 0;
}
.kpi-body { min-width: 0; flex: 1; }
.kpi-label { font-size: 12px; color: #909399; }
.kpi-value {
  font-size: 24px; font-weight: 600; color: #1f2937;
  line-height: 1.25; margin-top: 2px;
  font-variant-numeric: tabular-nums;
}
.kpi-unit { font-size: 13px; font-weight: 400; color: #c0c4cc; }
.kpi-foot {
  margin-top: 4px;
  display: flex; align-items: center; gap: 6px;
  font-size: 11px; color: #a8abb2;
  white-space: nowrap; overflow: hidden;
}
.kpi-sub { color: #909399; }
.kpi-hint { color: #c0c4cc; }
.kpi-trend {
  display: inline-flex; align-items: center; gap: 2px;
  font-weight: 500;
}
.kpi-trend.up { color: #22c55e; }
.kpi-trend.down { color: #ef4444; }

/* 健康度环形 */
.health-ring {
  width: 40px; height: 40px;
  border-radius: 50%;
  flex-shrink: 0;
  display: flex; align-items: center; justify-content: center;
}
.health-inner {
  width: 30px; height: 30px;
  border-radius: 50%;
  background: #fff;
  display: flex; flex-direction: column; align-items: center; justify-content: center;
}
.health-value { font-size: 11px; font-weight: 600; color: #1f2937; line-height: 1; }
.health-label { font-size: 8px; color: #a8abb2; margin-top: 1px; }

/* 图表面板 */
.panel {
  background: #fff;
  border-radius: 12px;
  padding: 16px 18px;
  margin-bottom: 14px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04), 0 1px 2px rgba(0, 0, 0, 0.02);
  border: 1px solid #f0f2f5;
}
.panel-head {
  display: flex; align-items: center; gap: 8px;
  margin-bottom: 10px;
}
.panel-bar { width: 3px; height: 14px; border-radius: 2px; }
.panel-head h3 { font-size: 14px; font-weight: 500; color: #303133; margin: 0; }
.panel-meta {
  margin-left: auto;
  display: flex; gap: 12px;
  font-size: 11px; color: #a8abb2;
}
.panel-meta b { color: #4b5563; font-weight: 600; }

.chart-box { position: relative; width: 100%; }
.chart-inner { width: 100%; height: 300px; }
.chart-empty {
  position: absolute; inset: 0;
  display: flex; align-items: center; justify-content: center;
  font-size: 13px; color: #c0c4cc;
  pointer-events: none;
}

@media (max-width: 768px) {
  .page-header { flex-direction: column; align-items: stretch; gap: 12px; }
  .panel-meta { display: none; }
  .chart-inner { height: 260px; }
}
</style>
