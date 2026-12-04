<template>
  <div class="reservation-calendar page-container">
    <div class="page-header">
      <h2>预约日历</h2>
      <div class="header-actions">
        <el-select v-model="viewMode" style="width: 120px" @change="loadData">
          <el-option label="周视图" value="week" />
          <el-option label="月视图" value="month" />
          <el-option label="年视图" value="year" />
        </el-select>
        <el-select v-model="selectedEquipment" placeholder="全部设备" clearable filterable style="width: 200px" @change="loadData">
          <el-option v-for="e in equipmentList" :key="e.id" :label="e.name" :value="e.id" />
        </el-select>
        <el-button :icon="Refresh" @click="resetFilter">重置</el-button>
      </div>
    </div>

    <!-- 图表区域 -->
    <div class="stat-card calendar-card">
      <h3>📅 预约热力图 <span class="chart-hint">{{ rangeHint }}</span></h3>
      <div ref="calendarChartRef" class="chart-box"></div>
    </div>

    <!-- 管理员看完整明细；教师可看脱敏后的占用记录；学生明细只含本人预约。 -->
    <div class="stat-card list-card">
      <div class="panel-header">
        <h3>
          📋 用户预约明细
          <span v-if="!canViewAllReservations" class="scope-hint">仅显示我的预约</span>
          <span v-else-if="!isAdmin" class="scope-hint">其他用户仅显示占用信息</span>
        </h3>
        <span class="date-label">共 {{ calendarReservations.length }} 条</span>
      </div>
      <el-table :data="calendarReservations" stripe size="small" v-loading="loading">
        <el-table-column prop="equipmentName" label="设备" width="160" show-overflow-tooltip />
        <el-table-column prop="userName" label="预约人" width="100" />
        <el-table-column prop="purpose" label="用途" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import * as echarts from '@/utils/charts'
import { getEquipmentAll } from '@/api/equipment'
import { getReservationCalendar } from '@/api/reservation'
import { usePermission } from '@/utils/permission'
import { useUserStore } from '@/stores/user'
import { statusTag, statusText } from '@/utils/reservationStatus'

const { canViewAllReservations, isAdmin } = usePermission()
const userStore = useUserStore()

const viewMode = ref('month')   // week / month / year
const selectedEquipment = ref(null)
const equipmentList = ref([])
const loading = ref(false)
// 日历统一返回占用信息，仅本人及管理员能收到完整明细。
const calendarReservations = ref([])
const calendarChartRef = ref(null)
let chart = null

// 状态映射由 @/utils/reservationStatus 统一提供（原先此处漏了 EXPIRED）

// ========== 根据 viewMode 计算时间范围 ==========
function getRange() {
  const now = new Date()
  const y = now.getFullYear()
  const m = now.getMonth()
  const d = now.getDate()
  const pad = n => String(n).padStart(2, '0')

  if (viewMode.value === 'week') {
    // 本周周一到周日
    const day = now.getDay()                    // 0=周日,1=周一,...,6=周六
    const offsetToMon = day === 0 ? -6 : 1 - day
    const monday = new Date(y, m, d + offsetToMon)
    const sunday = new Date(y, m, d + offsetToMon + 6)
    const start = `${monday.getFullYear()}-${pad(monday.getMonth() + 1)}-${pad(monday.getDate())} 00:00:00`
    const end = `${sunday.getFullYear()}-${pad(sunday.getMonth() + 1)}-${pad(sunday.getDate())} 23:59:59`
    const calRange = [
      `${monday.getFullYear()}-${pad(monday.getMonth() + 1)}-${pad(monday.getDate())}`,
      `${sunday.getFullYear()}-${pad(sunday.getMonth() + 1)}-${pad(sunday.getDate())}`
    ]
    return { start, end, calRange, hint: `${calRange[0]} ~ ${calRange[1]}` }
  }

  if (viewMode.value === 'month') {
    const first = new Date(y, m, 1)
    const last = new Date(y, m + 1, 0)
    const start = `${y}-${pad(m + 1)}-01 00:00:00`
    const end = `${y}-${pad(m + 1)}-${pad(last.getDate())} 23:59:59`
    const calRange = [`${y}-${pad(m + 1)}-01`, `${y}-${pad(m + 1)}-${pad(last.getDate())}`]
    return { start, end, calRange, hint: `${y}年${m + 1}月` }
  }

  // year
  const start = `${y}-01-01 00:00:00`
  const end = `${y}-12-31 23:59:59`
  const calRange = String(y)
  return { start, end, calRange, hint: `${y}年` }
}

