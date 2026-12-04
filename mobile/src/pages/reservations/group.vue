<template>
  <view class="page">
    <view class="row"><text class="title">本次预约</text><button class="small" :disabled="busy || loading" @click="load">刷新状态</button></view>
    <view v-if="error" class="error">{{ error }}</view>
    <view v-if="members.length">
      <view class="hero"><view class="strong">{{ members[0].batchTitle || '设备预约' }}</view><view>{{ members.length }} 台设备 · {{ signedCount }} 台已签到或已完成</view></view>
      <view v-if="members.length>1" class="card"><view class="strong">统一改签</view><view class="hint">{{ canReschedule ? '一次选择新时段，为本次预约的全部设备提交改签申请。' : '只有全部设备均未开始使用、未取消且时段尚未开始时，才能统一改签；已过期的待审批预约可重新选时间。' }}</view><button class="primary" :disabled="busy || loading || !canReschedule" @click="go('/pages/reservations/form?id='+id+'&group=1')">改签本次预约</button></view>
      <view class="card">
        <view class="strong">统一签到</view>
        <view class="hint">{{ blocked || (pending.length ? '确认到达实验室后，一次完成下面所有待签到设备的签到。' : '当前没有需要签到的设备。') }}</view>
        <button class="primary" :loading="busy" :disabled="busy || loading || !pending.length || !!blocked" @click="checkIn">一键签到本次预约</button>
        <view class="muted" style="margin-top:16rpx">已取消、已拒绝、已过期的记录不参加签到。已签到设备不会重复计时；其余设备必须全部满足签到条件。</view>
      </view>
      <view v-for="item in members" :key="item.id" class="card">
        <view class="row"><text class="strong grow">{{ item.equipmentName }}</text><text class="tag">{{ label(item.status) }}</text></view>
        <view class="details">{{ time(item.startTime) }}<view class="muted">至 {{ time(item.endTime) }}</view></view>
        <view class="paragraph">{{ label(item.fulfillStatus || 'NOT_STARTED') }}<view v-if="item.checkInTime" class="muted">签到：{{ time(item.checkInTime) }}</view><view v-if="item.checkInHint" class="muted">{{ item.checkInHint }}</view></view>
        <button class="small" :disabled="busy" @click="go('/pages/reservations/detail?id='+item.id)">设备详情 / 办理</button>
      </view>
    </view>
    <view v-else-if="loading" class="empty">正在加载…</view>
  </view>
</template>
<script setup>
import { ref, computed } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { get, post } from '../../services/api'
import { requireLogin } from '../../services/session'
import { label, time, go, toast, confirmAction } from '../../services/format'
const id=ref(''),members=ref([]),loading=ref(false),busy=ref(false),error=ref('')
let timer,disposed=false
const signedCount=computed(()=>members.value.filter(r=>r.checkInTime || r.fulfillStatus==='COMPLETED').length)
const pending=computed(()=>members.value.filter(r=>!['CANCELLED','REJECTED','EXPIRED'].includes(r.status)&&!r.checkInTime&&r.fulfillStatus!=='COMPLETED'))
const canReschedule=computed(()=>members.value.length>1&&members.value.every(r=>
  !['CANCELLED','REJECTED'].includes(r.status)&&!r.checkInTime&&(!r.fulfillStatus||r.fulfillStatus==='NOT_STARTED')&&
  (r.status==='EXPIRED'||new Date(String(r.startTime).replace(' ','T')).getTime()>Date.now())))
const blocked=computed(()=>{
  for(const r of pending.value){
    if(r.status!=='APPROVED')return `${r.equipmentName} 尚未通过审批，暂时不能统一签到。`
    if(!r.canCheckIn)return `${r.equipmentName} 当前不能签到，请查看设备状态。`
    if(r.checkInHint)return `${r.equipmentName}：${r.checkInHint}`
  }
  return ''
})
onLoad(q=>{id.value=q.id})
async function load(){
  if(!requireLogin()||loading.value||busy.value)return
  loading.value=true;error.value=''
  try{const data=await get(`/reservations/${id.value}/group`);if(!disposed)members.value=data}
  catch(e){if(!disposed){members.value=[];error.value=e.message}}finally{loading.value=false}
}
async function checkIn(){
  if(busy.value||blocked.value||!pending.value.length)return
  busy.value=true;error.value=''
  try{if(!await confirmAction(`确认已到达实验室，为本次预约的 ${pending.value.length} 台设备统一签到？`))return;const data=await post(`/reservations/${id.value}/group/check-in`);if(!disposed){members.value=data;toast('本次预约签到完成')}}
  catch(e){if(!disposed)error.value=e.message}finally{busy.value=false}
}
onShow(()=>{load();clearInterval(timer);timer=setInterval(load,30000)})
onHide(()=>clearInterval(timer));onUnload(()=>{disposed=true;clearInterval(timer)})
</script>
