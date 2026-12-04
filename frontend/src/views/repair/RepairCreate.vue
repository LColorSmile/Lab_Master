<template>
  <div class="repair-create page-container">
    <div class="page-header">
      <h2>发起报修</h2>
      <el-button :icon="ArrowLeft" @click="$router.back()">返回</el-button>
    </div>

    <el-row :gutter="16">
      <!-- 左侧：报修表单 -->
      <el-col :xs="24" :lg="14">
        <div class="stat-card">
          <h3 class="section-title">报修信息</h3>
          <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px" size="large">
            <el-form-item label="选择设备" prop="equipmentId">
              <el-select v-model="form.equipmentId" placeholder="请选择故障设备" filterable style="width: 100%">
                <el-option
                  v-for="e in equipmentList"
                  :key="e.id"
                  :label="`${e.name}（${e.model}）`"
                  :value="e.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="简要描述" prop="title">
              <el-input v-model="form.title" placeholder="故障一句话，如：离心机无法启动" maxlength="30" show-word-limit />
            </el-form-item>
            <el-form-item label="补充说明" prop="description">
              <el-input
                v-model="form.description"
                type="textarea"
                :rows="3"
                placeholder="请描述故障现象，如：通电不亮、无法启动、报错信息等"
                maxlength="500"
                show-word-limit
              />
            </el-form-item>
            <el-form-item label="优先级" prop="priority">
              <el-radio-group v-model="form.priority">
                <el-radio label="HIGH">高（影响实验）</el-radio>
                <el-radio label="MEDIUM">中（可暂缓）</el-radio>
                <el-radio label="LOW">低（小问题）</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="submitting" @click="handleSubmit">提交报修</el-button>
              <el-button @click="$router.back()">取消</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>

      <!-- 右侧：AI 智能诊断面板（DISABLED 用户隐藏） -->
      <el-col v-if="!isDisabled" :xs="24" :lg="10">
        <div class="stat-card ai-panel">
          <div class="ai-header">
            <div class="ai-title">
              <el-icon :size="20" color="#764ba2"><MagicStick /></el-icon>
              <span>AI 智能故障诊断</span>
            </div>
            <el-tag type="primary" size="small">DeepSeek Flash</el-tag>
          </div>
          <p class="ai-desc">先让 AI 帮你初步排查故障原因，可能加速维修进程</p>

          <div class="ai-input">
            <el-button
              type="warning"
              :icon="Promotion"
              :loading="aiLoading"
              class="ai-submit"
              @click="handleAiDiagnose"
            >AI 诊断当前故障</el-button>
          </div>

          <div v-if="aiResult" class="ai-result">
            <div class="ai-summary">{{ aiResult.summary }}</div>

            <div v-if="aiResult.possibleCauses?.length">
              <div class="result-sub">可能原因：</div>
              <el-table :data="aiResult.possibleCauses" size="small" border>
                <el-table-column type="index" label="#" width="40" />
                <el-table-column prop="cause" label="原因" />
                <el-table-column prop="probability" label="概率" width="70">
                  <template #default="{ row }">
                    <el-progress :percentage="row.probability" :stroke-width="6" />
                  </template>
                </el-table-column>
              </el-table>
            </div>

            <div v-if="aiResult.suggestions?.length" class="repair-steps-wrap">
              <div class="result-sub">排查建议：</div>
              <ol class="repair-steps">
                <li v-for="(s, idx) in aiResult.suggestions" :key="idx" class="repair-step-item">
                  <span class="step-dot">{{ idx + 1 }}</span>
                  <span class="step-text">{{ s }}</span>
                </li>
              </ol>
            </div>

            <el-button type="success" size="small" :icon="Check" class="apply-btn"
              @click="applyAiSuggestion">将 AI 建议追加到描述</el-button>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft, MagicStick, Promotion, Check } from '@element-plus/icons-vue'
import { getEquipmentAll } from '@/api/equipment'
import { createRepair, aiDiagnose } from '@/api/repair'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
// DISABLED 用户隐藏所有 AI 功能
const isDisabled = computed(() => userStore.userInfo?.status === 'DISABLED')