const rangeHint = computed(() => getRange().hint)

// ========== 重置筛选 ==========
// 回到页面初始状态：月视图 + 全部设备（曾误设为 year，点重置反而换了视图）
function resetFilter() {
  viewMode.value = 'month'
  selectedEquipment.value = null
  loadData()
}

/** 按开始时间升序，供明细表格使用 */
function sortByStartTime(records) {
  return [...records].sort(
    (a, b) => String(a.startTime || '').localeCompare(String(b.startTime || ''))
  )
}

// ========== 加载并渲染热力图 ==========
async function loadData() {
  await nextTick()
  loading.value = true
  try {
    const { start, end, calRange } = getRange()

    const calData = await getReservationCalendar({
      start,
      end,
      equipmentId: selectedEquipment.value || undefined
    }).catch(() => [])

    const list = Array.isArray(calData) ? calData : []

    // 后端返回 Reservation 列表，按日期统计数量
    const dateCountMap = {}
    for (const r of list) {
      const date = (r.startTime || '').slice(0, 10)
      if (date) dateCountMap[date] = (dateCountMap[date] || 0) + 1
    }
    const statData = Object.entries(dateCountMap).map(([date, count]) => ({ date, count }))
    renderCalendar(statData, calRange)

    // 复用同一份日历结果，避免额外请求及只取前 500 条导致的明细遗漏。
    const visible = canViewAllReservations.value ? list : list.filter(r =>
      r.userId != null && String(r.userId) === String(userStore.userInfo?.id)
    )
    calendarReservations.value = sortByStartTime(visible)
  } finally {
    loading.value = false
  }
}

function renderCalendar(data, calRange) {
  if (!calendarChartRef.value) return
  if (!chart) chart = echarts.init(calendarChartRef.value)

  const heatData = data.map(d => [d.date, d.count || 0])
  const maxVal = Math.max(5, ...data.map(d => d.count || 0))

  chart.setOption({
    tooltip: {
      formatter: p => `${p.data[0]}<br/>预约次数：<b>${p.data[1]}</b>`
    },
    visualMap: {
      min: 0,
      max: maxVal,
      calculable: false,
      orient: 'horizontal',
      right: 16,
      bottom: 0,
      inRange: { color: ['#ebedf0', '#c6e48b', '#7bc96f', '#239a3b', '#196127'] },
      textStyle: { fontSize: 11 }
    },
    calendar: {
      top: 40,
      left: 40,
      right: 40,
      cellSize: viewMode.value === 'year' ? ['auto', 18] : ['auto', 36],
      range: calRange,
      itemStyle: { borderWidth: 2, borderColor: '#fff' },
      yearLabel: { show: viewMode.value === 'year' }
    },
    series: [{
      type: 'heatmap',
      coordinateSystem: 'calendar',
      data: heatData
    }]
  }, true /* notMerge，彻底替换旧数据 */)
}

// ========== 初始化 ==========
async function loadEquipments() {
  equipmentList.value = await getEquipmentAll().catch(() => [])
}

function onResize() {
  chart?.resize()
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  loadEquipments()
  loadData()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.reservation-calendar { padding: 20px; display: flex; flex-direction: column; gap: 16px; }
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.page-header h2 { font-size: 20px; color: #303133; }
.header-actions { display: flex; flex-wrap: wrap; max-width: 100%; gap: 10px; }
.calendar-card { padding: 18px 20px; }
.calendar-card h3 { font-size: 15px; margin-bottom: 12px; color: #303133; display: flex; align-items: center; gap: 8px; }
.chart-hint { font-size: 12px; color: #909399; font-weight: normal; }
.chart-box { width: 100%; height: 280px; }
.list-card { padding: 18px 20px; }
.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.panel-header h3 { font-size: 15px; color: #303133; }
/* 学生视角：明细只含本人预约，标题右侧标注，避免与上方全局热力图的数量产生误解 */
.scope-hint {
  margin-left: 8px;
  padding: 1px 8px;
  font-size: 12px;
  font-weight: normal;
  color: #909399;
  background: #f4f4f5;
  border: 1px solid #e9e9eb;
  border-radius: 10px;
}
.date-label { font-size: 13px; color: #909399; }
</style>
