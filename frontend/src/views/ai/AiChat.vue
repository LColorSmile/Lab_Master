<template>
  <div class="ai-chat page-container">
    <div class="page-header">
      <h2>AI 智能助手</h2>
      <div class="header-tips">
        <span class="tip-text">设备操作、预约规则与实验室知识</span>
      </div>
    </div>

    <!-- 快捷问题区 -->
    <div class="quick-questions">
      <span class="quick-label">试试问我：</span>
      <el-tag
        v-for="q in presets"
        :key="q.question"
        class="quick-tag"
        effect="plain"
        @click="askPreset(q)"
      >{{ q.question }}</el-tag>
    </div>

    <!-- 对话区 -->
    <div class="chat-window" ref="chatWindowRef">
      <div v-if="messages.length === 0" class="chat-empty">
        <el-icon :size="48" color="#c0c4cc"><ChatDotRound /></el-icon>
        <p>你好，我是实验室 AI 助手</p>
        <p class="empty-tip">可以问我关于设备操作、故障排查、安全规范等问题</p>
      </div>

      <div v-for="(msg, idx) in messages" :key="idx" class="chat-message" :class="msg.role">
        <div class="avatar">
          <el-avatar v-if="msg.role === 'user'" :size="32" :src="userStore.userInfo?.avatar">
            {{ userStore.userInfo?.nickname?.[0] || 'U' }}
          </el-avatar>
          <el-avatar v-else :size="32" class="ai-avatar">
            <el-icon><MagicStick /></el-icon>
          </el-avatar>
        </div>
        <div class="msg-body">
          <div class="bubble" v-html="formatMessage(msg.content)"></div>
          <div v-if="msg.role === 'ai' && msg.knowledgeMatched === false" class="answer-notice">
            本地知识库未命中，请结合实际情况判断 AI 回答。
          </div>
          <div v-if="msg.sources?.length" class="source-list">
            <span class="source-label">参考资料：</span>
            <template v-for="source in msg.sources" :key="source.index">
              <a
                v-if="source.sourceUrl"
                :href="source.sourceUrl"
                target="_blank"
                rel="noopener noreferrer"
              >[{{ source.category === 'WEB' ? '网络来源' : `知识库${source.index}` }}] {{ source.title }}</a>
              <span v-else>[知识库{{ source.index }}] {{ source.title }}<template v-if="source.sourceName?.trim() !== '实验室知识库初始化模板'">（{{ source.sourceName || '本地知识库' }}）</template></span>
            </template>
          </div>
        </div>
      </div>

      <!-- 打字指示器 -->
      <div v-if="typing" class="chat-message ai">
        <div class="avatar">
          <el-avatar :size="32" class="ai-avatar">
            <el-icon><MagicStick /></el-icon>
          </el-avatar>
        </div>
        <div class="bubble typing-bubble">
          <span></span><span></span><span></span>
        </div>
      </div>
    </div>

    <!-- 输入区 -->
    <div class="chat-input-area">
      <el-input
        v-model="inputText"
        type="textarea"
        :rows="2"
        placeholder="输入你的问题，如：荧光显微镜屏幕亮但进不去系统怎么办？"
        resize="none"
        @keydown.enter.exact.prevent="handleSend"
      />
      <div class="input-actions">
        <el-button :icon="Delete" @click="clearHistory">清空对话</el-button>
        <el-button
          type="primary"
          :icon="Promotion"
          :loading="typing"
          :disabled="!inputText.trim()"
          @click="handleSend"
        >发送</el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, nextTick, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { MagicStick, Promotion, Delete, ChatDotRound } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { aiChat, getAiPresets } from '@/api/ai'

const userStore = useUserStore()
const route = useRoute()
const inputText = ref('')
const messages = ref([])
const typing = ref(false)
const chatWindowRef = ref(null)

