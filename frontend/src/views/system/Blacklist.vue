<template>
  <div class="blacklist page-container">
    <div class="page-header">
      <h2>黑名单管理</h2>
      <el-button v-if="isSysAdmin" type="primary" :icon="Plus" @click="openDialog">添加黑名单</el-button>
    </div>

    <!-- 黑名单规则配置已独立成页（左侧「黑名单管理 → 黑名单规则配置」）：
         规则改的是全体用户的履约与拉黑口径，属于系统配置，不再嵌在列表页里 -->
    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="对象类型">
          <el-select v-model="query.type" placeholder="全部" clearable style="width: 140px">
            <el-option label="用户" value="USER" />
            <el-option label="设备" value="EQUIPMENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="生效状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 140px">
            <el-option label="生效中" value="ACTIVE" />
            <el-option label="已过期" value="EXPIRED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="loadData">搜索</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="stat-card table-card">
      <el-table :data="pageData.records" v-loading="loading" stripe border>
        <el-table-column type="index" label="#" width="55" />
        <el-table-column prop="type" label="类型" width="90">
          <template #default="{ row }">
            <el-tag :type="row.type === 'USER' ? 'primary' : 'success'" size="small">
              {{ row.type === 'USER' ? '用户' : '设备' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="targetName" label="对象" min-width="160" show-overflow-tooltip />
        <el-table-column prop="reason" label="拉黑原因" min-width="180" show-overflow-tooltip />
        <el-table-column label="有效期" width="170">
          <template #default="{ row }">
            {{ row.expireTime || '永久' }}
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'danger' : 'info'" size="small">
              {{ row.status === 'ACTIVE' ? '生效中' : '已过期' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdByName" label="操作人" width="110" show-overflow-tooltip />
        <el-table-column prop="createTime" label="创建时间" width="160" />
        <el-table-column v-if="isSysAdmin" label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small" @click="handleDelete(row)">移出</el-button>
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

    <!-- 添加黑名单弹窗 -->
    <el-dialog v-model="dialogVisible" title="添加黑名单" width="720px" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="对象类型">
          <el-radio-group v-model="form.type" @change="handleTypeChange">
            <el-radio-button value="USER">用户</el-radio-button>
            <el-radio-button value="EQUIPMENT">设备</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <!-- 用户模式：从所有未拉黑用户中选择 -->
        <el-form-item v-if="form.type === 'USER'" label="选择用户" prop="userId">
          <el-select
            v-model="form.userId"
            filterable
            :loading="usersLoading"
            placeholder="搜索并选择要拉黑的用户"
            style="width: 100%"
          >
            <el-option
              v-for="u in availableUsers"
              :key="u.id"
              :value="u.id"
              :label="`${u.nickname || u.username}（${u.username}）`"
            >
              <span style="float: left">{{ u.nickname || u.username }}（{{ u.username }}）</span>
              <span style="float: right; color: var(--el-text-color-secondary); font-size: 12px">
                {{ roleLabel(u.role) }}<template v-if="u.status === 'DISABLED'"> · 已禁用</template>
              </span>
            </el-option>
          </el-select>
        </el-form-item>

        <!-- 设备模式：带筛选的分页表格单选 -->
        <template v-else>
          <el-form-item label="筛选设备">
            <div class="equip-filter">
              <el-input
                v-model="equipQuery.name"
                placeholder="设备名称"
                clearable
                style="width: 180px"
                @keyup.enter="searchEquipments"
                @clear="searchEquipments"
              />
              <el-select
                v-model="equipQuery.categoryId"
                placeholder="全部分类"
                clearable
                style="width: 150px"
                @change="searchEquipments"
              >
                <el-option v-for="c in categories" :key="c.id" :value="c.id" :label="c.name" />
              </el-select>
              <el-select
                v-model="equipQuery.status"
                placeholder="全部状态"
                clearable
                style="width: 130px"
                @change="searchEquipments"
              >
                <el-option label="闲置" value="IDLE" />
                <el-option label="在用" value="WORKING" />
                <el-option label="故障" value="FAULT" />
                <el-option label="停用" value="DISABLED" />
              </el-select>
              <el-button :icon="Search" @click="searchEquipments">查询</el-button>
            </div>
          </el-form-item>
          <el-form-item label="选择设备" prop="equipmentId">
            <el-table
              :data="equipData.records"
              v-loading="equipLoading"
              highlight-current-row
              border
              max-height="260"
              style="width: 100%"
              @current-change="handleEquipRowChange"
            >
              <el-table-column width="40">
                <template #default="{ row }">
                  <el-radio :value="row.id" v-model="form.equipmentId"><span></span></el-radio>
                </template>
              </el-table-column>
              <el-table-column prop="name" label="名称" min-width="140" show-overflow-tooltip />
              <el-table-column prop="categoryName" label="分类" width="100" />
              <el-table-column prop="location" label="位置" width="90" />
              <el-table-column prop="status" label="状态" width="80">
                <template #default="{ row }">
                  <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
            <el-pagination
              v-model:current-page="equipQuery.page"
              :page-size="5"
              :total="equipData.total"
              layout="total, prev, pager, next"
              class="pagination"
              @current-change="loadEquipments"
            />
          </el-form-item>
        </template>

        <el-form-item label="拉黑原因" prop="reason">
          <el-input
            v-model="form.reason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请说明具体拉黑原因（必填），例如：多次爽约未取消 / 人为损坏设备待赔偿"
          />
        </el-form-item>
        <el-form-item label="到期时间">
          <el-date-picker
            v-model="form.expireTime"
            type="datetime"
            placeholder="留空表示永久，直到管理员手动移出"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DD HH:mm:ss"
            :disabled-date="(d) => d.getTime() < Date.now() - 86400000"
            style="width: 100%"
          />
          <div class="form-tip">到期后黑名单自动失效，无需手动操作；留空 = 永久生效，只能由系统管理员移出。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定拉黑</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import {
  getBlacklistPage, createBlacklist, deleteBlacklist, getAvailableBlacklistUsers
} from '@/api/system'
import { getEquipmentPage, getCategoryList } from '@/api/equipment'
import { usePermission } from '@/utils/permission'

const { isSysAdmin } = usePermission()

const loading = ref(false)
const dialogVisible = ref(false)
const submitting = ref(false)
const query = reactive({ page: 1, size: 10, type: '', status: '' })
const pageData = reactive({ records: [], total: 0 })

// ===== 用户选择 =====
const availableUsers = ref([])
const usersLoading = ref(false)

// ===== 设备选择 =====
const categories = ref([])
const equipLoading = ref(false)
const equipQuery = reactive({ page: 1, name: '', categoryId: null, status: '' })
const equipData = reactive({ records: [], total: 0 })

const formRef = ref(null)
const form = reactive({ type: 'USER', userId: null, equipmentId: null, reason: '', expireTime: null })

const formRules = {
  userId: [{ required: true, message: '请选择要拉黑的用户', trigger: 'change' }],
  equipmentId: [{ required: true, message: '请在上方列表中选择要拉黑的设备', trigger: 'change' }],
  reason: [{ required: true, message: '请填写拉黑原因', trigger: 'blur' }]
}

const roleLabel = (r) => ({ SYS_ADMIN: '系统管理员', ADMIN: '管理员', TEACHER: '教师', STUDENT: '学生' }[r] || r)
const statusLabel = (s) => ({ IDLE: '闲置', WORKING: '在用', FAULT: '故障', DISABLED: '停用' }[s] || s)
const statusTagType = (s) => ({ IDLE: 'info', WORKING: 'success', FAULT: 'danger', DISABLED: 'warning' }[s] || 'info')

async function loadData() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.type) params.type = query.type
    if (query.status) params.status = query.status
    Object.assign(pageData, await getBlacklistPage(params))
  } finally {
    loading.value = false
  }
}

async function openDialog() {
  Object.assign(form, { type: 'USER', userId: null, equipmentId: null, reason: '', expireTime: null })
  formRef.value?.resetFields?.()
  dialogVisible.value = true
  if (form.type === 'USER') await loadAvailableUsers()
}

function handleTypeChange() {
  form.userId = null
  form.equipmentId = null
  if (form.type === 'USER' && availableUsers.value.length === 0) loadAvailableUsers()
  if (form.type === 'EQUIPMENT') {
    if (categories.value.length === 0) loadCategories()
    searchEquipments()
  }
}

async function loadAvailableUsers() {
  usersLoading.value = true
  try {
    availableUsers.value = await getAvailableBlacklistUsers()
  } finally {
    usersLoading.value = false
  }
}

async function loadCategories() {
  try {
    categories.value = await getCategoryList()
  } catch { /* 下拉加载失败不阻塞 */ }
}

function searchEquipments() {
  equipQuery.page = 1
  loadEquipments()
}

async function loadEquipments() {
  equipLoading.value = true
  try {
    const params = { page: equipQuery.page, size: 5 }
    if (equipQuery.name) params.name = equipQuery.name
    if (equipQuery.categoryId) params.categoryId = equipQuery.categoryId
    if (equipQuery.status) params.status = equipQuery.status
    Object.assign(equipData, await getEquipmentPage(params))
  } finally {
    equipLoading.value = false
  }
}

function handleEquipRowChange(row) {
  if (row) form.equipmentId = row.id
}

async function handleSubmit() {
  await formRef.value.validate()
  const payload = {
    type: form.type,
    reason: form.reason.trim(),
    expireTime: form.expireTime || null
  }
  if (form.type === 'USER') payload.userId = form.userId
  else payload.equipmentId = form.equipmentId

  submitting.value = true
  try {
    await createBlacklist(payload)
    ElMessage.success('已加入黑名单')
    dialogVisible.value = false
    loadData()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确定将「${row.targetName}」移出黑名单吗？`, '提示', { type: 'warning' })
  await deleteBlacklist(row.id)
  ElMessage.success('已移出黑名单')
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.blacklist { padding: 20px; }
.page-header { display: flex; justify-content: space-between; align-items: center; }
.page-header h2 { font-size: 20px; color: #303133; }
.search-bar { margin-bottom: 16px; padding: 18px 20px; }
.table-card { padding: 18px 20px 20px; }
.pagination { margin-top: 16px; justify-content: flex-end; display: flex; }
.equip-filter { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.form-tip { font-size: 12px; color: var(--el-text-color-secondary); line-height: 1.6; margin-top: 4px; }
</style>
