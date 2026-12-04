<template>
  <div class="blacklist-rule page-container">
    <div class="page-header">
      <h2>黑名单规则配置</h2>
      <p class="rule-summary">
        <template v-if="form.enableAutoBlacklist === 1">
          当前口径：违约第 {{ form.violationLimit + 1 }} 次起自动拉黑{{
            form.autoBlacklistDays > 0 ? ' ' + form.autoBlacklistDays + ' 天' : '（永久，需手动解除）'
          }}
        </template>
        <template v-else>当前口径：仅记录违约，不自动拉黑</template>
      </p>
    </div>

    <!-- 只读提示：规则改的是全体用户的权利边界，收归系统管理员 -->
    <el-alert
      v-if="!canConfigSystem"
      type="info"
      show-icon
      :closable="false"
      title="只读模式"
      description="黑名单规则影响全体用户，属系统配置，仅系统管理员可修改。"
      style="margin-bottom: 16px; max-width: 720px"
    />

    <div class="stat-card">
      <!-- 规则与预约履约（签到/签退）共用一套口径：
           ViolationScanTask 每 5 分钟扫一次，超时未签到/未签退即判定违约。
           改这里的值会直接影响定时任务的判定边界，保存后立即生效。 -->
      <el-form :model="form" label-width="150px" size="large" :disabled="!canConfigSystem">
        <h3 class="section-title">预约履行时限</h3>
        <el-form-item label="提前签到时限">
          <el-input-number v-model="form.checkinBeforeMinutes" :min="0" :max="120" />
          <span class="form-tip">开始前多少分钟允许签到</span>
        </el-form-item>
        <el-form-item label="迟到容忍时限">
          <el-input-number v-model="form.checkinLateMinutes" :min="0" :max="120" />
          <span class="form-tip">开始后多少分钟内仍可签到，超过即判定违约</span>
        </el-form-item>
        <el-form-item label="签退时限">
          <el-input-number v-model="form.checkoutWindowMinutes" :min="1" :max="240" />
          <span class="form-tip">结束后多少分钟内必须完成签退</span>
        </el-form-item>

        <el-divider content-position="left">违约与自动拉黑</el-divider>

        <el-form-item label="违约次数阈值">
          <el-input-number v-model="form.violationLimit" :min="1" :max="20" />
          <span class="form-tip">超过该次数（即第 {{ form.violationLimit + 1 }} 次）才自动拉黑</span>
        </el-form-item>
        <el-form-item label="违约统计周期">
          <el-input-number v-model="form.violationWindowDays" :min="0" :max="3650" />
          <span class="form-tip">单位：天；0 表示统计全部历史违约</span>
        </el-form-item>
        <el-form-item label="自动拉黑开关">
          <el-switch v-model="form.enableAutoBlacklist" :active-value="1" :inactive-value="0" />
          <span class="form-tip">关闭后只记录违约，不再自动拉黑</span>
        </el-form-item>
        <el-form-item label="自动拉黑天数">
          <el-input-number
            v-model="form.autoBlacklistDays"
            :min="0"
            :max="365"
            :disabled="form.enableAutoBlacklist !== 1"
          />
          <span class="form-tip">0 表示永久拉黑，需管理员手动解除</span>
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
import { getBlacklistRules, updateBlacklistRules } from '@/api/system'
import { usePermission } from '@/utils/permission'

/** 规则写权限仅 SYS_ADMIN；后端 PUT /api/blacklist-rules 亦为 @PreAuthorize 独占 */
const { canConfigSystem } = usePermission()
const saving = ref(false)

/**
 * 字段名必须与后端 BlacklistRules 实体一致，
 * 否则 PUT 时会被 Jackson 静默丢弃、配置存不进数据库。
 */
const form = reactive({
  checkinBeforeMinutes: 15,
  checkinLateMinutes: 15,
  checkoutWindowMinutes: 30,
  violationLimit: 3,
  violationWindowDays: 90,
  enableAutoBlacklist: 1,
  autoBlacklistDays: 7
})

async function loadData() {
  try {
    // 后端 default-property-inclusion=non_null，缺失字段不会出现在响应里，
    // 因此 Object.assign 只会覆盖后端真实返回的字段，其余保留默认值
    Object.assign(form, await getBlacklistRules() || {})
  } catch (e) {
    // 错误提示已由 request 拦截器统一处理
  }
}

async function handleSave() {
  saving.value = true
  try {
    await updateBlacklistRules({ ...form })
    ElMessage.success('规则已保存')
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
.blacklist-rule { padding: 20px; max-width: 720px; }
.page-header { margin-bottom: 16px; }
.page-header h2 { font-size: 20px; color: #303133; }
.rule-summary { margin-top: 6px; font-size: 13px; color: #909399; }
.section-title {
  font-size: 16px; margin-bottom: 20px;
  padding-bottom: 10px; border-bottom: 1px solid #ebeef5;
}
.form-tip { margin-left: 12px; font-size: 12px; color: #909399; }
</style>
