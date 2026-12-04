<template>
  <section class="dashboard-panel repairs-panel">
    <div class="panel-heading"><h3>最近报修</h3><el-button link type="primary" @click="router.push('/repair/list')">查看全部<el-icon class="link-arrow"><ArrowRight /></el-icon></el-button></div>
    <div v-if="failed" class="panel-state" role="status"><span>报修记录暂时无法加载</span><el-button link type="primary" @click="loadRepairs">重新加载</el-button></div>
    <el-table v-else :data="repairs" v-loading="loading" empty-text="暂无报修记录">
      <el-table-column prop="title" label="工单标题" min-width="140" show-overflow-tooltip />
      <el-table-column prop="equipmentName" label="设备" min-width="120" show-overflow-tooltip />
      <el-table-column label="优先级" width="75"><template #default="{ row }"><span :class="['priority', row.priority?.toLowerCase()]">{{ priorityText(row.priority) }}</span></template></el-table-column>
      <el-table-column label="状态" width="90"><template #default="{ row }"><el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="66"><template #default="{ row }"><el-button link type="primary" @click="router.push(`/repair/detail/${row.id}`)">查看</el-button></template></el-table-column>
    </el-table>
  </section>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight } from '@element-plus/icons-vue'
import { getRepairPage } from '@/api/repair'

const router = useRouter()
const repairs = ref([])
const loading = ref(false)
const failed = ref(false)
let disposed = false
function statusTag(s) { return { PENDING: 'warning', PROCESSING: 'primary', DONE: 'success', CLOSED: 'info' }[s] || 'info' }
function statusText(s) { return { PENDING: '待处理', PROCESSING: '维修中', DONE: '已完成', CLOSED: '已关闭' }[s] || s }
function priorityText(p) { return { HIGH: '高', MEDIUM: '中', LOW: '低' }[p] || p }
async function loadRepairs() {
  loading.value = true
  failed.value = false
  try {
    const data = await getRepairPage({ page: 1, size: 4 })
    if (!disposed) repairs.value = Array.isArray(data?.records) ? data.records : []
  } catch { if (!disposed) failed.value = true }
  finally { if (!disposed) loading.value = false }
}
onMounted(loadRepairs)
onBeforeUnmount(() => { disposed = true })
</script>

<style scoped>
.panel-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 20px; }
.panel-heading h3 { font-size: 20px; font-weight: 650; }
.link-arrow { margin-left: 7px; }
.panel-state { min-height: 200px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px; font-size: 13px; color: var(--app-muted); }
.priority { font-size: 12px; color: #78869a; }
.priority.high { color: #d95362; }
.priority.medium { color: #c1841c; }
</style>
