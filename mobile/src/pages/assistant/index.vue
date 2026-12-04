<template>
  <view class="page"><view class="title">实验室助手</view><view class="subtitle">设备使用、预约流程，随时问一问</view><view class="hint">涉及设备安全的问题，请以实验室规范和管理员指导为准。</view>
    <view v-for="(item,index) in messages" :key="index" class="card" :class="{'selected-card':item.role==='user'}"><view class="muted">{{ item.role==='user' ? '我' : '实验室助手' }}</view><view class="paragraph">{{ item.content }}</view></view>
    <view v-if="busy" class="muted">正在思考，请稍候…</view><view v-if="error" class="error">{{ error }}</view>
    <view class="card"><textarea v-model="message" maxlength="2000" placeholder="例如：预约设备后，什么时候可以签到？" /><button class="primary" style="margin-top:20rpx" :disabled="busy || !message.trim()" :loading="busy" @click="send">发送问题</button></view>
    <button v-if="messages.length" class="ghost" :disabled="busy" @click="messages=[]">清空本次对话</button>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow, onUnload } from '@dcloudio/uni-app'
import { request } from '../../services/api'
import { requireLogin } from '../../services/session'
const messages = ref([]), message = ref(''), busy = ref(false), error = ref('')
let disposed = false
onShow(requireLogin); onUnload(() => { disposed=true })
async function send() {
  if (busy.value || !message.value.trim()) return
  const text=message.value.trim(); busy.value=true; error.value=''
  try {
    const response=await request('/ai/chat',{method:'POST',timeout:60000,data:{message:text,history:messages.value.slice(-10)}})
    if (disposed) return
    messages.value.push({role:'user',content:text},{role:'assistant',content:response.reply || '暂时没有回复，请稍后重试'})
    message.value=''
  } catch(e) { if(!disposed) error.value=e.message } finally { busy.value=false }
}
</script>