// 预置问答从后端拉取（点击直接渲染答案，不发请求、不消耗 token）
const presets = ref([])
// 加载失败时的兜底——保证快捷按钮永远可见
const FALLBACK_PRESETS = [
  { question: '高速离心机无法启动怎么办？', answer: '1. 检查电源线、插座是否有电\n2. 确认门盖已扣紧（联锁保护）\n3. 对称放置样品，重量差 < 0.1g\n4. 多次无效请提交报修工单' },
  { question: 'PCR 仪的操作步骤是什么？', answer: '1. 开机自检（约 1 分钟）\n2. 样品分装到 PCR 管/板\n3. 设置程序：95°C 预变性 → 循环（变性/退火/延伸）→ 72°C 终延伸\n4. 运行结束后待降至 40°C 以下再开盖' },
  { question: '实验室有哪些安全规范？', answer: '1. 必须穿实验服、戴手套\n2. 实验室内严禁饮食\n3. 强酸强碱在通风橱操作\n4. 用电安全、湿手勿碰电源\n5. 离开前断电关窗锁门' },
  { question: '显微镜使用完怎么收起来？', answer: '1. 取出载玻片，擦镜纸清洁镜头\n2. 载物台降至最低\n3. 物镜转至最低倍（4×）\n4. 关光源（先灯后电）\n5. 盖防尘罩，归位登记' }
]

// markdown 简易渲染（支持加粗、有序/无序列表）
function formatMessage(text) {
  if (!text) return ''
  let html = text
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    // 无序列表 - 先转 <li>，再把连续 <li> 包成 <ul>
    .replace(/^- (.+)$/gm, '<li>$1</li>')
    // 有序列表 1. - 转 <ol><li>
    .replace(/^(\d+)\. (.+)$/gm, '<li>$2</li>')
    // 把连续的 <li> 包成 <ul>
    .replace(/((?:<li>.*?<\/li>\n?)+)/g, '<ul>$1</ul>')
    .replace(/\n/g, '<br>')
  return html
}

