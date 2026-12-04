<template>
  <view class="page"><view class="title">{{ groupMode ? '调整本次预约时间' : reservationId ? '调整预约时间' : '预约设备' }}</view><view class="subtitle">{{ groupMode ? `${groupMembers.length} 台设备将一起改签` : reservationId ? equipment?.name : '选择一台或多台设备，共用本次预约时段' }}</view>
    <view v-if="loadError" class="error">{{ loadError }}<button class="ghost small" @click="load">重新加载</button></view>
    <view v-if="rules" class="hint">最多提前 {{ rules.maxDaysInAdvance }} 天预约，单次最长 {{ rules.maxDurationHours }} 小时。取消请提前 {{ rules.minCancelHours }} 小时。</view>
    <view v-if="groupMode" class="card"><view class="strong">本次改签的设备</view><view v-for="item in groupMembers" :key="item.id" class="muted">{{ item.equipmentName }}</view><view class="hint">任一设备不满足条件，整批都不会改签。提交后全部重新等待审批。</view></view>
    <view v-if="!reservationId" class="card">
      <view class="strong">已选设备 {{ selected.length }} 台</view>
      <view v-for="item in selected" :key="item.id" class="row" style="margin:20rpx 0"><view class="grow">{{ item.name }}<view class="muted">{{ item.model }} · {{ item.location }}</view></view><button class="small ghost" :disabled="busy" @click="selected=selected.filter(e=>e.id!==item.id)">移除</button></view>
      <EquipmentPicker v-model="selected" multiple :max="maxDevices" :disabled="busy || !rules" />
      <view class="muted">{{ rules?.enableBatch===0 ? '管理员已关闭多设备预约，当前只能选择一台。' : '多台设备整批提交，每台各占一次每日预约额度。' }}</view>
    </view>
    <AiEquipment v-if="!reservationId && session.user?.status!=='DISABLED'" :selected="selected" :disabled="busy || !rules" :max="maxDevices" @add="addEquipment" />
    <view class="card" style="margin-top:24rpx">
      <view class="field"><text class="label">开始日期与时间</text><view class="row"><picker class="grow" mode="date" :value="form.startDate" :start="today" @change="form.startDate=$event.detail.value"><view class="picker">{{ form.startDate }}</view></picker><picker mode="time" :value="form.startTime" @change="form.startTime=$event.detail.value"><view class="picker">{{ form.startTime }}</view></picker></view></view>
      <view class="field"><text class="label">结束日期与时间</text><view class="row"><picker class="grow" mode="date" :value="form.endDate" :start="form.startDate" @change="form.endDate=$event.detail.value"><view class="picker">{{ form.endDate }}</view></picker><picker mode="time" :value="form.endTime" @change="form.endTime=$event.detail.value"><view class="picker">{{ form.endTime }}</view></picker></view></view>
      <view class="field"><text class="label">{{ reservationId ? '改签原因' : '使用用途' }}</text><textarea v-model="form.purpose" maxlength="500" :placeholder="reservationId ? '说明调整时间的原因' : '描述实验或课程用途'" /></view>
      <view v-if="error" class="error">{{ error }}</view>
      <button class="primary" :disabled="busy || !rules || (reservationId ? !equipment : !selected.length)" :loading="busy" @click="submit">{{ reservationId ? '提交改签' : '提交预约' }}</button>
    </view>
    <view class="muted">提交时会校验设备可用性、时间冲突和预约限制。</view>
  </view>
