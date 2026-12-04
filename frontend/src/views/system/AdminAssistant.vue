<template>
  <div class="assistant-page page-container">
    <div class="page-header">
      <div>
        <h2>管理员工作助手</h2>
        <p>询问业务数据、直接导出 Excel，核对违规候选人并确认拉黑。</p>
      </div>
      <el-tag type="warning" effect="plain">仅管理员可用</el-tag>
    </div>

    <el-alert
      title="可直接导出统计报表、预约记录和审计日志；设备操作等问题请使用 AI 智能助手。"
      type="info" :closable="false" show-icon class="notice"
    />

    <div class="workspace">
      <section class="chat-panel">
        <div class="panel-heading">
          <strong>数据问答</strong>
          <el-select v-model="days" size="small" style="width: 150px" aria-label="统计范围">
            <el-option :value="7" label="近 7 天" />
            <el-option :value="30" label="近 30 天" />
            <el-option :value="90" label="近 90 天" />
            <el-option :value="365" label="近 365 天" />
          </el-select>
        </div>
        <div class="examples">
          <el-button v-for="prompt in prompts" :key="prompt" size="small" plain @click="ask(prompt)">
            {{ prompt }}
          </el-button>
        </div>
        <div ref="messageArea" class="message-area">
          <div v-if="messages.length === 0" class="empty">
            例如问：“有几个人违规？”或说：“导出近 30 天统计报表”。
          </div>
          <div v-for="(message, index) in messages" :key="index" class="message" :class="message.role">
            <div class="message-label">{{ message.role === 'user' ? '你' : '工作助手' }}</div>
            <div class="message-text">{{ message.text }}</div>
            <div v-if="message.asOf" class="message-source">{{ message.source }} · 截至 {{ message.asOf }}</div>
          </div>
          <div v-if="asking" class="loading-text">正在处理问题…</div>
        </div>
        <div class="composer">
          <el-input
            v-model="question" type="textarea" :rows="2" maxlength="500" show-word-limit
            placeholder="询问业务数据，或说“导出近 30 天统计报表”" @keydown.enter.exact.prevent="ask(question)"
          />
          <el-button type="primary" :loading="asking" :disabled="!question.trim()" @click="ask(question)">
            发送
          </el-button>
        </div>
      </section>

      <section class="candidate-panel">
        <div class="panel-heading">
          <strong>违规拉黑候选人</strong>
          <el-button size="small" :loading="loadingCandidates" @click="loadCandidates">刷新</el-button>
        </div>
        <p class="rule-note" v-if="candidateData">
          {{ candidateData.windowDays === 0 ? '全部历史' : `近 ${candidateData.windowDays} 天` }}
          违约超过 {{ candidateData.threshold }} 次，且有尚未处理的新违约。
          确认后{{ candidateData.blacklistDays === 0 ? '永久拉黑' : `拉黑 ${candidateData.blacklistDays} 天` }}。
        </p>
        <p class="rule-note">若自动拉黑已开启，达到条件的用户通常会由定时任务先行处理。</p>
        <el-table :data="candidateData?.items || []" v-loading="loadingCandidates" stripe size="small" max-height="520" empty-text="当前没有符合规则的候选人">
          <el-table-column label="用户" min-width="145">
            <template #default="{ row }">
              <div class="user-name">{{ row.nickname || row.username }}</div>
              <div class="user-account">{{ row.username }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="violationCount" label="违约次数" width="90" />
          <el-table-column label="操作" width="92">
            <template #default="{ row }">
              <el-button link type="danger" :loading="confirmingId === row.userId" @click="confirm(row)">
                确认拉黑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <p v-if="candidateData?.truncated" class="rule-note">候选人较多，当前只显示前 100 人。</p>
      </section>
    </div>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { askAdminAssistant, getAdminAssistantCandidates, confirmCandidateBlacklist } from '@/api/adminAssistant'
import { exportStatistics, exportReservations, exportAuditLogs } from '@/api/system'
import { downloadBlob, extractFilename } from '@/utils/download'

const prompts = ['有几个人违规？', '最近哪些设备用得最多？', '哪些人符合拉黑规则？', '当前有多少待审批预约？', '报修工单情况如何？', '设备状态怎么样？', '导出近 30 天统计报表', '导出预约记录', '导出审计日志']
const days = ref(30)
const question = ref('')
const messages = ref([])
const candidateData = ref(null)
const asking = ref(false)
const loadingCandidates = ref(false)
const confirmingId = ref(null)
const messageArea = ref(null)

function scrollMessages() {
  nextTick(() => {
    if (messageArea.value) messageArea.value.scrollTop = messageArea.value.scrollHeight
  })
}

async function ask(raw) {
  const text = raw?.trim()
  if (!text || asking.value) return
  question.value = ''
  messages.value.push({ role: 'user', text })
  asking.value = true
  scrollMessages()
  try {
    const result = await askAdminAssistant(text, days.value)
    const answer = { role: 'assistant', text: result.reply, asOf: result.asOf, source: result.source }
    messages.value.push(answer)
    if (result.candidates) candidateData.value = result.candidates
    if (result.export) {
      try {
        await downloadExport(result.export)
        answer.text = `已导出${result.export.label} Excel，请查看浏览器下载。`
        ElMessage.success('导出成功')
      } catch (error) {
        answer.text = `导出失败：${error?.message || '请稍后重试。'}`
      }
    }
  } catch (error) {
    messages.value.push({ role: 'assistant', text: '查询失败，请稍后重试。' })
  } finally {
    asking.value = false
    scrollMessages()
  }
}

async function downloadExport(plan) {
  const params = plan.params || {}
  let response, defaultName
  if (plan.type === 'statistics') {
    response = await exportStatistics(params)
    defaultName = `统计报表_${params.days}天.xlsx`
  } else if (plan.type === 'reservations') {
    response = await exportReservations(params)
    defaultName = '预约记录.xlsx'
  } else if (plan.type === 'auditLogs') {
    response = await exportAuditLogs(params)
    defaultName = '审计日志.xlsx'
  } else {
    throw new Error('不支持的导出类型')
  }
  if (!(response?.data instanceof Blob)
      || !String(response.headers?.['content-type'] || '').includes('spreadsheetml')) {
    throw new Error('服务器未返回 Excel 文件')
  }
  downloadBlob(response.data, extractFilename(response.headers) || defaultName)
}

async function loadCandidates() {
  loadingCandidates.value = true
  try {
    candidateData.value = await getAdminAssistantCandidates()
  } catch {
    candidateData.value = null
  } finally {
    loadingCandidates.value = false
  }
}

async function confirm(row) {
  const duration = candidateData.value?.blacklistDays === 0
    ? '永久' : `${candidateData.value?.blacklistDays} 天`
  try {
    await ElMessageBox.confirm(
      `将 ${row.nickname || row.username}（${row.username}）列入黑名单？当前统计违约 ${row.violationCount} 次，期限为 ${duration}。系统会在提交时重新核对规则与记录。`,
      '确认拉黑',
      { confirmButtonText: '确认执行', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  confirmingId.value = row.userId
  try {
    const result = await confirmCandidateBlacklist(row.userId)
    ElMessage.success('已加入黑名单')
    messages.value.push({ role: 'assistant', text: `已将 ${row.nickname || row.username} 加入黑名单（记录 #${result.blacklistId}），操作已留痕。` })
  } catch {
    messages.value.push({ role: 'assistant', text: '拉黑未完成。可能是规则或用户状态已变化，请核对刷新后的名单。' })
  } finally {
    confirmingId.value = null
    await loadCandidates()
    scrollMessages()
  }
}

onMounted(loadCandidates)
</script>

<style scoped>
.assistant-page { padding: 20px; }
.page-header { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 16px; }
.page-header h2 { margin: 0 0 5px; font-size: 22px; }
.page-header p, .rule-note { margin: 0; color: #667085; font-size: 13px; line-height: 1.6; }
.notice { margin-bottom: 16px; }
.workspace { display: grid; grid-template-columns: minmax(420px, 1.35fr) minmax(360px, 1fr); gap: 16px; }
.chat-panel, .candidate-panel { min-width: 0; background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 16px; }
.panel-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.examples { display: flex; gap: 7px; flex-wrap: wrap; margin-bottom: 14px; }
.message-area { height: 430px; overflow-y: auto; padding: 14px; background: #f7f9fc; border-radius: 8px; }
.empty { color: #98a2b3; text-align: center; margin-top: 170px; font-size: 13px; }
.message { margin-bottom: 14px; max-width: 88%; }
.message.user { margin-left: auto; }
.message-label { color: #667085; font-size: 12px; margin-bottom: 4px; }
.message-text { white-space: pre-wrap; line-height: 1.6; background: #fff; padding: 10px 12px; border-radius: 8px; font-size: 14px; }
.message.user .message-text { background: #e8f1ff; }
.message-source { color: #98a2b3; font-size: 11px; margin-top: 4px; }
.loading-text { color: #667085; font-size: 13px; }
.composer { display: flex; gap: 10px; align-items: flex-end; margin-top: 14px; }
.composer :deep(.el-textarea) { flex: 1; }
.rule-note { margin-bottom: 12px; }
.user-name { font-weight: 600; }
.user-account { color: #98a2b3; font-size: 12px; }
@media (max-width: 980px) { .workspace { grid-template-columns: 1fr; } }
</style>
