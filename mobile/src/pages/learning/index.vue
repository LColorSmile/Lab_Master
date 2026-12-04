<template>
  <view class="page">
    <view class="row"><text class="title">学习解除限制</text><button class="small" :disabled="loading" @click="refresh">刷新状态</button></view>
    <view class="subtitle">阅读安全知识，完成后可解除本人的限期限制。</view>
    <view v-if="error || reading.error" class="error">{{ error || reading.error }}</view>
    <view v-if="loading" class="empty">正在加载…</view><view v-else-if="!bans.length && !error" class="empty">当前没有生效中的用户黑名单</view>
    <view v-for="ban in bans" :key="ban.id" class="card" style="margin-top:24rpx"><view class="strong">{{ ban.reason }}</view><view class="muted" style="margin:16rpx 0">{{ ban.expire_time ? '限制截止：'+time(ban.expire_time) : '永久限制，请联系管理员，不能通过学习解除' }}</view><button v-if="ban.expire_time" :disabled="busy || reading.busy" @click="begin(ban)">{{ ban.task_id ? '继续学习' : '开始学习' }}</button></view>
    <view v-if="task && !task.released_at">
      <view class="section-title">学习进度 {{ completed }}/{{ task.articles.length }}</view><view class="hint">保持页面可见，达到阅读时长后确认。切换到后台、离开页面或断网会暂停。</view>
      <view v-for="a in task.articles" :key="a.knowledge_id" class="card" :class="{'selected-card':reading.articleId===a.knowledge_id}" @click="open(a)"><view class="strong">{{ a.title }}</view><view class="muted">{{ a.confirmed_at ? '已完成' : (reading.articleId===a.knowledge_id ? reading.seconds : a.read_seconds)+'/'+a.required_seconds+' 秒' }}</view></view>
      <view v-if="current" id="reading-content" class="card">
        <view class="strong">{{ current.title }}</view><view class="paragraph">{{ current.content }}</view>
        <view class="reading-progress"><view class="reading-progress-fill" :style="{width:percentage+'%'}" /></view>
        <view class="muted reading-time">{{ readingStatus }} · {{ reading.seconds }}/{{ current.required_seconds }} 秒</view>
        <view class="actions"><button v-if="!reading.running && !current.confirmed_at" :disabled="busy || reading.busy" @click="open(current)">继续阅读</button><button class="primary" :disabled="!canConfirm || busy || reading.busy" @click="reader.confirm()">{{ current.confirmed_at ? '已确认阅读' : '我已阅读并理解' }}</button></view>
      </view>
      <button class="primary" :loading="busy" :disabled="busy || reading.busy || !task.articles.length || completed!==task.articles.length" @click="release">完成学习，解除本次限制</button>
    </view>
  </view>
</template>
<script setup>
import { computed, ref } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { get, post } from '../../services/api'
import { requireLogin, session } from '../../services/session'
import { time, toast } from '../../services/format'
import { createReader } from '../../services/reader.mjs'
const bans = ref([]), task = ref(null), error = ref(''), busy = ref(false), loading = ref(false)
const reading = ref({ articleId: null, seconds: 0, running: false, busy: false, error: '' })
let visible = false, disposed = false
const reader = createReader({
  send: (t,a,data) => post(`/learning/tasks/${t}/articles/${a}`,data),
  available: () => visible && session.visible && session.online && !!session.token,
  changed: state => { reading.value = state; if (state.task) task.value = state.task }
})
const current = computed(() => task.value?.articles.find(a=>a.knowledge_id===reading.value.articleId))
const completed = computed(() => task.value?.articles.filter(a=>a.confirmed_at).length || 0)
const percentage = computed(() => current.value ? Math.min(100,Math.floor(reading.value.seconds/current.value.required_seconds*100)) : 0)
const canConfirm = computed(() => current.value && !current.value.confirmed_at && reading.value.running && current.value.read_seconds>=current.value.required_seconds)
const readingStatus = computed(() => current.value?.confirmed_at ? '已确认阅读' : !reading.value.running ? '阅读已暂停' : reading.value.seconds >= current.value?.required_seconds && !canConfirm.value ? '正在保存阅读进度' : '正在记录阅读时间')
async function refresh() { if (!requireLogin() || loading.value) return; loading.value = true; error.value = ''; try { bans.value = await get('/learning/my') } catch(e) { error.value=e.message } finally { loading.value=false } }
async function begin(ban) {
  if (busy.value || reading.value.busy) return
  busy.value=true; error.value=''
  await reader.pause()
  try { const result = await post(`/learning/blacklists/${ban.id}/start`); if (!disposed) { task.value=result; reader.setTask(result) } }
  catch(e) { error.value=e.message } finally { busy.value=false }
}
async function open(article) {
  if (busy.value || reading.value.busy || !visible) return
  if (!session.online) { error.value='网络已断开，请联网后继续阅读'; return }
  error.value=''; await reader.open(task.value,article.knowledge_id)
  if (visible) uni.pageScrollTo({ selector: '#reading-content', duration: 250 })
}
async function release() {
  if (busy.value || completed.value!==task.value?.articles.length) return
  busy.value=true; error.value=''; await reader.pause()
  try { await post(`/learning/tasks/${task.value.id}/release`); task.value=null; reader.setTask(null); await refresh(); toast(bans.value.length?'本次限制已解除，仍有其他限制':'学习完成，限制已解除') }
  catch(e) { error.value=e.message } finally { busy.value=false }
}
const appHidden = () => reader.pause()
const network = online => { if (!online) reader.pause() }
uni.$on('app-hidden',appHidden); uni.$on('network-change',network)
onShow(() => { visible=true; refresh() })
onHide(() => { visible=false; reader.pause() })
onUnload(() => { visible=false; disposed=true; reader.dispose(); uni.$off('app-hidden',appHidden); uni.$off('network-change',network) })
</script>
