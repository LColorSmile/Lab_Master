<template>
  <div class="reservation-create page-container">
    <div class="page-header">
      <h2>发起预约</h2>
      <el-button :icon="ArrowLeft" @click="$router.back()">返回</el-button>
    </div>

    <!-- Tab 切换：单次 / 批量 -->
    <div class="stat-card" style="padding: 0 20px;">
      <el-tabs v-model="mode" class="reservation-tabs">
        <el-tab-pane label="单次预约" name="single" :disabled="submitting" />
        <el-tab-pane v-if="showBatchTab" label="课程/批量预约（教师）" name="batch" :disabled="submitting" />
      </el-tabs>
    </div>

    <!-- ========== 单次预约 ========== -->
    <el-row v-if="mode === 'single'" :gutter="16">
      <!-- 左侧：预约表单 -->
      <el-col :xs="24" :lg="14">
        <div class="stat-card">
          <h3 class="section-title">预约信息</h3>
          <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px" size="large">
            <el-form-item label="选择设备" prop="equipmentId">
              <el-select
                v-model="form.equipmentId"
                placeholder="请选择要预约的设备"
                filterable
                style="width: 100%"
              >
                <el-option
                  v-for="e in equipmentList"
                  :key="e.id"
                  :label="`${e.name}（${e.model}）- ${e.location || ''}`"
                  :value="e.id"
                  :disabled="e.status !== 'IDLE' && e.status !== 'WORKING'"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="预约时间" prop="timeRange">
              <el-date-picker
                v-model="form.timeRange"
                type="datetimerange"
                range-separator="至"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                value-format="YYYY-MM-DD HH:mm"
                :disabled-date="disablePastDate"
                :selectable-range="selectableRangeFn"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="使用时长">
              <el-tag type="info">{{ durationText }}</el-tag>
            </el-form-item>
            <el-form-item label="预约用途" prop="purpose">
              <el-input
                v-model="form.purpose"
                type="textarea"
                :rows="3"
                placeholder="请简要说明预约用途，如：毕业论文实验、科研项目测试……"
                maxlength="200"
                show-word-limit
              />
            </el-form-item>
            <!-- AI 润色按钮（DISABLED 用户隐藏） -->
            <el-form-item v-if="!isDisabled">
              <el-button
                type="primary"
                plain
                :icon="Edit"
                :loading="polishLoading"
                :disabled="submitting || !form.purpose?.trim()"
                @click="handlePolishPurpose"
              >🤖 AI 帮我润色预约理由</el-button>
              <span v-if="polishTip" class="polish-tip">{{ polishTip }}</span>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="submitting" :disabled="polishLoading" @click="handleSubmit">提交预约</el-button>
              <el-button @click="handleReset">重置</el-button>
              <el-button @click="$router.back()">取消</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-col>

      <!-- 右侧：AI 智能预约面板（DISABLED 用户隐藏） -->
      <el-col v-if="!isDisabled" :xs="24" :lg="10">
        <div class="stat-card ai-panel">
          <div class="ai-header">
            <div class="ai-title">
              <el-icon :size="20" color="#764ba2"><MagicStick /></el-icon>
              <span>AI 智能预约助手</span>
            </div>
            <el-tag type="primary" size="small">DeepSeek Flash</el-tag>
          </div>
          <p class="ai-desc">让 AI 帮你找到最合适的设备方案</p>

          <!-- 模式切换 -->
          <el-radio-group v-model="aiPanelMode" size="small" class="ai-mode-switch">
            <el-radio-button label="suggest">🎯 智能推荐</el-radio-button>
            <el-radio-button v-if="canUseResourceCombo" label="resources">📦 资源组合</el-radio-button>
          </el-radio-group>

          <!-- ====== 模式 1：单设备智能推荐 ====== -->
          <template v-if="aiPanelMode === 'suggest'">
            <div class="ai-input">
              <el-input
                v-model="aiInput"
                type="textarea"
                :rows="3"
                placeholder="例：我需要一台离心机，明天下午做蛋白质分离实验"
                maxlength="300"
                show-word-limit
              />
              <el-button
                type="primary"
                :icon="Promotion"
                :loading="aiLoading"
                class="ai-submit"
                @click="handleAiSuggest"
              >AI 帮我推荐</el-button>
            </div>

            <div v-if="aiResult" class="ai-result">
              <el-collapse>
                <el-collapse-item title="AI 推荐结果">
                  <p class="ai-summary">{{ aiResult.summary }}</p>

                  <div v-if="aiResult.equipmentSuggestions?.length">
                    <div class="result-sub">推荐设备：</div>
                    <el-radio-group v-model="selectedEquipmentId">
                      <el-radio
                        v-for="eq in aiResult.equipmentSuggestions"
                        :key="eq.id"
                        :label="eq.id"
                        border
                        size="small"
                      >{{ eq.name }} · {{ eq.reason }}</el-radio>
                    </el-radio-group>
                  </div>

                  <div v-if="aiResult.timeSuggestions?.length" style="margin-top:10px">
                    <div class="result-sub">推荐时间段：</div>
                    <el-radio-group v-model="selectedTimeIdx">
                      <el-radio
                        v-for="(t, idx) in aiResult.timeSuggestions"
                        :key="idx"
                        :label="idx"
                        border
                        size="small"
                      >{{ t.label || `${t.start} ~ ${t.end}` }}</el-radio>
                    </el-radio-group>
                  </div>

                  <el-button type="success" size="small" :icon="Check" class="apply-btn"
                    @click="applyAiSuggestion">应用到左侧表单</el-button>
                </el-collapse-item>
              </el-collapse>
            </div>
          </template>

          <!-- ====== 模式 2：课程/毕设资源组合推荐（学生不开放） ====== -->
          <template v-else-if="canUseResourceCombo">
            <div class="ai-input">
              <el-input
                v-model="resInput"
                type="textarea"
                :rows="3"
                placeholder="例：分子生物学实验课 30 人，需要做 PCR + 电泳 + 离心实验"
                maxlength="300"
                show-word-limit
              />
              <el-button
                type="primary"
                :icon="Promotion"
                :loading="resLoading"
                class="ai-submit"
                @click="handleRecommendResources"
              >AI 推荐设备组合</el-button>
            </div>

            <div v-if="resResult" class="ai-result">
              <p class="ai-summary">{{ resResult.summary }}</p>

              <!-- 设备组合选择 -->
              <div v-if="resResult.equipmentGroups?.length">
                <div class="result-sub">选择方案：</div>
                <el-radio-group v-model="resSelectedGroup">
                  <el-radio
                    v-for="(g, idx) in resResult.equipmentGroups"
                    :key="idx"
                    :label="idx"
                    border
                    size="small"
                  >{{ g.name }}</el-radio>
                </el-radio-group>

                <!-- 选中方案的设备清单 -->
                <div v-if="resResult.equipmentGroups[resSelectedGroup]" class="group-detail">
                  <div class="group-reason">💡 {{ resResult.equipmentGroups[resSelectedGroup].reason }}</div>
                  <el-table :data="resResult.equipmentGroups[resSelectedGroup].equipments" size="small" border>
                    <el-table-column type="index" label="#" width="40" />
                    <el-table-column prop="name" label="设备名称" />
                    <el-table-column prop="role" label="用途" width="90" />
                    <el-table-column prop="count" label="数量" width="60" align="center" />
                  </el-table>
                </div>
              </div>

              <!-- 时间建议 -->
              <div v-if="resResult.scheduleSuggestions?.length" class="schedule-suggest">
                <div class="result-sub">时间安排建议：</div>
                <div v-for="(s, idx) in resResult.scheduleSuggestions" :key="idx" class="schedule-item">
                  <el-icon :size="14"><Clock /></el-icon>
                  <span>{{ s.label }}</span>
                  <span class="schedule-reason">{{ s.reason }}</span>
                </div>
              </div>

              <el-button type="success" size="small" :icon="Check" class="apply-btn"
                @click="applyResourceGroupToBatch">应用到批量预约</el-button>
            </div>
          </template>
        </div>
      </el-col>
    </el-row>

    <!-- ========== 批量预约 ========== -->
    <div v-else class="batch-section">
      <div class="stat-card">
        <h3 class="section-title">课程/批量预约</h3>
        <el-alert v-if="batchError" :title="batchError" type="error" :closable="false" show-icon style="margin-bottom: 16px" />
        <p class="batch-tip">整批提交，任一条未通过校验时全部不提交。请选择可预约设备，并确认开始、结束的日期和时间。</p>
        <el-form label-width="110px">
          <el-form-item label="批量预约标题">
            <el-input v-model="batchTitle" :disabled="submitting" placeholder="如：XX 课程第 3 周实验 / 毕设项目批量预约" style="max-width: 400px" />
          </el-form-item>
        </el-form>

        <el-divider content-position="left">预约明细（可添加多条）</el-divider>

        <div class="batch-list">
          <div v-for="(item, idx) in batchList" :key="idx" class="batch-item">
            <div class="batch-item-header">
              <span class="item-label">预约 #{{ idx + 1 }}</span>
              <el-button type="danger" link size="small" :disabled="submitting || batchList.length <= 1" @click="removeBatchItem(idx)">
                删除
              </el-button>
            </div>
            <el-row :gutter="12">
              <el-col :xs="24" :sm="10">
                <el-form-item label="设备">
                  <el-select v-model="item.equipmentId" :disabled="submitting" placeholder="选择设备" filterable style="width: 100%">
                    <el-option v-for="e in equipmentList" :key="e.id" :label="e.name + (isBookableEquipment(e) ? '' : '（不可预约）')" :value="e.id" :disabled="!isBookableEquipment(e)" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="14">
                <el-form-item label="时间段">
                  <el-date-picker
                    v-model="item.timeRange"
                    :disabled="submitting"
                    type="datetimerange"
                    range-separator="至"
                    start-placeholder="开始"
                    end-placeholder="结束"
                    value-format="YYYY-MM-DD HH:mm"
                    :disabled-date="disablePastDate"
                    :selectable-range="selectableRangeFn"
                    style="width: 100%"
                  />
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="12">
              <el-col :span="24">
                <el-form-item label="用途">
                  <el-input v-model="item.purpose" :disabled="submitting" placeholder="如：XX 课程实验 / 小组项目" />
                </el-form-item>
              </el-col>
            </el-row>
          </div>
        </div>

        <el-button :icon="Plus" :disabled="submitting" @click="addBatchItem">添加一条预约</el-button>

        <el-divider />

        <div class="batch-actions">
          <el-button type="primary" :loading="submitting" @click="handleBatchSubmit">提交批量预约</el-button>
          <el-button :disabled="submitting" @click="handleBatchReset">重置</el-button>
          <el-button @click="$router.back()">取消</el-button>
          <span class="batch-tip">共 {{ batchList.length }} 条预约</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft, MagicStick, Promotion, Check, Edit, Plus, Clock } from '@element-plus/icons-vue'