const formRef = ref(null)
const equipmentList = ref([])
const submitting = ref(false)

const form = reactive({
  equipmentId: '',
  title: '',
  description: '',
  priority: 'MEDIUM'
})

const formRules = {
  equipmentId: [{ required: true, message: '请选择设备', trigger: 'change' }],
  title: [{ required: true, message: '请简要描述故障', trigger: 'blur' }]
}

// ========== AI ==========
const aiLoading = ref(false)
const aiResult = ref(null)

async function handleAiDiagnose() {
  if (!form.equipmentId) {
    ElMessage.warning('请先选择故障设备')
    return
  }
  if (!form.title && !form.description) {
    ElMessage.warning('请先填写简要描述或补充说明')
    return
  }
  aiLoading.value = true
  try {
    const res = await aiDiagnose({
      equipmentId: form.equipmentId,
      description: [form.title, form.description].filter(Boolean).join('；')
    })
    // 后端返回: { equipmentName, diagnosis: { causes:[{name,probability,detail}], steps, summary, warning } }
    const diag = res.diagnosis || {}
    aiResult.value = {
      summary: diag.summary || `设备 ${res.equipmentName || ''} 的故障诊断`,
      possibleCauses: (diag.causes || []).map(c => ({
        cause: `${c.name} - ${c.detail}`,
        probability: c.probability || 50
      })),
      suggestions: diag.steps || [],
      warning: diag.warning || ''
    }
    ElMessage.success('诊断完成')
  } catch (e) {
    ElMessage.error('AI 诊断失败，请稍后重试')
  } finally {
    aiLoading.value = false
  }
}

function applyAiSuggestion() {
  if (!aiResult.value) return
  const causes = (aiResult.value.possibleCauses || []).map(c => c.cause).join('、')
  const extra = `\n\n【AI 初步诊断】${aiResult.value.summary}\n可能原因：${causes}`
  form.description = (form.description || '') + extra
  ElMessage.success('已追加到故障描述')
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createRepair({ ...form })
    ElMessage.success('报修提交成功')
  } finally {
    submitting.value = false
  }
}

async function loadEquipments() {
  equipmentList.value = await getEquipmentAll().catch(() => [])
}

onMounted(loadEquipments)
</script>

<style scoped>
.repair-create { padding: 20px; }
.section-title {
  font-size: 16px;
  margin-bottom: 20px;
  padding-bottom: 10px;
  border-bottom: 1px solid #ebeef5;
}
.ai-panel {
  border: 2px solid #764ba233;
  background: linear-gradient(180deg, #faf7ff 0%, #ffffff 100%);
}
.ai-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.ai-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}
.ai-desc {
  font-size: 13px;
  color: #909399;
  margin-bottom: 16px;
}
.ai-submit { width: 100%; }
.ai-result { margin-top: 16px; }
.ai-summary {
  background: #fdf6ec;
  color: #e6a23c;
  padding: 10px 12px;
  border-radius: 6px;
  font-size: 13px;
  line-height: 1.6;
  border: 1px solid #faecd8;
}
.result-sub {
  font-size: 13px;
  color: #606266;
  margin: 10px 0 6px;
  font-weight: 600;
}
.apply-btn { margin-top: 14px; }

/* 排查建议：统一浅绿色 + 数字序号 */
.repair-steps-wrap { margin-top: 14px; }
.repair-steps {
  list-style: none;
  margin: 0;
  padding: 0;
  counter-reset: none;
}
.repair-step-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 0;
  border-left: 2px solid #b7e4c7;   /* 浅绿色连接线 */
  padding-left: 14px;
  position: relative;
}
.repair-step-item:last-child { border-left-color: transparent; }
.step-dot {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #52b788;             /* 统一深一点的浅绿色 */
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  line-height: 1;
  margin-top: 2px;
}
.step-text {
  font-size: 14px;
  color: #52b788;                  /* 文字也是同一种浅绿色 */
  line-height: 1.6;
}
</style>
