<template>
  <div class="dashboard page-container">
    <div class="page-header dashboard-heading">
      <div><h2>工作台</h2><p>{{ isAdmin ? '查看实验室运行情况与待办事项' : '查看设备状态，安排你的实验计划' }}</p></div>
      <div class="dashboard-actions">
        <el-button :icon="Tools" @click="router.push('/repair/create')">发起报修</el-button>
        <el-button type="primary" :icon="Plus" @click="router.push('/reservation/create')">新建预约</el-button>
      </div>
    </div>

    <div class="metric-grid" v-loading="summaryLoading">
      <article v-for="item in statCards" :key="item.label" class="metric-card" :title="item.hint">
        <div class="metric-icon" :class="item.tone"><el-icon><component :is="item.icon" /></el-icon></div>
        <div class="metric-copy"><h3>{{ item.label }}</h3><strong>{{ item.value ?? '—' }}</strong></div>
      </article>
    </div>
    <div v-if="summaryFailed" class="summary-error" role="status">部分概览数据暂时无法加载<el-button link type="primary" @click="loadSummary">重新加载</el-button></div>

    <div class="dashboard-grid">
      <section class="dashboard-panel reservations-panel" aria-labelledby="recent-reservations-title">
        <div class="panel-heading">
          <h3 id="recent-reservations-title">{{ isAdmin ? '最近预约' : '我的预约' }}</h3>
          <el-button link type="primary" @click="openReservations">查看全部<el-icon class="link-arrow"><ArrowRight /></el-icon></el-button>
        </div>
        <div class="reservation-tabs" role="group" aria-label="预约状态筛选">
          <button v-for="tab in reservationTabs" :key="tab.value" :class="{ active: reservationStatus === tab.value }" :aria-pressed="reservationStatus === tab.value" @click="selectReservationTab(tab.value)">{{ tab.label }}</button>
        </div>
        <div v-if="reservationsFailed" class="panel-state" role="status"><span>预约记录暂时无法加载</span><el-button link type="primary" @click="loadReservations">重新加载</el-button></div>
        <el-table v-else :data="recentReservations" v-loading="reservationsLoading" class="reservation-table" empty-text="暂无符合条件的预约">
          <el-table-column label="设备名称" min-width="160">
            <template #default="{ row }"><div class="equipment-name">{{ row.equipmentName || '未命名设备' }}</div><div class="secondary-text" :title="row.purpose">{{ row.purpose || '暂无用途说明' }}</div></template>
          </el-table-column>
          <el-table-column label="预约时段" min-width="168">
            <template #default="{ row }"><span class="reservation-time">{{ formatTimeRange(row.startTime, row.endTime) }}</span></template>
          </el-table-column>
          <el-table-column prop="userName" label="预约人" width="90" show-overflow-tooltip />
          <el-table-column label="状态" width="105">
            <template #default="{ row }"><el-tag :type="statusTag(row.status)" size="small" effect="light">{{ statusText(row.status) }}</el-tag></template>
          </el-table-column>
        </el-table>
      </section>

      <section class="dashboard-panel todo-panel" aria-labelledby="todo-title">
        <div class="panel-heading"><h3 id="todo-title">{{ isAdmin ? '待办事项' : '我的事项' }}</h3><span class="panel-caption">{{ isAdmin ? '及时跟进，有序运行' : '预约与报修进度' }}</span></div>
        <div class="todo-list">
          <button class="todo-item" @click="router.push({ path: '/reservation/list', query: isAdmin ? { status: 'PENDING' } : {} })">
            <el-icon class="todo-icon"><Calendar /></el-icon>
            <span class="todo-copy"><strong>{{ isAdmin ? '预约待审批' : '预约申请进度' }}</strong><small>{{ countText(overview.pendingReservations, isAdmin ? '条预约等待审核' : '条申请等待审核') }}</small></span>
            <span class="todo-action">{{ isAdmin ? '去处理' : '查看' }}<el-icon><ArrowRight /></el-icon></span>
          </button>
          <button class="todo-item" @click="router.push('/repair/list')">
            <el-icon class="todo-icon"><Tools /></el-icon>
            <span class="todo-copy"><strong>{{ isAdmin ? '报修待跟进' : '我的报修' }}</strong><small>{{ countText(overview.openRepairs, '条工单尚未完成') }}</small></span>
            <span class="todo-action">查看工单<el-icon><ArrowRight /></el-icon></span>
          </button>
          <button class="todo-item" @click="router.push('/reservation/calendar')">
            <el-icon class="todo-icon"><Clock /></el-icon>
            <span class="todo-copy"><strong>预约日历</strong><small>查看设备占用与实验安排</small></span>
            <span class="todo-action">查看日历<el-icon><ArrowRight /></el-icon></span>
          </button>
        </div>
      </section>

      <ReservationTrend v-if="canViewStatistics" />
      <RecentRepairs v-else />

      <section v-if="aiEnabled" class="dashboard-panel assistant-panel">
        <div class="assistant-heading"><el-icon><ChatDotRound /></el-icon><h3>AI 智能助手</h3></div>
        <p class="assistant-description">查询设备，了解预约与使用规则</p>
        <div class="assistant-suggestions">
          <el-button :icon="Search" @click="router.push({ path: '/equipment/list', query: { status: 'IDLE' } })">查找可用设备</el-button>
          <el-button :icon="Reading" @click="router.push({ path: '/ai-chat', query: { question: '请介绍实验室设备的预约流程和使用规则' } })">了解预约流程</el-button>
        </div>
        <el-button class="assistant-start" type="primary" @click="router.push('/ai-chat')">开始对话<el-icon class="link-arrow"><ArrowRight /></el-icon></el-button>
      </section>
      <section v-else class="dashboard-panel assistant-panel">
        <div class="assistant-heading"><el-icon><Calendar /></el-icon><h3>实验安排</h3></div>
        <p class="assistant-description">查看可用设备，提前规划实验时间。</p>
        <el-button class="assistant-start" type="primary" @click="router.push('/reservation/calendar')">打开预约日历<el-icon class="link-arrow"><ArrowRight /></el-icon></el-button>
      </section>

      <RecentRepairs v-if="canViewStatistics" />

      <section v-if="aiEnabled" class="dashboard-panel alert-panel" :class="{ 'wide-panel': !canViewStatistics }" v-loading="alertsLoading">
        <div class="panel-heading"><h3>AI 异常告警</h3><span v-if="aiAlerts.length" class="alert-count">{{ aiAlerts.length }} 条</span></div>
        <div v-if="alertsFailed" class="panel-state"><span>异常告警暂时无法加载</span><el-button link type="primary" @click="loadAlerts">重新加载</el-button></div>
        <div v-else-if="aiAlerts.length" class="alert-list">
          <article v-for="(alert, index) in visibleAlerts" :key="index" class="alert-item" :class="`level-${(alert.severity || 'info').toLowerCase()}`">
            <h4>{{ alert.title }}</h4><p>{{ alert.detail }}</p>
            <div v-if="alert.diagnosis || alert.action" class="alert-extra"><p v-if="alert.diagnosis"><b>研判：</b>{{ alert.diagnosis }}</p><p v-if="alert.action"><b>建议：</b>{{ alert.action }}</p></div>
          </article>
        </div>
        <div v-else class="alert-empty"><el-icon><CircleCheck /></el-icon><span>{{ alertsLoading ? '正在检查异常情况' : alertSummaryText || '暂无异常，实验室运行有序' }}</span></div>
        <el-button v-if="aiAlerts.length > ALERT_PREVIEW_COUNT" class="alert-more" link type="primary" @click="alertsExpanded = !alertsExpanded">{{ alertsExpanded ? '收起' : `展开其余 ${aiAlerts.length - ALERT_PREVIEW_COUNT} 条` }}</el-button>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, defineAsyncComponent, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { Calendar, Plus, Monitor, CircleCheck, Clock, ArrowRight, ChatDotRound, Search, Reading } from '@element-plus/icons-vue'
