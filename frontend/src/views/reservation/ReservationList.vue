<template>
  <div class="reservation-list page-container">
    <div class="page-header">
      <div><h2>预约记录</h2><p class="page-description">查看预约进度，管理实验安排</p></div>
      <el-button type="primary" :icon="Plus" @click="$router.push('/reservation/create')">发起预约</el-button>
    </div>

    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="设备/用途">
          <el-input v-model="query.keyword" placeholder="搜索设备名/预约用途" clearable style="width: 200px" />
        </el-form-item>
        <el-form-item label="预约人">
          <el-input v-model="query.userName" placeholder="用户名" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
            <el-option v-for="opt in RESERVATION_STATUS_OPTIONS" :key="opt.value" :label="opt.label" :value="opt.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间范围">
          <el-date-picker
            v-model="query.dateRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DD HH:mm"
            style="width: 360px"
          />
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
        <el-table-column prop="equipmentName" label="设备" min-width="140" show-overflow-tooltip />
        <el-table-column prop="userName" label="预约人" width="100" />
        <el-table-column prop="startTime" label="开始时间" width="160" />
        <el-table-column prop="endTime" label="结束时间" width="160" />
        <el-table-column prop="purpose" label="用途" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="履约" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.status === 'APPROVED'" :type="fulfillTag(row.fulfillStatus)" size="small">
              {{ fulfillText(row.fulfillStatus) }}
            </el-tag>
            <span v-else class="text-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" :fixed="isNarrow ? false : 'right'">
          <template #default="{ row }">
            <!-- 履约：签到 / 签退。
                 canCheckIn / canCheckOut 由后端按权限与履约状态回填，决定按钮是否显示；
                 checkInHint / checkOutHint 非空表示不在时间窗内，置灰并把原因作为 tooltip。 -->
            <template v-if="row.canCheckIn">
              <el-tooltip v-if="row.checkInHint" :content="row.checkInHint" placement="top">
                <el-button link type="info" size="small" disabled>签到</el-button>
              </el-tooltip>
              <el-button v-else link type="success" size="small" @click="handleCheckIn(row)">签到</el-button>
            </template>
            <template v-if="row.canCheckOut">
              <el-tooltip v-if="row.checkOutHint" :content="row.checkOutHint" placement="top">
                <el-button link type="info" size="small" disabled>签退</el-button>
              </el-tooltip>
              <el-button v-else link type="success" size="small" @click="handleCheckOut(row)">签退</el-button>
            </template>
            <!-- 改签：本人或管理员可见（管理员可代用户改约），其余人看不到非本人的行 -->
            <el-button v-if="canReschedule(row, currentUserId, isAdmin)"
              link type="primary" size="small" @click="openReschedule(row)">{{ row.batchGroupId ? '整批改签' : '改签' }}</el-button>
            <el-button v-if="canCancel(row)"
              link type="danger" size="small" @click="handleCancel(row)">取消</el-button>
            <template v-if="isAdmin && canApprove(row)">
              <el-button link type="success" size="small" @click="handleApprove(row, true)">通过</el-button>
              <el-button link type="danger" size="small" @click="handleApprove(row, false)">拒绝</el-button>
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

    <!-- 改签弹窗 -->
    <el-dialog v-model="rescheduleVisible" :title="rescheduleForm.group ? '整批改签' : '改签预约'" width="480px" destroy-on-close>
      <el-alert v-if="rescheduleForm.group" type="info" show-icon :closable="false" style="margin-bottom:12px" :title="`本次 ${rescheduleForm.groupCount} 台设备将一起改签，任一设备不符合条件则全部不改。`" />
      <el-alert v-if="rescheduleForm.expired" type="warning" show-icon :closable="false" style="margin-bottom: 12px"
        title="该预约已过期（原时段已结束且一直未被审批）。请选择新的时间段，提交后将重新进入审批流程。" />
      <el-alert v-if="rescheduleForm.forOther" type="info" show-icon :closable="false" style="margin-bottom: 12px"
        :title="`你正在以管理员身份代「${rescheduleForm.ownerName}」改约，提交后同样需要重新审批。`" />
      <el-form :model="rescheduleForm" label-width="80px">
          <el-form-item :label="rescheduleForm.group ? '本次设备' : '原设备'">
          <el-input :model-value="rescheduleForm.equipmentName" disabled />
        </el-form-item>
        <el-form-item label="新时间" required>
          <el-date-picker
            v-model="rescheduleForm.timeRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始"
            end-placeholder="结束"
            value-format="YYYY-MM-DD HH:mm"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="改签原因">
          <el-input v-model="rescheduleForm.reason" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rescheduleVisible = false">取消</el-button>
        <el-button type="primary" :loading="rescheduleLoading" @click="handleReschedule">确认改签</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useNarrowScreen } from '@/utils/useNarrowScreen'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Refresh } from '@element-plus/icons-vue'
import { usePermission } from '@/utils/permission'
import { useUserStore } from '@/stores/user'
import {
  // 状态文案 / 配色 / 操作口径统一取自共享模块，避免多页面各写一份导致漏状态
  statusTag, statusText, fulfillTag, fulfillText,
  RESERVATION_STATUS, RESERVATION_STATUS_OPTIONS, canReschedule, canCancel, canApprove
} from '@/utils/reservationStatus'
import {
  getReservationPage, cancelReservation, approveReservation, rescheduleReservation,
  checkInReservation, checkOutReservation, getReservationGroup, rescheduleReservationGroup
} from '@/api/reservation'