</template>
<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { get, post } from '../../services/api'
import { requireLogin, session } from '../../services/session'
import { date, validatePeriod, toast, tab } from '../../services/format'
import EquipmentPicker from '../../components/EquipmentPicker.vue'
import AiEquipment from '../../components/AiEquipment.vue'
const today = date(), tomorrow = date(new Date(Date.now()+86400000))
const form = reactive({ startDate: tomorrow, startTime: '09:00', endDate: tomorrow, endTime: '10:00', purpose: '' })
const equipment = ref(null), equipmentId = ref(''), reservationId = ref(''), rules = ref(null), busy = ref(false), error = ref(''), loadError = ref(''), groupMode=ref(false),groupMembers=ref([])
const selected=ref([])
const maxDevices=computed(()=>rules.value?.enableBatch===0 ? 1 : rules.value?.maxBatchItems>0 ? rules.value.maxBatchItems : 100)
function addEquipment(item){if(busy.value || selected.value.length>=maxDevices.value || selected.value.some(e=>e.id===item.id))return;selected.value=[...selected.value,item]}
onLoad(q => { equipmentId.value = q.equipmentId; reservationId.value = q.id || ''; groupMode.value=q.group==='1'; load() })
async function load() {
  if (!requireLogin()) return
  loadError.value = ''; equipment.value = null
  try {
    if (reservationId.value) {
      const r = await get('/reservations/'+reservationId.value)
      equipmentId.value = r.equipmentId
      if(groupMode.value){groupMembers.value=await get(`/reservations/${reservationId.value}/group`);if(groupMembers.value.length<2)throw new Error('本次预约不是多设备预约')}
    }
    const result = await Promise.all([equipmentId.value ? get('/equipment/'+equipmentId.value) : Promise.resolve(null), get('/reservation-rules')])
    equipment.value = result[0]; rules.value = result[1]
    if(equipment.value && !reservationId.value && !selected.value.length)selected.value=[equipment.value]
  } catch(e) { loadError.value = e.message }
}
async function submit() {
  if (busy.value || !rules.value || (reservationId.value ? !equipment.value : !selected.value.length)) return
  error.value = validatePeriod(form.startDate, form.startTime, form.endDate, form.endTime)
  if (!error.value && !form.purpose.trim()) error.value = reservationId.value ? '请填写改签原因' : '请填写使用用途'
  if(!reservationId.value && selected.value.length>1){
    if(rules.value.enableBatch===0)error.value='系统已关闭多设备预约'
    else if(selected.value.length<(rules.value.minBatchItems || 2))error.value=`多设备预约至少选择 ${rules.value.minBatchItems} 台，也可只预约一台`
    else if(selected.value.length>maxDevices.value)error.value=`本次最多选择 ${maxDevices.value} 台`
  }
  if (error.value) return
  busy.value = true
  const start = `${form.startDate} ${form.startTime}:00`, end = `${form.endDate} ${form.endTime}:00`
  try {
    const chosen=reservationId.value ? [equipment.value] : [...selected.value]
    const purpose=form.purpose.trim()
    for(const item of groupMode.value ? [] : chosen){
      const params={equipmentId:item.id,start,end}
      if(reservationId.value)params.excludeId=reservationId.value
      const conflict=await get('/reservations/check-conflict',params)
      if(conflict.conflict)throw new Error(`${item.name} 在该时段已被预约，请调整时间`)
    }
    if(!reservationId.value && chosen.length>1){
      const results=await post('/reservations/batch',{batchTitle:purpose.slice(0,100),reservations:chosen.map(item=>({equipmentId:item.id,startTime:start,endTime:end,purpose}))})
      tab('reservations');toast(results.every(r=>r.status==='APPROVED')?'全部预约已通过':'预约已提交，请查看各设备审批状态');return
    }
    const result = reservationId.value
      ? await post(`/reservations/${reservationId.value}/${groupMode.value?'group/':''}reschedule`, { newStartTime: start, newEndTime: end, reason: form.purpose.trim() })
      : await post('/reservations', { equipmentId: chosen[0].id, startTime: start, endTime: end, purpose })
    uni.redirectTo({ url: groupMode.value ? '/pages/reservations/group?id='+reservationId.value : '/pages/reservations/detail?id='+(reservationId.value || result.id) })
    toast(groupMode.value?'本次预约已统一提交改签，等待审批':result.status === 'APPROVED' ? '预约已通过' : '已提交，等待审批')
  } catch(e) { error.value = e.message } finally { busy.value = false }
}
</script>
