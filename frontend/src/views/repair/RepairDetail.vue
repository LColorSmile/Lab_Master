<template>
  <div class="repair-detail page-container" v-loading="loading">
    <div class="page-header">
      <h2>工单详情 #{{ repairId }}</h2>
      <el-button :icon="ArrowLeft" @click="$router.back()">返回</el-button>
    </div>

    <div class="stat-card" v-if="detail">
      <!-- 工单基本信息 -->
      <div class="detail-head">
        <div>
          <h3>{{ detail.title }}</h3>
          <div class="meta">
            <el-tag :type="statusTag(detail.status)">{{ statusText(detail.status) }}</el-tag>
            <el-tag :type="detail.priority === 'HIGH' ? 'danger' : detail.priority === 'MEDIUM' ? 'warning' : 'info'">
              {{ priorityText(detail.priority) }}优先级
            </el-tag>
          </div>
        </div>
        <div class="actions" v-if="isAdmin">
          <template v-if="detail.status === 'PENDING'">
            <el-button type="primary" @click="handleStatus('PROCESSING')">接单处理</el-button>
          </template>
          <template v-if="detail.status === 'PROCESSING'">
            <el-button type="success" @click="handleStatus('DONE')">标记完成</el-button>
          </template>
        </div>
      </div>

      <el-descriptions :column="2" border>
        <el-descriptions-item label="故障设备">{{ detail.equipmentName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="报修人">{{ detail.reporterName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ detail.createTime || '-' }}</el-descriptions-item>
        <!-- 后端字段是 handlerName（Repair.handlerId 关联 sys_user.nickname），
             早先这里写的是 technicianName，后端从没返回过这个字段，于是永远显示「未分配」 -->
        <el-descriptions-item label="维修员">{{ detail.handlerName || '未分配' }}</el-descriptions-item>
        <el-descriptions-item label="工单描述" :span="2">
          <div v-if="!detail.title && !detail.description" class="desc-empty">-</div>
          <div v-else class="desc-block">
            <div class="desc-row">
              <span class="desc-label">简要</span>
              <span class="desc-inline desc-brief">{{ detail.title || '-' }}</span>
            </div>
            <div v-if="detail.description" class="desc-row">
              <span class="desc-label">补充</span>
              <div class="desc-inline">
                <CollapsibleText :text="detail.description" />
              </div>
            </div>
          </div>
        </el-descriptions-item>
      </el-descriptions>

      <!-- AI 诊断结果（后端有返回就展示） -->
      <div v-if="detail.aiDiagnosis" class="ai-block">
        <h4><el-icon><MagicStick /></el-icon> AI 初步诊断</h4>
        <CollapsibleText :text="detail.aiDiagnosis" />
      </div>

      <!-- 维修进度时间线 -->
      <div class="timeline-block">
        <h4>🔧 维修进度</h4>
        <el-timeline>
          <el-timeline-item
            v-for="(step, idx) in progressSteps"
            :key="idx"
            :timestamp="step.time"
            :type="step.type"
            :hollow="step.hollow"
          >
            {{ step.text }}
          </el-timeline-item>
        </el-timeline>
      </div>
    </div>

  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, MagicStick } from '@element-plus/icons-vue'
import { getRepairDetail, updateRepairStatus } from '@/api/repair'
import CollapsibleText from '@/components/CollapsibleText.vue'
import { usePermission } from '@/utils/permission'

const route = useRoute()
const repairId = computed(() => route.params.id)
const { isAdmin } = usePermission()
const loading = ref(false)
const detail = ref(null)

function statusTag(s) {
  return { PENDING: 'warning', PROCESSING: 'primary', DONE: 'success', CLOSED: 'info' }[s] || 'info'
}
function statusText(s) {
  return { PENDING: '待处理', PROCESSING: '维修中', DONE: '已完成', CLOSED: '已关闭' }[s] || s
}
function priorityText(p) {
  return { HIGH: '高', MEDIUM: '中', LOW: '低' }[p] || p
}

// 维修进度时间线（根据工单状态生成）
//
// v3.8.8：去掉「维修完成，待用户评价」与「用户评价：N 星」两个节点，末节点统一为「维修完成」。
// 原因：实验器材数量多，阅读者关心的是「修好没有」而不是「谁打了几星」，
// 评价节点既冗余又让人误以为还差一步没走完。评价功能整体下线（后端接口保留未删）。
const progressSteps = computed(() => {
  if (!detail.value) return []
  const d = detail.value
  const steps = []
  steps.push({ text: '工单已创建', time: d.createTime || '', type: 'primary', hollow: false })
  if (d.status === 'PENDING') {
    steps.push({ text: '等待维修员接单…', time: '', type: 'info', hollow: true })
  }
  if (d.status === 'PROCESSING' || d.status === 'DONE' || d.status === 'CLOSED') {
    steps.push({ text: `${d.handlerName || '维修员'} 已接单，开始处理`, time: d.acceptTime || '', type: 'success', hollow: false })
  }
  if (d.status === 'DONE' || d.status === 'CLOSED') {
    steps.push({ text: '维修完成', time: d.completeTime || '', type: 'success', hollow: false })
  }
  if (d.status === 'CLOSED') {
    steps.push({ text: '工单已关闭', time: d.closeTime || '', type: 'info', hollow: false })
  }
  return steps
})

async function load() {
  loading.value = true
  try {
    detail.value = await getRepairDetail(repairId.value).catch(() => null)
  } finally {
    loading.value = false
  }
}

async function handleStatus(target) {
  const label = target === 'PROCESSING' ? '接单处理' : '标记完成'
  await ElMessageBox.confirm(`确定要${label}吗？`, '提示', { type: 'warning' })
  await updateRepairStatus(repairId.value, { status: target })
  ElMessage.success('操作成功')
  load()
}

onMounted(load)
watch(() => route.params.id, load)
</script>

<style scoped>
.repair-detail { padding: 20px; }
.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding-bottom: 16px;
  border-bottom: 1px solid #ebeef5;
  margin-bottom: 16px;
}
.detail-head h3 {
  font-size: 18px;
  margin-bottom: 8px;
}
.meta { display: flex; gap: 8px; }
.actions { display: flex; gap: 8px; }
.ai-block {
  margin-top: 20px;
  background: #faf7ff;
  border: 1px solid #764ba233;
  border-radius: 8px;
  padding: 14px 16px;
}
.ai-block h4 {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: #764ba2;
  margin-bottom: 8px;
}
/* 工单描述：简要 + 补充两行，补充描述可能很长，交给 CollapsibleText 折叠 */
.desc-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.desc-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}
.desc-label {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 3px;
  background: #f0f2f5;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}
.desc-inline {
  flex: 1;
  min-width: 0; /* flex 子项允许收缩，长文本才能正常换行而不是撑破布局 */
  font-size: 13px;
  color: #606266;
}
.desc-brief {
  line-height: 1.7;
  word-break: break-word;
}
.desc-empty {
  color: #c0c4cc;
}
.timeline-block {
  margin-top: 20px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 14px 16px;
}
.timeline-block h4 {
  font-size: 14px;
  color: #303133;
  margin-bottom: 14px;
}
</style>