import Tools from '@/components/RepairIcon.vue'
import { useUserStore } from '@/stores/user'
import { usePermission } from '@/utils/permission'
import { getOverview } from '@/api/statistics'
import { getEquipmentPage } from '@/api/equipment'
import { getReservationPage } from '@/api/reservation'
import { getAiAlerts } from '@/api/ai'
import { statusTag, statusText } from '@/utils/reservationStatus'
import RecentRepairs from './RecentRepairs.vue'

// 学生工作台不展示趋势图，也无需下载图表资源。
const ReservationTrend = defineAsyncComponent(() => import('./ReservationTrend.vue'))
const router = useRouter()
const userStore = useUserStore()
const { isAdmin, isTeacher } = usePermission()
const canViewStatistics = computed(() => isAdmin.value || isTeacher.value)
const aiEnabled = computed(() => userStore.userInfo?.status !== 'DISABLED')
const overview = ref({})
const availableEquipment = ref(null)
const summaryLoading = ref(false)
const summaryFailed = ref(false)
const recentReservations = ref([])
const reservationStatus = ref('')
const reservationsLoading = ref(false)
const reservationsFailed = ref(false)
const aiAlerts = ref([])
const alertSummaryText = ref('')
const alertsLoading = ref(false)
const alertsFailed = ref(false)
const alertsExpanded = ref(false)
const ALERT_PREVIEW_COUNT = 3
let reservationRequest = 0
let disposed = false
const visibleAlerts = computed(() => alertsExpanded.value ? aiAlerts.value : aiAlerts.value.slice(0, ALERT_PREVIEW_COUNT))
const reservationTabs = [{ label: '全部预约', value: '' }, { label: '待审批', value: 'PENDING' }, { label: '已通过', value: 'APPROVED' }]

