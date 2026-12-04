<template>
  <div class="audit-log page-container">
    <div class="page-header">
      <h2>审计日志</h2>
      <el-button :icon="Download" @click="handleExport">导出 Excel</el-button>
    </div>

    <!-- 范围提示：实验室管理员只能检索自己的操作记录（后端强制收敛） -->
    <el-alert
      v-if="!canViewAllAudit"
      type="info"
      show-icon
      :closable="false"
      title="仅显示本人操作记录"
      description="实验室管理员可自查操作留痕，全量日志需系统管理员查看。下方「操作人」筛选对本人记录无效。"
      style="margin-bottom: 16px"
    />

    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="操作人">
          <el-input v-model="query.keyword" placeholder="昵称 / 账号" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="操作类型">
          <el-select v-model="query.action" placeholder="全部" clearable style="width: 150px">
            <el-option v-for="a in ACTION_OPTIONS" :key="a.value" :label="a.label" :value="a.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="对象类型">
          <el-select v-model="query.targetType" placeholder="全部" clearable style="width: 140px">
            <el-option v-for="t in TARGET_OPTIONS" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间范围">
          <el-date-picker
            v-model="query.dateRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始"
            end-placeholder="结束"
            value-format="YYYY-MM-DD HH:mm"
            style="width: 360px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">搜索</el-button>
          <el-button :icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="stat-card table-card">
      <el-table :data="pageData.records" v-loading="loading" stripe border>
        <el-table-column type="index" label="#" width="55" />
        <el-table-column label="操作人" width="170">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-name">{{ row.userName || (row.userId ? `用户#${row.userId}` : '系统') }}</span>
              <el-tag v-if="row.userRole" size="small" :type="roleTagType(row.userRole)">{{ roleText(row.userRole) }}</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作类型" width="140">
          <template #default="{ row }">
            <el-tag size="small" :type="actionTagType(row.action)">{{ actionDisplay(row) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="对象类型" width="110">
          <template #default="{ row }">
            <span>{{ targetText(row.targetType) || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="targetId" label="对象ID" width="90">
          <template #default="{ row }">{{ row.targetId ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="detail" label="详情" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.detail || '-' }}</template>
        </el-table-column>
        <el-table-column prop="ip" label="IP地址" width="140" />
        <el-table-column prop="createTime" label="操作时间" width="170" />
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="pageData.total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        class="pagination"
        @size-change="loadData"
        @current-change="loadData"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Refresh, Download } from '@element-plus/icons-vue'
import { getAuditLogPage, exportAuditLogs } from '@/api/system'
import { downloadBlob, extractFilename } from '@/utils/download'
import { usePermission } from '@/utils/permission'

/** 操作类型下拉：业务模块在前（后台按模块匹配），具体动作在后（后台按动作精确匹配） */
const ACTION_OPTIONS = [
  { label: '登录', value: 'LOGIN' },
  { label: '预约', value: 'RESERVATION' },
  { label: '报修', value: 'REPAIR' },
  { label: '审批', value: 'APPROVE' },
  { label: '设备管理', value: 'EQUIPMENT' },
  { label: '系统配置', value: 'CONFIG' },
  { label: '用户管理', value: 'USER' },
  { label: '创建', value: 'CREATE' },
  { label: '修改', value: 'UPDATE' },
  { label: '删除', value: 'DELETE' },
  { label: '取消', value: 'CANCEL' },
  { label: '分配', value: 'ASSIGN' },
  { label: '其他', value: 'OTHER' }
]

const TARGET_OPTIONS = [
  { label: '预约', value: 'RESERVATION' },
  { label: '设备', value: 'EQUIPMENT' },
  { label: '报修', value: 'REPAIR' },
  { label: '用户', value: 'USER' },
  { label: '黑名单', value: 'BLACKLIST' },
  { label: '预约规则', value: 'RESERVATION_RULE' },
  { label: '设备分类', value: 'EQUIPMENT_CATEGORY' }
]

const ROLE_MAP = { SYS_ADMIN: '系统管理员', ADMIN: '实验室管理员', TEACHER: '教师', STUDENT: '学生' }
const TARGET_MAP = {
  RESERVATION: '预约',
  EQUIPMENT: '设备',
  REPAIR: '报修',
  USER: '用户',
  BLACKLIST: '黑名单',
  RESERVATION_RULE: '预约规则',
  EQUIPMENT_CATEGORY: '设备分类',
  RULE: '预约规则'
}
/** 动作中文，含早期「动作_对象」复合写法的兼容 */
const ACTION_MAP = {
  LOGIN: '登录',
  CREATE: '创建',
  UPDATE: '修改',
  DELETE: '删除',
  APPROVE: '审批',
  REJECT: '驳回',
  CANCEL: '取消',
  ASSIGN: '分配',
  RESCHEDULE: '改期',
  OTHER: '其他',
  CREATE_RESERVATION: '创建预约',
  APPROVE_RESERVATION: '审批预约',
  CANCEL_RESERVATION: '取消预约',
  CREATE_USER: '新增用户',
  UPDATE_RULES: '修改规则',
  ASSIGN_REPAIR: '分配报修'
}

const loading = ref(false)
const query = reactive({ page: 1, size: 10, keyword: '', action: '', targetType: '', dateRange: [] })
const pageData = reactive({ records: [], total: 0 })

/** 全量日志仅系统管理员可见；实验室管理员由后端强制收敛到自身操作 */
const { canViewAllAudit } = usePermission()

function roleText(r) {
  return ROLE_MAP[r] || r || '未知'
}

function roleTagType(r) {
  return { SYS_ADMIN: 'danger', ADMIN: 'warning', TEACHER: 'success', STUDENT: 'primary' }[r] || 'info'
}

function targetText(t) {
  return TARGET_MAP[t] || ''
}

function actionTagType(a) {
  if (!a) return 'info'
  if (a.startsWith('CREATE')) return 'success'
  if (a.startsWith('APPROVE')) return 'primary'
  if (a.startsWith('DELETE') || a.startsWith('REJECT') || a.startsWith('CANCEL')) return 'danger'
  if (a.startsWith('LOGIN')) return 'warning'
  return 'info'
}

/** 展示文案：优先读中文映射，读不到时按下划线拆开拼接（如 FOO_BAR → FOO BAR） */
function actionDisplay(row) {
  const a = row.action
  if (!a) return '-'
  if (ACTION_MAP[a]) return ACTION_MAP[a]
  return a
}

async function loadData() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.action) params.action = query.action
    if (query.targetType) params.targetType = query.targetType
    if (query.dateRange?.length === 2) {
      params.startTime = `${query.dateRange[0]}:00`
      params.endTime = `${query.dateRange[1]}:59`
    }
    const res = await getAuditLogPage(params)
    pageData.records = res?.records || []
    pageData.total = res?.total || 0
  } catch (e) {
    ElMessage.error(e?.message || '审计日志加载失败')
    pageData.records = []
    pageData.total = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  loadData()
}

function resetQuery() {
  query.keyword = ''
  query.action = ''
  query.targetType = ''
  query.dateRange = []
  query.page = 1
  loadData()
}

async function handleExport() {
  try {
    const params = {}
    if (query.action) params.action = query.action
    if (query.targetType) params.targetType = query.targetType
    if (query.keyword) params.keyword = query.keyword
    if (query.dateRange?.length === 2) {
      params.startTime = `${query.dateRange[0]}:00`
      params.endTime = `${query.dateRange[1]}:59`
    }
    const resp = await exportAuditLogs(params)
    if (resp?.data instanceof Blob) {
      const filename = extractFilename(resp.headers) || `审计日志_${Date.now()}.xlsx`
      downloadBlob(resp.data, filename)
      ElMessage.success('导出成功')
    } else {
      ElMessage.warning('导出未返回文件')
    }
  } catch (e) {
    ElMessage.error('导出失败')
  }
}

onMounted(loadData)
</script>

<style scoped>
.audit-log { padding: 20px; }
.page-header { display: flex; justify-content: space-between; align-items: center; }
.page-header h2 { font-size: 20px; color: #303133; }
.search-bar { margin-bottom: 16px; padding: 18px 20px; }
.table-card { padding: 18px 20px 20px; }
.pagination { margin-top: 16px; justify-content: flex-end; display: flex; }
.user-cell { display: flex; align-items: center; gap: 6px; }
.user-name { white-space: nowrap; }
</style>