function scrollToBottom() {
  nextTick(() => {
    const el = chatWindowRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

async function sendMessage(text) {
  const content = text.trim()
  if (!content || typing.value) return

  messages.value.push({ role: 'user', content })
  inputText.value = ''
  typing.value = true
  scrollToBottom()

  try {
    const history = messages.value.slice(-10).map(m => ({ role: m.role === 'user' ? 'user' : 'assistant', content: m.content }))
    // AI 接口可能较慢（LLM 生成需要时间），单独设 60 秒超时
    const res = await aiChat({ message: content, history }, { timeout: 60000 })
    messages.value.push({
      role: 'ai',
      content: res?.reply || res || '抱歉，AI 没有返回有效内容',
      knowledgeMatched: res?.knowledgeMatched,
      answerMode: res?.answerMode,
      sources: res?.sources || []
    })
  } catch (e) {
    const isTimeout = e.code === 'ECONNABORTED' || e.message?.includes('timeout')
    if (isTimeout) {
      messages.value.push({ role: 'ai', content: 'AI 回复超时了，请稍后再试。' })
    } else {
      messages.value.push({ role: 'ai', content: '抱歉，AI 服务暂时不可用，请稍后再试。' })
    }
  } finally {
    typing.value = false
    scrollToBottom()
  }
}

function handleSend() {
  sendMessage(inputText.value)
}

function clearHistory() {
  messages.value = []
  inputText.value = ''
}

/**
 * 点击快捷按钮：本地直接插入问答，不发请求、不消耗 token
 * 拉取失败时回退到 FALLBACK_PRESETS，保证按钮永远可用
 */
function askPreset(preset) {
  messages.value.push({ role: 'user', content: preset.question })
  messages.value.push({ role: 'ai', content: preset.answer })
  scrollToBottom()
}

async function loadPresets() {
  try {
    const res = await getAiPresets()
    if (Array.isArray(res) && res.length > 0) {
      presets.value = res
    } else {
      presets.value = FALLBACK_PRESETS
    }
  } catch (e) {
    presets.value = FALLBACK_PRESETS
  }
}

onMounted(() => {
  // 从工作台带入问题，交给用户确认后发送。
  if (typeof route.query.question === 'string') inputText.value = route.query.question.slice(0, 500)
  loadPresets()
})
</script>

<style scoped>
.ai-chat {
  height: calc(100dvh - 64px);
  min-height: 600px;
  display: flex;
  flex-direction: column;
  padding: 16px 20px;
  gap: 12px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.page-header h2 {
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}
.header-tips {
  display: flex;
  align-items: center;
  gap: 10px;
}
.tip-text {
  font-size: 13px;
  color: #909399;
}
.quick-questions {
  background: #fff;
  border-radius: 10px;
  padding: 12px 16px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}
.quick-label {
  font-size: 13px;
  color: #909399;
}
.quick-tag {
  cursor: pointer;
  transition: all 0.2s;
}
.quick-tag:hover {
  color: #3269e8;
  border-color: #3269e8;
}
.chat-window {
  flex: 1;
  background: #fff;
  border-radius: 10px;
  padding: 20px;
  overflow-y: auto;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}
.chat-empty {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #909399;
}
.chat-empty p {
  margin-top: 12px;
  font-size: 15px;
}
.chat-empty .empty-tip {
  font-size: 13px;
  margin-top: 6px;
}
.chat-message {
  display: flex;
  gap: 12px;
  margin-bottom: 18px;
  align-items: flex-start;
}
.chat-message.user {
  flex-direction: row-reverse;
}
.ai-avatar {
  background: #3269e8;
  color: #fff;
}
.msg-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-width: 68%;
  min-width: 0;
}
.chat-message.user .msg-body {
  align-items: flex-end;
}
.bubble {
  padding: 12px 16px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.7;
  color: #303133;
}
.chat-message.user .bubble {
  background: #3269e8;
  color: #fff;
  border-bottom-right-radius: 4px;
}
.chat-message.ai .bubble {
  background: #f5f7fa;
  border-bottom-left-radius: 4px;
}
.answer-notice {
  padding: 7px 10px;
  border-radius: 6px;
  background: #fdf6ec;
  color: #b88230;
  font-size: 12px;
}
.source-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border-left: 3px solid #a8abb2;
  background: #fafafa;
  color: #606266;
  font-size: 12px;
}
.source-label {
  font-weight: 600;
  color: #303133;
}
.source-list a {
  color: #409eff;
  text-decoration: none;
}
.source-list a:hover {
  text-decoration: underline;
}
.bubble :deep(ul) {
  margin: 6px 0 0 0;
  padding-left: 20px;
}
.bubble :deep(li) {
  margin-bottom: 4px;
}
.typing-bubble {
  display: flex;
  gap: 4px;
  padding: 14px 18px;
}
.typing-bubble span {
  width: 8px;
  height: 8px;
  background: #c0c4cc;
  border-radius: 50%;
  animation: typing 1.4s infinite;
}
.typing-bubble span:nth-child(2) { animation-delay: 0.2s; }
.typing-bubble span:nth-child(3) { animation-delay: 0.4s; }
@keyframes typing {
  0%, 60%, 100% { transform: translateY(0); opacity: 0.4; }
  30% { transform: translateY(-6px); opacity: 1; }
}
.chat-input-area {
  background: #fff;
  border-radius: 10px;
  padding: 14px 16px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}
.input-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 10px;
}
.quick-questions, .chat-window, .chat-input-area { border: 1px solid var(--app-border); box-shadow: none; border-radius: var(--app-radius); }
.chat-window { min-height: 180px; }
@media (max-width: 767px) {
  .ai-chat { height: calc(100dvh - 60px); }
  .msg-body { max-width: 82%; }
  .header-tips { display: none; }
}
</style>
