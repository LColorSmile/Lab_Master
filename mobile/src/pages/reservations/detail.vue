<template>
  <view class="page">
    <view class="row" style="margin-bottom:24rpx"><text class="title">预约详情</text><button class="small" :disabled="busy || loading" @click="load">刷新状态</button></view>
    <view v-if="error" class="error">{{ error }}</view>
    <view v-if="item?.batchGroupId" class="hint">此设备属于一次多设备预约。<button class="small" @click="go('/pages/reservations/group?id='+id)">查看本次预约 / 统一签到</button></view>
    <view v-if="item" class="card">
      <view class="row"><text class="strong grow">{{ item.equipmentName }}</text><text class="tag">{{ label(item.status) }}</text></view>
      <view class="details"><view class="row"><text class="muted">开始</text><text>{{ time(item.startTime) }}</text></view><view class="row"><text class="muted">结束</text><text>{{ time(item.endTime) }}</text></view><view class="row"><text class="muted">履约状态</text><text>{{ label(item.fulfillStatus || 'NOT_STARTED') }}</text></view><view v-if="item.checkInTime" class="row"><text class="muted">签到时间</text><text>{{ time(item.checkInTime) }}</text></view><view v-if="item.checkOutTime" class="row"><text class="muted">签退时间</text><text>{{ time(item.checkOutTime) }}</text></view></view>
      <view class="paragraph">{{ item.purpose }}</view><view v-if="item.remark" class="hint">审批说明：{{ item.remark }}</view>
      <view v-if="item.checkInHint || item.checkOutHint" class="hint">{{ item.checkInHint || item.checkOutHint }}</view>
      <view class="actions" v-if="item.canCheckIn || item.canCheckOut"><button v-if="item.canCheckIn" class="primary" :disabled="busy || !!item.checkInHint" :loading="busy" @click="act('check-in','确认现在签到？请先到达实验室。')">签到</button><button v-if="item.canCheckOut" class="primary" :disabled="busy || !!item.checkOutHint" :loading="busy" @click="act('check-out','确认已结束使用并整理好设备？')">签退</button></view>
      <view v-if="canChange || canCancel" class="actions"><button v-if="canChange" :disabled="busy" @click="go('/pages/reservations/form?id='+id+(item.batchGroupId?'&group=1':''))">{{ item.batchGroupId ? '改签本次预约' : '申请改签' }}</button><button v-if="canCancel" class="danger" :disabled="busy" @click="act('cancel','确定取消这次预约吗？')">取消预约</button></view>
      <view v-if="isAdmin && ['PENDING','RESCHEDULE_PENDING'].includes(item.status)" class="card"><view class="strong">审批预约</view><view class="field"><text class="label">审批备注（可选）</text><textarea v-model="remark" maxlength="500" placeholder="拒绝时可说明原因" /></view><view class="actions"><button class="primary" :disabled="busy" @click="approve(true)">通过</button><button class="danger" :disabled="busy" @click="approve(false)">拒绝</button></view></view>
    </view>
    <view v-else-if="loading" class="empty">正在加载…</view>
  </view>
</template>
<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { get, post } from '../../services/api'
import { requireLogin, session } from '../../services/session'
import { label, time, toast, go, confirmAction } from '../../services/format'
const id = ref(''), item = ref(null), error = ref(''), busy = ref(false), loading = ref(false),remark=ref('')
const isAdmin=computed(()=>['ADMIN','SYS_ADMIN'].includes(session.user?.role))
let timer
const beforeStart= computed(()=>item.value?.status==='EXPIRED'||(item.value?.startTime&&new Date(String(item.value.startTime).replace(' ','T')).getTime()>Date.now()))
const canChange = computed(() => item.value && beforeStart.value && ['PENDING','APPROVED','RESCHEDULE_PENDING','EXPIRED'].includes(item.value.status) && !item.value.checkInTime && !['CHECKED_IN','COMPLETED','VIOLATED'].includes(item.value.fulfillStatus))
const canCancel = computed(() => item.value && beforeStart.value && ['PENDING','APPROVED','RESCHEDULE_PENDING','EXPIRED'].includes(item.value.status))
onLoad(q => { id.value = q.id })
async function load() { if (!requireLogin() || loading.value || busy.value) return; loading.value = true; error.value = ''; try { item.value = await get('/reservations/'+id.value) } catch(e) { error.value = e.message; item.value = null } finally { loading.value = false } }
async function act(action, message) {
  if (busy.value) return
  busy.value = true
  try { if (!await confirmAction(message)) return; await post(`/reservations/${id.value}/${action}`); toast('操作成功') }
  catch(e) { error.value = e.message; return }
  finally { busy.value = false }
  await load()
}
async function approve(approved){
  if(busy.value||!await confirmAction(`确定${approved?'通过':'拒绝'}这条设备预约吗？`))return
  busy.value=true;error.value=''
  try{await post(`/reservations/${id.value}/approve`,{approved,remark:remark.value.trim()});toast(approved?'审批已通过':'已拒绝预约')}
  catch(e){error.value=e.message}finally{busy.value=false}
  await load()
}
onShow(() => { load(); clearInterval(timer); timer = setInterval(load, 30000) })
onHide(() => clearInterval(timer)); onUnload(() => clearInterval(timer))
</script>