const { isAdmin } = usePermission()
const userStore = useUserStore()
/** 当前登录用户 id：改签按钮的归属判断用（管理员可代用户改约，其余人只能改自己的） */
const currentUserId = computed(() => userStore.userInfo?.id)
const loading = ref(false)

const query = reactive({ page: 1, size: 10, keyword: '', userName: '', status: '', dateRange: [] })
const route = useRoute()
const isNarrow = useNarrowScreen()
const pageData = reactive({ records: [], total: 0 })

// statusTag / statusText / fulfillTag / fulfillText / canReschedule 等
// 已从 @/utils/reservationStatus 统一导入。

async function loadData() {
  loading.value = true
  try {
    const params = { ...query }
    if (query.dateRange?.length === 2) {
      params.startTime = query.dateRange[0]
      params.endTime = query.dateRange[1]
      delete params.dateRange
    }
    const res = await getReservationPage(params)
    Object.assign(pageData, res || { records: [], total: 0 })
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.userName = ''
  query.status = ''
  query.dateRange = []
  query.page = 1
  loadData()
}

async function handleCancel(row) {
  await ElMessageBox.confirm('确定要取消该预约吗？', '提示', { type: 'warning' })
  await cancelReservation(row.id)
  ElMessage.success('已取消')
  loadData()
}

async function handleApprove(row, approved) {
  const msg = approved ? '确定通过该预约吗？' : '确定拒绝该预约吗？'
  await ElMessageBox.confirm(msg, '提示', { type: 'warning' })
  await approveReservation(row.id, { approved, remark: '' })
  ElMessage.success('操作成功')
  loadData()
}

// ========== 履约：签到 / 签退 ==========
// 时间窗与权限由后端判定（canCheckIn / canCheckOut），这里只负责调用与刷新
async function handleCheckIn(row) {
  try {
    await checkInReservation(row.id)
    ElMessage.success('签到成功，请在预约结束后及时签退')
    loadData()
  } catch (e) {
    // 错误提示已由 request 拦截器统一处理
  }
}

async function handleCheckOut(row) {
  try {
    await checkOutReservation(row.id)
    ElMessage.success('签退成功，本次预约已完成')
    loadData()
  } catch (e) {
    // 同上
  }
}

// ========== 改签 ==========
const rescheduleVisible = ref(false)
const rescheduleLoading = ref(false)
const rescheduleForm = reactive({
  id: null,
  equipmentName: '',
  timeRange: [],
  reason: '',
  expired: false,
  forOther: false,
  ownerName: '',
  group: false,
  groupCount: 0
})

async function openReschedule(row) {
  let members = []
  if (row.batchGroupId) {
    try { members = await getReservationGroup(row.id) }
    catch (e) { return }
    if (members.some(item => !canReschedule(item, currentUserId.value, isAdmin.value) || item.checkInTime || !['NOT_STARTED', null, undefined].includes(item.fulfillStatus))) {
      ElMessage.warning('本次预约有设备不能改签，请查看各设备状态')
      return
    }
  }
  const expired = row.status === RESERVATION_STATUS.EXPIRED
  // 管理员代改：弹窗里显式提示改的是谁的预约，避免点错行
  const forOther = isAdmin.value
    && currentUserId.value != null && row.userId != null
    && String(row.userId) !== String(currentUserId.value)
  rescheduleForm.id = row.id
  rescheduleForm.group = members.length > 1
  rescheduleForm.groupCount = members.length
  rescheduleForm.equipmentName = rescheduleForm.group ? members.map(item => item.equipmentName).join('、') : row.equipmentName
  rescheduleForm.expired = expired
  rescheduleForm.forOther = forOther
  rescheduleForm.ownerName = row.userName || `用户#${row.userId}`
  // 过期单的原时段必然已过去，预填等于引导用户提交一次必然失败的请求，故留空强制重选
  rescheduleForm.timeRange = expired || rescheduleForm.group ? [] : [row.startTime, row.endTime]
  rescheduleForm.reason = ''
  rescheduleVisible.value = true
}

async function handleReschedule() {
  if (!rescheduleForm.timeRange?.length) {
    ElMessage.warning('请选择新的时间段')
    return
  }
  rescheduleLoading.value = true
  try {
    await (rescheduleForm.group ? rescheduleReservationGroup : rescheduleReservation)(rescheduleForm.id, {
      newStartTime: rescheduleForm.timeRange[0],
      newEndTime: rescheduleForm.timeRange[1],
      reason: rescheduleForm.reason
    })
    ElMessage.success(rescheduleForm.group ? '本次预约已统一提交改签，等待审批' : '改签申请已提交，等待审批')
    rescheduleVisible.value = false
    loadData()
  } catch (e) {
    // 错误由请求拦截器提示，保留弹窗供用户调整时间。
  } finally {
    rescheduleLoading.value = false
  }
}

watch(() => route.query.status, (status) => {
  query.status = RESERVATION_STATUS_OPTIONS.some(option => option.value === status) ? status : ''
  query.page = 1
  loadData()
}, { immediate: true })
</script>

<style scoped>
.reservation-list { padding: 20px; }
.search-bar { margin-bottom: 16px; padding: 18px 20px; }
.table-card { padding: 18px 20px 20px; }
.text-muted { color: #c0c4cc; }
.pagination { margin-top: 16px; justify-content: flex-end; display: flex; }
</style>