import { getEquipmentAll } from '@/api/equipment'
import { getReservationRules } from '@/api/system'
import { isBookableEquipment, validateBatchReservation } from '@/utils/batchReservation'
import { createReservation, batchCreateReservation, aiSuggest } from '@/api/reservation'
import { aiPolishPurpose, aiRecommendResources } from '@/api/ai'
import { useUserStore } from '@/stores/user'
import { usePermission } from '@/utils/permission'

const userStore = useUserStore()
const { canBatchReserve } = usePermission()

// 只有管理员、系统管理员、教师可以看到批量预约 Tab
const showBatchTab = canBatchReserve

// DISABLED 用户隐藏所有 AI 功能
const isDisabled = computed(() => userStore.userInfo?.status === 'DISABLED')

/**
 * 能否使用「资源组合」：它的出口是「应用到批量预约」，而批量预约仅管理员/教师可用
 * （后端 /api/reservations/batch 也是这个限制），所以学生连入口一起隐藏，
 * 避免出现「点得进去但提交被拒」的割裂体验
 */
const canUseResourceCombo = computed(() => showBatchTab.value)

const mode = ref('single')
const formRef = ref(null)
const equipmentList = ref([])
const submitting = ref(false)
const polishLoading = ref(false)
const polishTip = ref('')