const statCards = computed(() => [
  { label: '设备总数', value: overview.value.totalEquipment, icon: Monitor, tone: 'blue', hint: '已登记实验设备' },
  { label: '可用设备', value: availableEquipment.value, icon: CircleCheck, tone: 'green', hint: '当前处于闲置状态' },
  { label: isAdmin.value ? '待审批预约' : '我的待审批', value: overview.value.pendingReservations, icon: Calendar, tone: 'amber', hint: isAdmin.value ? '等待审核处理' : '等待审核的预约申请' },
  { label: isAdmin.value ? '待跟进报修' : '我的报修', value: overview.value.openRepairs, icon: Tools, tone: 'rose', hint: '待处理及维修中的工单' }
])

function countText(value, suffix) { return value == null ? '数据暂未加载' : `${value} ${suffix}` }
function formatTimeRange(startTime, endTime) {
  const start = String(startTime || '').replace('T', ' ')
  const end = String(endTime || '').replace('T', ' ')
  if (!start) return '—'
  const startLabel = `${start.slice(5, 10).replace('-', '/')} ${start.slice(11, 16)}`
  if (!end) return startLabel
  const endLabel = start.slice(0, 10) === end.slice(0, 10) ? end.slice(11, 16) : `${end.slice(5, 10).replace('-', '/')} ${end.slice(11, 16)}`
  return `${startLabel}–${endLabel}`
}
function openReservations() {
  router.push({ path: '/reservation/list', query: reservationStatus.value ? { status: reservationStatus.value } : {} })
}
function selectReservationTab(status) {
  if (reservationStatus.value === status) return
  reservationStatus.value = status
  loadReservations()
}
async function loadSummary() {
  summaryLoading.value = true
  summaryFailed.value = false
  const [summary, available] = await Promise.allSettled([getOverview(), getEquipmentPage({ page: 1, size: 1, status: 'IDLE' })])
  if (disposed) return
  overview.value = summary.status === 'fulfilled' ? summary.value || {} : {}
  availableEquipment.value = available.status === 'fulfilled' ? available.value?.total ?? null : null
  summaryFailed.value = summary.status === 'rejected' || available.status === 'rejected'
  summaryLoading.value = false
}
async function loadReservations() {
  const version = ++reservationRequest
  reservationsLoading.value = true
  reservationsFailed.value = false
  try {
    const data = await getReservationPage({ page: 1, size: 4, status: reservationStatus.value || undefined })
    if (!disposed && version === reservationRequest) recentReservations.value = Array.isArray(data?.records) ? data.records : []
  } catch {
    if (!disposed && version === reservationRequest) reservationsFailed.value = true
  } finally {
    if (!disposed && version === reservationRequest) reservationsLoading.value = false
  }
}
async function loadAlerts() {
  if (!aiEnabled.value) return
  alertsLoading.value = true
  alertsFailed.value = false
  try {
    const data = await getAiAlerts({ days: 30 })
    if (disposed) return
    aiAlerts.value = data?.anomalies || []
    alertSummaryText.value = data?.summaryText || ''
  } catch { if (!disposed) alertsFailed.value = true }
  finally { if (!disposed) alertsLoading.value = false }
}
onMounted(() => {
  loadSummary()
  loadReservations()
  loadAlerts()
})
onBeforeUnmount(() => { disposed = true })
</script>

