<template>
  <div class="reservation-rule page-container">
    <div class="page-header">
      <h2>预约规则配置</h2>
    </div>

    <!-- 只读提示：规则改的是全体用户的权利边界，收归系统管理员 -->
    <el-alert
      v-if="!canConfigSystem"
      type="info"
      show-icon
      :closable="false"
      title="只读模式"
      description="预约规则影响全体用户，属系统配置，仅系统管理员可修改。实验室管理员可查看当前规则用于向用户解释。"
      style="margin-bottom: 16px; max-width: 720px"
    />

    <div class="stat-card">
      <h3 class="section-title">预约规则</h3>
      <el-form :model="form" label-width="140px" size="large" :disabled="!canConfigSystem">
        <el-form-item label="每日预约次数上限">
          <el-input-number v-model="form.maxDailyPerUser" :min="1" :max="20" />
          <span class="form-tip">每个用户每天最多可预约的次数</span>
        </el-form-item>
        <el-form-item label="单次最长使用时长">
          <el-input-number v-model="form.maxDurationHours" :min="1" :max="72" />
          <span class="form-tip">单位：小时</span>
        </el-form-item>
        <el-form-item label="允许提前预约天数">
          <el-input-number v-model="form.maxDaysInAdvance" :min="1" :max="30" />
          <span class="form-tip">最多可提前多少天预约</span>
        </el-form-item>
        <el-form-item label="自动审核开关">
          <el-switch v-model="form.enableAutoApprove" :active-value="1" :inactive-value="0" />
          <span class="form-tip">开启后，符合条件的预约可自动通过</span>
        </el-form-item>
        <el-form-item label="自动审核阈值">
          <el-input-number
            v-model="form.autoApproveMaxDuration"
            :min="1"
            :max="72"
            :disabled="form.enableAutoApprove !== 1"
          />
          <span class="form-tip">预约时长不超过该值时可自动审核（小时）</span>
        </el-form-item>
        <el-form-item label="最晚取消时间">
          <el-input-number v-model="form.minCancelHours" :min="1" :max="24" />
          <span class="form-tip">开始前多少小时内不可取消</span>
        </el-form-item>

        <el-divider content-position="left">课程批量预约设置</el-divider>

        <el-form-item label="批量预约最少条数">
          <el-input-number v-model="form.minBatchItems" :min="1" :max="100" />
        </el-form-item>
        <el-form-item label="批量预约最多条数">
          <el-input-number v-model="form.maxBatchItems" :min="1" :max="100" />
        </el-form-item>

        <el-form-item>
          <el-button v-if="canConfigSystem" type="primary" :loading="saving" @click="handleSave">保存配置</el-button>
          <el-button @click="loadData">重置</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getReservationRules, updateReservationRules } from '@/api/system'
import { usePermission } from '@/utils/permission'

/** 规则配置的写权限仅 SYS_ADMIN；ADMIN 进入页面时表单整体禁用 */
const { canConfigSystem } = usePermission()
const saving = ref(false)

/**
 * 表单字段名必须与后端 ReservationRules 实体一致，
 * 否则 PUT 时会被 Jackson 静默丢弃、配置存不进数据库。
 */
const form = reactive({
  maxDailyPerUser: 3,
  maxDurationHours: 8,
  maxDaysInAdvance: 7,
  enableAutoApprove: 0,
  autoApproveMaxDuration: 2,
  minCancelHours: 2,
  minBatchItems: 2,
  maxBatchItems: 10
})

async function loadData() {
  try {
    const res = await getReservationRules()
    // 后端 default-property-inclusion=non_null，缺失字段不会出现在响应里，
    // 因此 Object.assign 只会覆盖后端真实返回的字段，其余保留默认值
    Object.assign(form, res || {})
  } catch (e) {
    ElMessage.error('加载预约规则失败')
  }
}

async function handleSave() {
  if (form.minBatchItems > form.maxBatchItems) {
    ElMessage.warning('批量预约最少条数不能大于最多条数')
    return
  }
  if (form.autoApproveMaxDuration > form.maxDurationHours) {
    ElMessage.warning('自动审核阈值不应大于单次最长使用时长')
    return
  }
  saving.value = true
  try {
    await updateReservationRules({ ...form })
    ElMessage.success('配置已保存')
    // 回读一次，确保页面显示的就是数据库里的真实值
    await loadData()
  } catch (e) {
    // 错误提示已由 request 拦截器统一处理，此处不再覆盖
  } finally {
    saving.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.reservation-rule { padding: 20px; max-width: 720px; }
.page-header { margin-bottom: 16px; }
.page-header h2 { font-size: 20px; color: #303133; }
.section-title {
  font-size: 16px; margin-bottom: 20px;
  padding-bottom: 10px; border-bottom: 1px solid #ebeef5;
}
.form-tip { margin-left: 12px; font-size: 12px; color: #909399; }
</style>
