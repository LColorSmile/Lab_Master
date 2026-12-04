<template>
  <div class="equipment-list page-container">
    <div class="page-header">
      <div><h2>设备管理</h2><p class="page-description">查找实验设备，查看状态与使用记录</p></div>
      <el-button v-if="isAdmin" type="primary" :icon="Plus" @click="openDialog()">新增设备</el-button>
    </div>

    <!-- 搜索区 -->
    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query" class="search-form">
        <el-form-item label="设备名称">
          <el-input v-model="query.name" placeholder="输入名称" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item label="设备分类">
          <el-select v-model="query.categoryId" placeholder="全部分类" clearable style="width: 160px">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
            <el-option label="在用" value="WORKING" />
            <el-option label="闲置" value="IDLE" />
            <el-option label="故障" value="FAULT" />
            <el-option label="停用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="loadData">搜索</el-button>
          <el-button :icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
      <!-- 视图切换与筛选放在同一工具区 -->
      <div class="view-switch">
        <el-radio-group v-model="viewMode" size="default">
          <el-radio-button value="list">设备列表</el-radio-button>
          <el-radio-button value="summary">按名称汇总</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <!-- 列表视图 -->
    <div v-if="viewMode === 'list'" class="stat-card table-card">
      <el-table :data="pageData.records" v-loading="loading">
        <el-table-column type="index" label="#" width="55" />
        <el-table-column prop="name" label="设备名称 / 型号" min-width="190">
          <template #default="{ row }"><div class="device-name">{{ row.name }}</div><div class="device-model">{{ row.model || '暂无型号' }}</div></template>
        </el-table-column>
        <el-table-column prop="categoryName" label="分类" width="110" />
        <el-table-column prop="location" label="存放位置" width="140" show-overflow-tooltip />
        <el-table-column prop="purchaseDate" label="购入日期" width="120" />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="使用统计" width="160">
          <template #default="{ row }">
            <div class="usage-stat">
              <div class="usage-item"><el-icon :size="12" color="#3269e8"><Calendar /></el-icon> {{ row.reservationCount ?? 0 }} 次预约</div>
              <div class="usage-item"><el-icon :size="12" color="#67c23a"><Clock /></el-icon> {{ formatHours(row.totalHours) }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" :width="isAdmin ? 220 : 100" :fixed="isNarrow ? false : 'right'">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="isAdmin" link type="primary" size="small" @click="openDialog(row)">编辑</el-button>
            <el-button v-if="isAdmin" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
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

    <!-- 汇总视图：按设备名称聚合显示数量 + 状态分布 -->
    <div v-if="viewMode === 'summary'" class="stat-card table-card">
      <div v-if="summaryLoading" style="text-align:center;padding:40px;color:#909399">加载中...</div>
      <div v-else-if="summaryList.length === 0" class="empty-tip" style="text-align:center;padding:40px;color:#909399">暂无设备数据</div>
      <div v-else class="summary-grid">
        <div v-for="item in summaryList" :key="item.name" class="summary-card">
          <div class="summary-card-header">
            <span class="summary-name">{{ item.name }}</span>
            <el-tag type="info" size="small">共 {{ item.total }} 台</el-tag>
          </div>
          <div class="summary-status-tags">
            <el-tag v-if="item.statusCount.WORKING > 0" type="success" size="small" class="status-tag">
              在用 {{ item.statusCount.WORKING }}
            </el-tag>
            <el-tag v-if="item.statusCount.IDLE > 0" type="info" size="small" class="status-tag">
              闲置 {{ item.statusCount.IDLE }}
            </el-tag>
            <el-tag v-if="item.statusCount.FAULT > 0" type="danger" size="small" class="status-tag">
              故障 {{ item.statusCount.FAULT }}
            </el-tag>
            <el-tag v-if="item.statusCount.DISABLED > 0" type="info" size="small" class="status-tag">
              停用 {{ item.statusCount.DISABLED }}
            </el-tag>
          </div>
        </div>
      </div>
    </div>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑设备' : '新增设备'" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="设备名称" prop="name">
          <el-input v-model="form.name" placeholder="如：高速离心机" />
        </el-form-item>
        <el-form-item label="型号" prop="model">
          <el-input v-model="form.model" placeholder="可选，如：S-3000" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="设备分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="存放位置" prop="location">
          <el-input v-model="form.location" placeholder="如：A栋301" />
        </el-form-item>
        <el-form-item label="购入日期" prop="purchaseDate">
          <el-date-picker v-model="form.purchaseDate" type="date" style="width: 100%" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="设备状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="在用" value="WORKING" />
            <el-option label="闲置" value="IDLE" />
            <el-option label="故障" value="FAULT" />
            <el-option label="停用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 设备详情抽屉 -->
    <el-drawer v-model="drawerVisible" title="设备详情" size="520px" destroy-on-close>
      <div v-if="currentDetail" class="detail-drawer">
        <div class="detail-header">
          <h3>{{ currentDetail.name }}</h3>
          <el-tag :type="statusTag(currentDetail.status)" size="large">{{ statusText(currentDetail.status) }}</el-tag>
        </div>

        <el-descriptions :column="1" border class="detail-desc">
          <el-descriptions-item label="设备ID">{{ currentDetail.id }}</el-descriptions-item>
          <el-descriptions-item label="型号">{{ currentDetail.model || '-' }}</el-descriptions-item>
          <el-descriptions-item label="分类">{{ currentDetail.categoryName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="存放位置">{{ currentDetail.location || '-' }}</el-descriptions-item>
          <el-descriptions-item label="购入日期">{{ currentDetail.purchaseDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="备注">{{ currentDetail.remark || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div class="detail-section">
          <h4>📊 使用统计</h4>
          <div class="usage-cards">
            <div class="usage-card">
              <div class="usage-num">{{ currentDetail.reservationCount ?? 0 }}</div>
              <div class="usage-label">已批准预约次数</div>
            </div>
            <div class="usage-card">
              <div class="usage-num">{{ formatHours(currentDetail.totalHours) }}</div>
              <div class="usage-label">实际使用时长</div>
            </div>
          </div>
          <div class="snapshot-date">
            按当前记录统计；使用时长仅计入已完成签到、签退的预约。
          </div>
        </div>

        <div class="detail-section">
          <h4>🕐 {{ isAdmin ? '最近预约记录' : '我的最近预约记录' }}</h4>
          <el-table :data="currentDetail.recentReservations || []" size="small" border>
            <el-table-column prop="userName" label="预约人" width="100" />
            <el-table-column prop="startTime" label="开始时间" width="150" />
            <el-table-column prop="endTime" label="结束时间" width="150" />
            <el-table-column prop="purpose" label="用途" show-overflow-tooltip />
          </el-table>
          <div v-if="!currentDetail.recentReservations?.length" class="empty-tip">暂无预约记录</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useNarrowScreen } from '@/utils/useNarrowScreen'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Refresh, Calendar, Clock } from '@element-plus/icons-vue'
import { usePermission } from '@/utils/permission'
import {
  getEquipmentPage,
  getEquipmentAll,
  createEquipment,
  updateEquipment,
  deleteEquipment,
  getCategoryList,
  getEquipmentDetail
} from '@/api/equipment'

const { isAdmin } = usePermission()

// 视图模式：list / summary
const viewMode = ref('list')
const summaryLoading = ref(false)
const summaryList = ref([])

const loading = ref(false)
const submitLoading = ref(false)
const dialogVisible = ref(false)
const drawerVisible = ref(false)
const currentDetail = ref(null)
const formRef = ref(null)
const categories = ref([])

const query = reactive({ page: 1, size: 10, name: '', categoryId: '', status: '' })
const route = useRoute()
const isNarrow = useNarrowScreen()
const pageData = reactive({ records: [], total: 0 })
const form = reactive({})

const formRules = {
  model: [{ max: 100, message: '设备型号不能超过100个字符', trigger: 'blur' }],
  name: [{ required: true, message: '请输入设备名称', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

function statusTag(s) {
  const map = { WORKING: 'success', IDLE: 'info', FAULT: 'danger', DISABLED: 'info' }
  return map[s] || 'info'
}
function statusText(s) {
  const map = { WORKING: '在用', IDLE: '闲置', FAULT: '故障', DISABLED: '停用' }
  return map[s] || s
}

function formatHours(hours) {
  if (!hours || hours <= 0) return '0 小时'
  if (hours < 1) return `${Math.round(hours * 60)} 分钟`
  return `${hours.toFixed(1)} 小时`
}

async function loadData() {
  loading.value = true
  try {
    const res = await getEquipmentPage(query)
    Object.assign(pageData, res || { records: [], total: 0 })
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  categories.value = await getCategoryList().catch(() => [])
}

function resetQuery() {
  query.name = ''
  query.categoryId = ''
  query.status = ''
  query.page = 1
  loadData()
}

function openDialog(row) {
  Object.keys(form).forEach(k => delete form[k])
  if (row) Object.assign(form, row)
  else Object.assign(form, { name: '', model: '', categoryId: '', location: '', status: 'IDLE', remark: '' })
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitLoading.value = true
  try {
    if (form.id) await updateEquipment(form.id, form)
    else await createEquipment(form)
    ElMessage.success(form.id ? '更新成功' : '新增成功')
    dialogVisible.value = false
    loadData()
  } finally {
    submitLoading.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确定要删除设备「${row.name}」吗？`, '提示', { type: 'warning' })
  await deleteEquipment(row.id)
  ElMessage.success('删除成功')
  loadData()
}

async function openDetail(row) {
  currentDetail.value = { ...row, recentReservations: [] }
  drawerVisible.value = true
  try {
    const detail = await getEquipmentDetail(row.id)
    if (detail) {
      currentDetail.value = {
        ...row,
        ...detail,
        // 统计字段优先用后端返回的
        reservationCount: detail.reservationCount ?? row.reservationCount ?? 0,
        totalHours: detail.totalHours ?? row.totalHours ?? 0,
        // 最近预约用后端返回的
        recentReservations: detail.recentReservations || []
      }
    }
  } catch (e) {
    // 后端没返回统计，保留行数据（可能也是 0）
  }
}

/** 加载汇总视图：按设备名称聚合各状态数量 */
async function loadSummary() {
  summaryLoading.value = true
  try {
    const all = await getEquipmentAll()
    // 按名称分组
    const grouped = {}
    for (const eq of all) {
      if (!grouped[eq.name]) {
        grouped[eq.name] = {
          name: eq.name,
          categoryId: eq.categoryId,
          categoryName: eq.categoryName,
          total: 0,
          statusCount: { WORKING: 0, IDLE: 0, FAULT: 0, DISABLED: 0 }
        }
      }
      grouped[eq.name].total++
      if (grouped[eq.name].statusCount[eq.status] !== undefined) {
        grouped[eq.name].statusCount[eq.status]++
      }
    }
    // 转成数组，按总数降序
    summaryList.value = Object.values(grouped).sort((a, b) => b.total - a.total)
  } catch (e) {
    summaryList.value = []
  } finally {
    summaryLoading.value = false
  }
}

// 切换到汇总视图时加载数据
watch(viewMode, (val) => {
  if (val === 'summary' && summaryList.value.length === 0) {
    loadSummary()
  }
})

watch(() => route.query.status, (status) => {
  query.status = ['IDLE', 'WORKING', 'FAULT', 'DISABLED'].includes(status) ? status : ''
  query.page = 1
  loadData()
}, { immediate: true })
onMounted(loadCategories)
</script>

<style scoped>
.equipment-list {
  padding: 20px;
}
.search-bar {
  margin-bottom: 16px;
  padding: 18px 20px;
}
.search-form {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 0;
}
.table-card {
  padding: 18px 20px 20px;
}
.pagination {
  margin-top: 16px;
  justify-content: flex-end;
  display: flex;
}
/* 详情抽屉 */
.detail-drawer { padding: 4px; }
.detail-header {
  display: flex; justify-content: space-between; align-items: center;
  padding-bottom: 14px; margin-bottom: 16px; border-bottom: 1px solid #ebeef5;
}
.detail-header h3 { font-size: 18px; color: #303133; }
.detail-desc { margin-bottom: 20px; }
.detail-section { margin-bottom: 20px; }
.detail-section h4 { font-size: 14px; color: #303133; margin-bottom: 12px; }
.usage-cards { display: flex; gap: 12px; }
.usage-card {
  flex: 1; background: #f5f7fa; border-radius: 8px; padding: 14px; text-align: center;
}
.usage-num { font-size: 22px; font-weight: 700; color: #3269e8; }
.usage-label { font-size: 12px; color: #909399; margin-top: 4px; }
.snapshot-date {
  font-size: 12px;
  color: #909399;
  margin-top: 8px;
  text-align: center;
  padding: 4px 8px;
  background: #f5f7fa;
  border-radius: 4px;
}
.empty-tip { font-size: 13px; color: #c0c4cc; padding: 10px 0; text-align: center; }
.usage-stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.usage-item {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #606266;
}
/* 视图切换栏 */
.view-switch {
  border-top: 1px solid var(--app-border);
  padding-top: 14px;
  margin-top: 2px;
}
.device-name { font-weight: 600; color: var(--app-text); }
.device-model { font-size: 12px; color: var(--app-muted); margin-top: 4px; }
/* 汇总卡片网格 */
.summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
}
.summary-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 14px 16px;
  background: #fafbfc;
  transition: box-shadow 0.2s;
}
.summary-card:hover {
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.06);
}
.summary-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.summary-name {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}
.summary-status-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.status-tag {
  font-size: 12px;
}
</style>