<style scoped>
.dashboard { max-width: 1800px; margin: 0 auto; }
.dashboard-heading p { color: var(--app-muted); font-size: 14px; margin-top: 8px; }
.dashboard-actions { display: flex; gap: 12px; }
.dashboard-actions .el-button { height: 40px; padding: 0 18px; margin-left: 0; }
.metric-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 20px; margin-bottom: 24px; }
.metric-card { display: flex; align-items: center; gap: 18px; padding: 21px 22px; border-radius: var(--app-radius); border: 1px solid var(--app-border); background: #fff; min-width: 0; }
.metric-icon { width: 58px; height: 58px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.metric-icon .el-icon { font-size: 30px; }
.metric-icon.blue { color: #3269e8; background: #eef3ff; }
.metric-icon.green { color: #26945e; background: #eef8f1; }
.metric-icon.amber { color: #c1841c; background: #fff7e8; }
.metric-icon.rose { color: #d95362; background: #fff1f3; }
.metric-copy { min-width: 0; }
.metric-copy h3 { font-size: 15px; color: #526078; font-weight: 500; white-space: nowrap; }
.metric-copy strong { display: block; font-size: 36px; line-height: 1.25; margin-top: 4px; font-weight: 650; font-variant-numeric: tabular-nums; letter-spacing: -.5px; }
.summary-error { display: flex; align-items: center; gap: 12px; margin: -10px 0 18px; color: #a66f16; font-size: 13px; }
.dashboard-grid { display: grid; grid-template-columns: minmax(0, 1.9fr) minmax(300px, 1fr); gap: 22px; align-items: stretch; }
.dashboard-panel { min-width: 0; padding: 22px; background: #fff; border: 1px solid var(--app-border); border-radius: var(--app-radius); box-shadow: 0 2px 6px #172b4503; }
.panel-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 20px; }
.panel-heading h3, .assistant-heading h3 { font-size: 20px; font-weight: 650; letter-spacing: .2px; }
.panel-caption { font-size: 11px; color: #8b97a9; }
.link-arrow { margin-left: 7px; }
.reservations-panel { min-height: 352px; }
.reservation-tabs { display: flex; gap: 10px; margin-bottom: 16px; }
.reservation-tabs button { border: 1px solid #dce3ee; color: #526078; background: #fff; border-radius: 7px; padding: 7px 15px; font-size: 13px; cursor: pointer; transition: background .15s; }
.reservation-tabs button:hover { color: #3269e8; border-color: #a7bef5; }
.reservation-tabs button.active { color: #fff; border-color: #3269e8; background: #3269e8; box-shadow: 0 2px 5px #3269e820; }
.reservation-table { border-radius: 8px; }
.equipment-name { font-size: 14px; line-height: 20px; font-weight: 600; color: #263750; }
.secondary-text { font-size: 12px; line-height: 18px; color: #8b97a9; white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
.reservation-time { font-size: 13px; font-variant-numeric: tabular-nums; }
.reservation-table :deep(.el-table__cell) { font-size: 13px; }
.dashboard .reservation-table :deep(td.el-table__cell) { padding: 6px 0; }
.dashboard .reservation-table :deep(th.el-table__cell) { padding: 8px 0; }
.todo-panel { display: flex; flex-direction: column; }
.todo-list { flex: 1; display: flex; flex-direction: column; justify-content: space-around; }
.todo-item { width: 100%; display: flex; align-items: center; gap: 14px; padding: 23px 0; border: 0; background: none; border-bottom: 1px solid var(--app-border); text-align: left; cursor: pointer; }
.todo-item:last-child { border-bottom: 0; }
.todo-icon { color: #3269e8; font-size: 29px; flex-shrink: 0; }
.todo-copy { display: flex; flex-direction: column; gap: 9px; flex: 1; min-width: 0; }
.todo-copy strong { font-size: 14px; color: #263750; font-weight: 600; }
.todo-copy small { font-size: 12px; color: var(--app-muted); line-height: 1.5; }
.todo-action { font-size: 12px; display: inline-flex; align-items: center; gap: 5px; color: #3269e8; white-space: nowrap; }
.todo-item:hover .todo-copy strong { color: #3269e8; }
.assistant-panel { display: flex; flex-direction: column; justify-content: center; min-height: 310px; }
.assistant-heading { display: flex; align-items: center; gap: 12px; }
.assistant-heading .el-icon { font-size: 31px; color: #3269e8; }
.assistant-description { color: var(--app-muted); font-size: 13px; line-height: 1.8; margin: 12px 0 26px; }
.assistant-suggestions { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 22px; }
.assistant-suggestions .el-button { flex: 1; margin-left: 0; font-size: 12px; padding: 0 9px; height: 38px; }
.assistant-start { width: 100%; height: 42px; margin-top: auto; }
.panel-state { min-height: 200px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px; font-size: 13px; color: var(--app-muted); }
.alert-panel { display: flex; flex-direction: column; max-height: 365px; }
.alert-count { font-size: 12px; color: #78869a; background: #f2f5fa; border-radius: 12px; padding: 3px 9px; }
.alert-list { min-height: 0; overflow-y: auto; padding-right: 4px; flex: 1; }
.alert-item { border-left: 3px solid #b5c9f6; border-radius: 5px; background: #f6f8fd; padding: 11px 13px; margin-bottom: 10px; }
.alert-item.level-warning, .alert-item.level-high { border-color: #e7bc6d; background: #fffbf3; }
.alert-item.level-danger { border-color: #e68c96; background: #fff6f7; }
.alert-item h4 { font-size: 13px; font-weight: 600; margin-bottom: 5px; }
.alert-item p { font-size: 12px; color: #78869a; line-height: 1.7; }
.alert-extra { border-top: 1px dashed #e5eaf2; padding-top: 6px; margin-top: 7px; }
.alert-extra b { font-weight: 500; color: #526078; }
.alert-empty { flex: 1; display: flex; align-items: center; justify-content: center; gap: 10px; padding: 30px 0; color: #78869a; font-size: 13px; line-height: 1.8; }
.alert-empty .el-icon { color: #26945e; font-size: 23px; flex-shrink: 0; }
.alert-more { flex-shrink: 0; padding-top: 12px; margin: 8px 0 0; border-top: 1px solid var(--app-border); }
.wide-panel { grid-column: 1 / -1; }
@media (max-width: 1350px) {
  .metric-card { padding: 18px; gap: 13px; }
  .metric-icon { width: 46px; height: 46px; }
  .metric-icon .el-icon { font-size: 26px; }
  .metric-copy strong { font-size: 30px; }
  .panel-caption { display: none; }
  .dashboard-panel { padding: 20px; }
}
@media (max-width: 1150px) {
  .metric-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .dashboard-grid { grid-template-columns: minmax(0, 1fr); }
  .todo-item { padding: 18px 0; }
  .assistant-panel { min-height: 240px; }
  .assistant-suggestions .el-button { flex: none; padding: 0 18px; }
}
@media (max-width: 767px) {
  .dashboard-heading { align-items: flex-start; }
  .dashboard-heading p { font-size: 12px; }
  .dashboard-actions { width: 100%; gap: 10px; }
  .dashboard-actions .el-button { flex: 1; }
  .metric-grid { gap: 12px; margin-bottom: 18px; }
  .metric-card { padding: 16px 12px; gap: 10px; align-items: flex-start; }
  .metric-icon { width: 34px; height: 34px; border-radius: 8px; }
  .metric-icon .el-icon { font-size: 21px; }
  .metric-copy h3 { font-size: 12px; }
  .metric-copy strong { font-size: 28px; }
  .dashboard-grid { gap: 16px; }
  .dashboard-panel { padding: 18px 16px; }
  .panel-heading h3, .assistant-heading h3 { font-size: 17px; }
  .reservation-tabs { gap: 8px; }
  .reservation-tabs button { padding: 7px 12px; }
}
</style>