const form = reactive({
  equipmentId: '',
  timeRange: [],
  purpose: ''
})

const formRules = {
  equipmentId: [{ required: true, message: '请选择设备', trigger: 'change' }],
  timeRange: [{ required: true, message: '请选择预约时间', trigger: 'change' }],
  purpose: [{ required: true, message: '请填写预约用途', trigger: 'blur' }]
}

/** 禁用今天（不含）之前的日期 */
function disablePastDate(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime()
}

/** 今天只能选当前时间之后的时段（00:00 到当前时刻不可选） */
function selectableRangeFn(date) {
  const now = new Date()
  if (date.toDateString() === now.toDateString()) {
    // 今天：从当前时刻的"下一分钟"开始可选
    const start = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes() + 1).padStart(2, '0')}:00`
    return `${start} - 23:59:59`
  }
  // 未来日期：全天可选
  return '00:00:00 - 23:59:59'
}

const durationText = computed(() => {
  if (!form.timeRange?.length) return '—'
  const [s, e] = form.timeRange.map(t => new Date(t).getTime())
  const diff = (e - s) / 3600000
  if (diff <= 0) return '时间无效'
  return `约 ${diff.toFixed(1)} 小时`
})

// ========== AI 润色 ==========
let purposeRevision = 0, polishDisposed = false
watch(() => form.purpose, () => { purposeRevision++; polishTip.value = '' }, { flush: 'sync' })
onBeforeUnmount(() => { polishDisposed = true; purposeRevision++ })
async function handlePolishPurpose() {
  if (polishLoading.value || submitting.value || !form.purpose.trim()) return
  const original = form.purpose.trim(), revision = purposeRevision
  polishLoading.value = true
  polishTip.value = ''
  try {
    const res = await aiPolishPurpose({ rawText: original, targetLength: 200 })
    if (polishDisposed) return
    if (revision !== purposeRevision) {
      ElMessage.info('用途已修改，本次润色结果未覆盖新内容')
      return
    }
    const polishedText = res?.polishedText || res?.polished || (typeof res === 'string' ? res : null)
    if (typeof polishedText !== 'string' || !polishedText.trim() || polishedText.length > 200) throw new Error('返回内容无效或超过 200 字')
    const changed = polishedText.trim() !== original
    if (changed) form.purpose = polishedText.trim()
    const message = !changed ? '本次未生成不同表述，已保留原文'
      : res.aiPowered === false ? '已进行基础整理（AI 暂不可用）' : 'AI 润色完成'
    polishTip.value = !changed && res.changed !== false ? message
      : Array.isArray(res.tips) && res.tips.length ? res.tips.join('；') : message
    if (changed && res.aiPowered !== false) ElMessage.success(message)
    else ElMessage.info(message)
  } catch (e) {
    if (!polishDisposed && revision === purposeRevision) polishTip.value = '润色未完成，已保留原文，请稍后重试'
  } finally {
    polishLoading.value = false
  }
}

// ========== AI 面板模式切换 ==========
const aiPanelMode = ref('suggest')  // 'suggest' = 智能推荐（单设备）, 'resources' = 资源组合（课程/毕设）

// ========== AI 智能资源推荐（课程/毕设） ==========
const resInput = ref('')
const resLoading = ref(false)
const resResult = ref(null)
const resSelectedGroup = ref(0)

async function handleRecommendResources() {
  if (!resInput.value.trim()) {
    ElMessage.warning('请描述课程/毕设需求')
    return
  }
  resLoading.value = true
  try {
    resResult.value = await aiRecommendResources({ requirement: resInput.value })
  } catch (e) {
    // 本地组合推荐（基于设备分类）
    resResult.value = localResourceGroup(resInput.value)
    ElMessage.info('AI 暂不可用，已基于现有设备分类推荐')
  } finally {
    resLoading.value = false
  }
}

// 本地资源组合推荐（基于设备分类的简单分组）
function localResourceGroup(requirement) {
  const req = requirement.toLowerCase()
  // 把设备按名称关键词分成几组
  const groups = {
    '分子生物学实验组': {
      reason: '覆盖 PCR、电泳、离心等常规分子实验',
      roles: [
        { match: /pcr|扩增|基因|核酸/, role: '扩增', count: 2 },
        { match: /离心|分离|提取/, role: '样品分离', count: 2 },
        { match: /电泳|凝胶|dna|rna/, role: '核酸检测', count: 1 },
        { match: /成像|观察|凝胶成像/, role: '结果观察', count: 1 }
      ]
    },
    '细胞培养实验组': {
      reason: '适合细胞传代、观察类实验',
      roles: [
        { match: /培养|孵箱|co2/, role: '细胞培养', count: 2 },
        { match: /显微|观察|镜/, role: '细胞观察', count: 2 },
        { match: /超净|无菌|操作台/, role: '无菌操作', count: 2 }
      ]
    },
    '光谱分析实验组': {
      reason: '适合蛋白质浓度测定、核酸定量等',
      roles: [
        { match: /光谱|分光|吸收|紫外|酶标/, role: '光谱分析', count: 2 },
        { match: /离心|分离/, role: '样品预处理', count: 1 }
      ]
    }
  }

  // 选出最匹配的组（默认前两个）
  const matchedGroupNames = []
  for (const name of Object.keys(groups)) {
    if (req.includes(name.slice(0, 3)) || name.slice(0, 3).split('').some(c => req.includes(c))) {
      matchedGroupNames.push(name)
    }
  }
  if (matchedGroupNames.length === 0) {
    matchedGroupNames.push('分子生物学实验组', '细胞培养实验组')
  }
  const picked = matchedGroupNames.slice(0, 2)

  const equipmentGroups = picked.map(name => {
    const cfg = groups[name]
    const equipList = cfg.roles.map(roleCfg => {
      // 在设备列表中找匹配的
      const found = equipmentList.value.find(e => roleCfg.match.test((e.name || '').toLowerCase()))
      if (found) {
        return { id: found.id, name: found.name, count: roleCfg.count, role: roleCfg.role }
      }
      return null
    }).filter(Boolean)
    return { name, reason: cfg.reason, equipments: equipList }
  }).filter(g => g.equipments.length > 0)

  return {
    summary: `根据需求 "${requirement}"，基于现有设备推荐 ${equipmentGroups.length} 套方案：`,
    equipmentGroups: equipmentGroups.length ? equipmentGroups : [{
      name: '通用实验方案',
      reason: '暂无匹配分类，展示所有可用设备',
      equipments: equipmentList.value.filter(e => e.status !== 'DISABLED').slice(0, 5)
        .map(e => ({ id: e.id, name: e.name, count: 1, role: '按需使用' }))
    }],
    scheduleSuggestions: [
      { label: '每周二/四 下午 14:00-17:00', reason: '学生空余时间集中' },
      { label: '集中预约 1 周', reason: '减少审批次数' }
    ]
  }
}

function applyResourceGroupToBatch() {
  // 双重保险：即便通过其他途径调到这个方法，学生也不允许进入批量预约
  if (!canUseResourceCombo.value) {
    ElMessage.warning('资源组合与批量预约仅教师、实验室管理员可用')
    return
  }
  if (!resResult.value?.equipmentGroups?.[resSelectedGroup.value]) return
  const group = resResult.value.equipmentGroups[resSelectedGroup.value]
  mode.value = 'batch'
  batchTitle.value = `AI 推荐：${group.name}`
  batchList.value = group.equipments.map(e => ({
    equipmentId: e.id,
    timeRange: [],
    purpose: `${group.name} - ${e.role}`
  }))
  ElMessage.success(`已切换到批量预约模式，预填 ${group.equipments.length} 台设备，请补充时间`)
}

// ========== AI 智能推荐 ==========
const aiInput = ref('')
const aiLoading = ref(false)
const aiResult = ref(null)
const selectedEquipmentId = ref(null)
const selectedTimeIdx = ref(0)

async function handleAiSuggest() {
  if (!aiInput.value.trim()) {
    ElMessage.warning('请先描述你的需求')
    return
  }
  aiLoading.value = true
  try {
    const res = await aiSuggest({ requirement: aiInput.value })
    aiResult.value = res
    selectedEquipmentId.value = res.equipmentSuggestions?.[0]?.id || null
    selectedTimeIdx.value = 0
  } catch (e) {
    // 本地快速推荐（基于当前设备列表的关键词匹配）
    aiResult.value = localSuggest(aiInput.value)
    selectedEquipmentId.value = aiResult.value.equipmentSuggestions?.[0]?.id || null
    selectedTimeIdx.value = 0
    ElMessage.info('AI 暂不可用，已基于现有设备列表推荐')
  } finally {
    aiLoading.value = false
  }
}

// 本地智能推荐（不依赖后端，基于关键词 + 设备列表）
function localSuggest(requirement) {
  const req = requirement.toLowerCase()
  // 设备关键词映射
  const keywordMap = [
    { kw: ['离心', '分离', '提取', '沉降', '蛋白质分离', '亚细胞'], match: /离心|分离|提取|沉降|蛋白|亚细胞/ },
    { kw: ['pcr', '扩增', '基因', '核酸', 'qpcr', '荧光定量'], match: /pcr|扩增|基因|核酸|定量|荧光/ },
    { kw: ['显微', '观察', '细胞', '形态', '倒置', '荧光显微'], match: /显微|观察|细胞|形态|镜/ },
    { kw: ['培养', '细胞培养', '恒温', 'co2', '孵箱'], match: /培养|孵箱|恒温|co2/ },
    { kw: ['电泳', '凝胶', 'dna', 'rna', '琼脂糖', 'sds'], match: /电泳|凝胶|dna|rna|琼脂糖|sds/ },
    { kw: ['光谱', '分光', '吸收', '紫外', '可见', '酶标'], match: /光谱|分光|吸收|紫外|酶标/ },
    { kw: ['液相', '色谱', 'hplc'], match: /色谱|液相|hplc/ },
    { kw: ['超净', '无菌', '生物安全', '操作台'], match: /超净|无菌|生物安全|操作台/ },
    { kw: ['冻干', '冷冻', '低温'], match: /冻干|冷冻|低温/ },
    { kw: ['超声', '粉碎', '破碎'], match: /超声|粉碎|破碎/ }
  ]

  // 匹配设备
  const matchedEquips = []
  for (const eq of equipmentList.value) {
    for (const rule of keywordMap) {
      if (rule.match.test(req)) {
        matchedEquips.push({
          id: eq.id,
          name: eq.name,
          reason: `匹配关键词「${rule.kw[0]}」，型号 ${eq.model}，位于 ${eq.location || '—'}`
        })
        break
      }
    }
  }

  // 没匹配到就返回前几个可用设备
  const suggestions = matchedEquips.length
    ? matchedEquips.slice(0, 3)
    : equipmentList.value
        .filter(e => e.status !== 'DISABLED')
        .slice(0, 3)
        .map(e => ({
          id: e.id,
          name: e.name,
          reason: `推荐常用设备（${e.model}，${e.location || '—'}）`
        }))

  // 推荐时间（本周可用时段）
  const now = new Date()
  const tomorrow = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1)
  const dayAfter = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 2)
  const fmt = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

  const timeSuggestions = [
    { start: `${fmt(tomorrow)} 09:00`, end: `${fmt(tomorrow)} 11:00`, label: '明天上午 09:00-11:00' },
    { start: `${fmt(tomorrow)} 14:00`, end: `${fmt(tomorrow)} 16:00`, label: '明天下午 14:00-16:00' },
    { start: `${fmt(dayAfter)} 09:00`, end: `${fmt(dayAfter)} 11:00`, label: '后天上午 09:00-11:00' }
  ]

  return {
    summary: matchedEquips.length
      ? `根据你的需求 "${requirement}"，在现有设备中匹配到 ${matchedEquips.length} 台相关设备：`
      : `关键词未完全匹配，推荐常用设备：`,
    equipmentSuggestions: suggestions,
    timeSuggestions
  }
}

function applyAiSuggestion() {
  if (selectedEquipmentId.value) form.equipmentId = selectedEquipmentId.value
  const t = aiResult.value?.timeSuggestions?.[selectedTimeIdx.value]
  if (t?.start && t?.end) {
    // Element Plus datetimerange 要求 "YYYY-MM-DD HH:mm:ss" 格式
    // 后端 timeSuggestion 返回的 LocalDateTime.toString() 只有分钟（秒为0时省略）
    // 需要补全秒数，否则 v-model 解析失败不会显示
    const padSec = (s) => {
      if (!s) return s
      return /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/.test(s) ? s + ':00' : s
    }
    form.timeRange = [padSec(t.start), padSec(t.end)]
  }
  ElMessage.success('已应用到左侧表单，请确认后提交')
}

// ========== 单次表单重置 ==========
function handleReset() {
  purposeRevision++
  polishTip.value = ''
  formRef.value?.resetFields()
  ElMessage.info('已清空预约信息')
}

// ========== 单次提交 ==========
async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const reservation = await createReservation({
      equipmentId: form.equipmentId,
      startTime: form.timeRange[0],
      endTime: form.timeRange[1],
      purpose: form.purpose
    })
    const message = reservation?.status === 'APPROVED'
      ? '预约已自动通过'
      : reservation?.status === 'PENDING'
        ? '预约提交成功，等待审批'
        : '预约提交成功，请在预约记录中查看'
    ElMessage.success(message)
  } finally {
    submitting.value = false
  }
}

// ========== 批量预约 ==========
const batchTitle = ref('')
const batchError = ref('')
const batchList = ref([createEmptyBatchItem()])

function createEmptyBatchItem() {
  return { equipmentId: '', timeRange: [], purpose: '' }
}
function addBatchItem() {
  batchList.value.push(createEmptyBatchItem())
}
function handleBatchReset() {
  if (submitting.value) return
  batchError.value = ''
  batchTitle.value = ''
  batchList.value = [createEmptyBatchItem()]
  ElMessage.info('已清空批量预约')
}
function removeBatchItem(idx) {
  batchList.value.splice(idx, 1)
}

async function handleBatchSubmit() {
  if (submitting.value) return
  batchError.value = ''
  submitting.value = true
  try {
    const rules = await getReservationRules()
    batchError.value = validateBatchReservation({ title: batchTitle.value, items: batchList.value, equipment: equipmentList.value, rules })
    if (batchError.value) {
      ElMessage.warning(batchError.value)
      return
    }
    const res = await batchCreateReservation({
      batchTitle: batchTitle.value.trim(),
      reservations: batchList.value.map(item => ({
        equipmentId: item.equipmentId,
        startTime: item.timeRange[0],
        endTime: item.timeRange[1],
        purpose: item.purpose.trim()
      }))
    })
    if (!Array.isArray(res) || res.length !== batchList.value.length) {
      batchError.value = '返回的预约数量与提交数量不一致，请先查看预约记录确认结果，勿重复提交'
      return
    }
    ElMessage.success(`批量预约提交成功，共 ${res.length} 条${res.every(r => r.status === 'APPROVED') ? '，已自动通过' : '，请查看各设备审批状态'}`)
    // 清空表单
    batchTitle.value = ''
    batchList.value = [createEmptyBatchItem()]
  } catch (e) {
    // 业务拒绝由请求层提示；网络异常可能发生在提交之后，不能拆单重试。
    batchError.value = e?.code && typeof e.code === 'number'
      ? e.message || '批量预约未通过校验，请检查后重试'
      : '未能确认批量预约结果，请先查看预约记录，确认后再重试'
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
.reservation-create { padding: 20px; display: flex; flex-direction: column; gap: 16px; }
.page-header { display: flex; justify-content: space-between; align-items: center; }
.page-header h2 { font-size: 20px; color: #303133; }
.reservation-tabs :deep(.el-tabs__header) { margin: 0; padding: 0 12px; }
.section-title {
  font-size: 16px; margin-bottom: 20px;
  padding-bottom: 10px; border-bottom: 1px solid #ebeef5;
}
/* AI 面板 */
.ai-panel {
  border: 2px solid #764ba233;
  background: linear-gradient(180deg, #faf7ff 0%, #ffffff 100%);
}
.ai-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.ai-title { display: flex; align-items: center; gap: 8px; font-size: 16px; font-weight: 600; color: #303133; }
.ai-desc { font-size: 13px; color: #909399; margin-bottom: 16px; }
.ai-input { display: flex; flex-direction: column; gap: 10px; }
.ai-submit { align-self: flex-end; }
.ai-result { margin-top: 16px; }
.ai-summary { background: #f5f7fa; padding: 10px 12px; border-radius: 6px; font-size: 13px; color: #606266; line-height: 1.6; }
.result-sub { font-size: 13px; color: #606266; margin: 10px 0 6px; font-weight: 600; }
.ai-mode-switch { margin-bottom: 14px; }
.group-detail { margin-top: 10px; }
.group-reason { font-size: 12px; color: #764ba2; margin-bottom: 8px; background: #faf7ff; padding: 6px 10px; border-radius: 4px; }
.schedule-suggest { margin-top: 12px; }
.schedule-item {
  display: flex; align-items: center; gap: 6px; font-size: 12px;
  color: #606266; padding: 6px 10px; background: #ecf5ff; border-radius: 4px; margin-bottom: 6px;
}
.schedule-reason { margin-left: auto; font-size: 11px; color: #909399; }
.apply-btn { margin-top: 14px; }
/* 润色提示 */
.polish-tip { margin-left: 10px; font-size: 12px; color: #67c23a; }
/* 批量预约 */
.batch-section { padding: 0; }
.batch-list { display: flex; flex-direction: column; gap: 16px; }
.batch-item {
  border: 1px dashed #dcdfe6; border-radius: 8px; padding: 14px 18px; background: #fafbfc;
}
.batch-item-header {
  display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;
}
.item-label { font-size: 13px; font-weight: 600; color: #606266; }
.batch-actions {
  display: flex; gap: 12px; align-items: center;
}
.batch-tip { font-size: 13px; color: #909399; margin-left: auto; }
</style>
