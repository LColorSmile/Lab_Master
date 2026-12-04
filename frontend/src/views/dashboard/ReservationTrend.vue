<template>
  <section class="dashboard-panel trend-panel" aria-labelledby="trend-title" v-loading="loading">
    <div class="panel-heading">
      <div><h3 id="trend-title">预约趋势</h3><p>按预约创建日期统计</p></div>
      <el-select v-model="days" aria-label="预约趋势时间范围" class="trend-range" @change="loadTrend">
        <el-option :value="7" label="近 7 天" />
        <el-option :value="30" label="近 30 天" />
      </el-select>
    </div>
    <div v-if="failed" class="trend-placeholder" role="status">
      <span>预约趋势暂时无法加载</span><el-button link type="primary" @click="loadTrend">重新加载</el-button>
    </div>
    <el-empty v-else-if="!loading && !points.length" description="暂无预约趋势数据" :image-size="64" />
    <div v-show="!failed && points.length" ref="chartElement" class="trend-chart" role="img" :aria-label="chartDescription" />
  </section>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { getReservationTrend } from '@/api/statistics'
import * as echarts from '@/utils/charts'

const days = ref(7)
const points = ref([])
const loading = ref(false)
const failed = ref(false)
const chartElement = ref(null)
const chartDescription = computed(() => `近 ${days.value} 天预约数量：${points.value.map(p => `${p.date} ${p.count} 次`).join('，')}`)
let chart
let observer
let requestVersion = 0
let disposed = false

function localDate(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

async function loadTrend() {
  const version = ++requestVersion
  loading.value = true
  failed.value = false
  try {
    const data = await getReservationTrend({ days: days.value })
    if (disposed || version !== requestVersion) return
    const firstDay = new Date()
    firstDay.setDate(firstDay.getDate() - days.value + 1)
    const start = localDate(firstDay)
    const end = localDate(new Date())
    points.value = (Array.isArray(data) ? data : [])
      .filter(p => p.date >= start && p.date <= end)
      .sort((a, b) => a.date.localeCompare(b.date))
    await nextTick()
    if (disposed || version !== requestVersion || !points.value.length) return
    chart ||= echarts.init(chartElement.value)
    chart.resize()
    chart.setOption({
      animationDuration: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 300,
      color: ['#3269e8'],
      textStyle: { fontFamily: 'Segoe UI, Microsoft YaHei, sans-serif' },
      grid: { left: 12, right: 16, top: 32, bottom: 8, containLabel: true },
      tooltip: { trigger: 'axis', confine: true, backgroundColor: '#fff', borderColor: '#e5eaf2', textStyle: { color: '#172b45' } },
      xAxis: {
        type: 'category', boundaryGap: false,
        data: points.value.map(p => p.date.slice(5).replace('-', '/')),
        axisLine: { lineStyle: { color: '#e5eaf2' } }, axisTick: { show: false },
        axisLabel: { color: '#78869a', margin: 14, hideOverlap: true }
      },
      yAxis: {
        type: 'value', name: '预约数量 / 次', minInterval: 1,
        nameTextStyle: { color: '#78869a', align: 'left', padding: [0, 0, 0, -22] },
        axisLabel: { color: '#78869a' },
        splitLine: { lineStyle: { color: '#e9edf5', type: 'dashed' } }
      },
      series: [{
        name: '预约数量', type: 'line', data: points.value.map(p => p.count),
        symbol: 'circle', symbolSize: 6, showSymbol: days.value <= 7,
        lineStyle: { width: 2.5 }, itemStyle: { color: '#fff', borderColor: '#3269e8', borderWidth: 2 },
        areaStyle: { color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [{ offset: 0, color: '#3269e82e' }, { offset: 1, color: '#3269e803' }]) }
      }]
    }, true)
  } catch {
    if (!disposed && version === requestVersion) failed.value = true
  } finally {
    if (!disposed && version === requestVersion) loading.value = false
  }
}

onMounted(() => {
  observer = new ResizeObserver(() => { if (chart && !chart.isDisposed()) chart.resize() })
  observer.observe(chartElement.value)
  loadTrend()
})
onBeforeUnmount(() => {
  disposed = true
  observer?.disconnect()
  chart?.dispose()
})
</script>

<style scoped>
.trend-panel { min-height: 310px; }
.panel-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 14px; }
.panel-heading h3 { font-size: 20px; font-weight: 650; color: var(--app-text); }
.panel-heading p { margin-top: 7px; font-size: 12px; color: var(--app-muted); }
.trend-range { width: 112px; flex-shrink: 0; }
.trend-chart { height: 228px; width: 100%; }
.trend-placeholder { min-height: 220px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px; color: var(--app-muted); }
</style>
