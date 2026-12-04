<template>
  <div class="repair-list page-container">
    <div class="page-header">
      <div><h2>报修工单</h2><p class="page-description">记录设备问题，跟进维修进度</p></div>
      <el-button type="primary" :icon="Plus" @click="$router.push('/repair/create')">发起报修</el-button>
    </div>

    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="优先级">
          <el-select v-model="query.priority" placeholder="全部" clearable style="width: 120px">
            <el-option label="高" value="HIGH" />
            <el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
            <el-option label="待处理" value="PENDING" />
            <el-option label="维修中" value="PROCESSING" />
            <el-option label="已完成" value="DONE" />
            <el-option label="已关闭" value="CLOSED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="loadData">搜索</el-button>
          <el-button :icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="stat-card table-card">
      <el-table :data="pageData.records" v-loading="loading">
        <el-table-column type="index" label="#" width="55" />
        <el-table-column prop="title" label="工单标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="equipmentName" label="设备" width="140" />
        <el-table-column prop="reporterName" label="报修人" width="100" />
        <el-table-column prop="priority" label="优先级" width="90">
          <template #default="{ row }">
            <el-tag :type="row.priority === 'HIGH' ? 'danger' : row.priority === 'MEDIUM' ? 'warning' : 'info'" size="small">
              {{ priorityText(row.priority) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="160" />
        <el-table-column label="操作" width="180" :fixed="isNarrow ? false : 'right'">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="$router.push(`/repair/detail/${row.id}`)">查看</el-button>
            <template v-if="isTech && row.status === 'PENDING'">
              <el-button link type="success" size="small" @click="handleAssign(row)">接单</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="pageData.total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next, jumper"
        class="pagination"
        @size-change="loadData"
        @current-change="loadData"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Refresh } from '@element-plus/icons-vue'
import { usePermission } from '@/utils/permission'
import { useNarrowScreen } from '@/utils/useNarrowScreen'
import { getRepairPage, assignRepair } from '@/api/repair'

const { isAdmin: isTech } = usePermission()
const isNarrow = useNarrowScreen()
const loading = ref(false)
const query = reactive({ page: 1, size: 10, priority: '', status: '' })
const pageData = reactive({ records: [], total: 0 })

function priorityText(p) {
  return { HIGH: '高', MEDIUM: '中', LOW: '低' }[p] || p
}
function statusTag(s) {
  return { PENDING: 'warning', PROCESSING: 'primary', DONE: 'success', CLOSED: 'info' }[s] || 'info'
}
function statusText(s) {
  return { PENDING: '待处理', PROCESSING: '维修中', DONE: '已完成', CLOSED: '已关闭' }[s] || s
}

async function loadData() {
  loading.value = true
  try {
    const res = await getRepairPage(query)
    Object.assign(pageData, res || { records: [], total: 0 })
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.priority = ''
  query.status = ''
  query.page = 1
  loadData()
}

async function handleAssign(row) {
  await ElMessageBox.confirm(`接单：#${row.id} ${row.title}`, '提示', { type: 'warning' })
  await assignRepair(row.id)
  ElMessage.success('已接单')
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.repair-list { padding: 20px; }
.search-bar { margin-bottom: 16px; padding: 18px 20px; }
.table-card { padding: 18px 20px 20px; }
.pagination { margin-top: 16px; justify-content: flex-end; display: flex; }
</style>
