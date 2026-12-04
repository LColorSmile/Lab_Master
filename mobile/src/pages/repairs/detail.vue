<template>
  <view class="page"><view class="row" style="margin-bottom:24rpx"><text class="title">报修进度</text><button class="small" :disabled="loading" @click="load">刷新</button></view>
    <view v-if="error" class="error">{{ error }}</view>
    <view v-if="item" class="card"><text class="tag">{{ repairLabel(item.status) }}</text><view class="title" style="margin-top:20rpx">{{ item.title }}</view><view class="subtitle">{{ item.equipmentName }}</view><view class="paragraph">{{ item.description }}</view><view class="details"><view class="row"><text class="muted">紧急程度</text><text>{{ label(item.priority) }}</text></view><view class="row"><text class="muted">报修人</text><text>{{ item.reporterName || '—' }}</text></view><view class="row"><text class="muted">提交时间</text><text>{{ time(item.createTime) }}</text></view><view class="row"><text class="muted">处理人</text><text>{{ item.handlerName || '待分配' }}</text></view><view v-if="item.acceptTime" class="row"><text class="muted">接单时间</text><text>{{ time(item.acceptTime) }}</text></view><view v-if="item.completeTime" class="row"><text class="muted">完成时间</text><text>{{ time(item.completeTime) }}</text></view></view><view v-if="item.aiDiagnosis" class="hint">AI 初步诊断：{{ item.aiDiagnosis }}</view><view v-if="item.repairResult" class="hint">处理结果：{{ item.repairResult }}</view><view v-if="isAdmin && item.status==='PENDING'" class="actions"><button class="primary" :loading="busy" :disabled="busy" @click="assign">接单处理</button></view><view v-if="isAdmin && item.status==='PROCESSING'" class="field"><text class="label">维修结果（可选）</text><textarea v-model="result" maxlength="1000" placeholder="记录维修处理情况" /><button class="primary" :loading="busy" :disabled="busy" @click="complete">标记完成</button></view></view>
    <view v-else-if="loading" class="empty">正在加载…</view>
  </view>
</template>
<script setup>
import { ref, computed } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { get, post, put } from '../../services/api'
import { requireLogin, session } from '../../services/session'
import { label, time, repairLabel, toast, confirmAction } from '../../services/format'
const id = ref(''), item = ref(null), error = ref(''), loading = ref(false),busy=ref(false),result=ref('')
const isAdmin=computed(()=>['ADMIN','SYS_ADMIN'].includes(session.user?.role))
onLoad(q => { id.value = q.id })
async function load() { if (!requireLogin() || loading.value) return; loading.value = true; error.value = ''; try { item.value = await get('/repairs/'+id.value) } catch(e) { error.value = e.message } finally { loading.value = false } }
async function assign(){if(busy.value||!await confirmAction('确定接手这张报修工单吗？'))return;busy.value=true;error.value='';try{await post(`/repairs/${id.value}/assign`);toast('已接单');await load()}catch(e){error.value=e.message}finally{busy.value=false}}
async function complete(){if(busy.value||!await confirmAction('确定维修完成吗？'))return;busy.value=true;error.value='';try{await put(`/repairs/${id.value}/status`,{status:'DONE',result:result.value.trim()});toast('工单已完成');await load()}catch(e){error.value=e.message}finally{busy.value=false}}
onShow(load)
</script>
