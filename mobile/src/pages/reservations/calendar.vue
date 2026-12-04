<template>
  <view class="page">
    <view class="title">预约日历</view><view class="subtitle">查看设备占用，安排合适的预约时段</view>
    <view class="row" style="margin:24rpx 0"><button class="small" @click="move(-1)">上个月</button><text class="strong">{{ month }}</text><button class="small" @click="move(1)">下个月</button></view>
    <view class="card"><view class="field"><text class="label">筛选设备</text><view class="row"><view class="grow">{{ equipment?.name || '全部设备' }}</view><button v-if="equipment" class="small" @click="equipment=null">清除</button></view><EquipmentPicker v-model="equipment" /></view><button class="small" :disabled="loading" @click="load">刷新日历</button></view>
    <view v-if="error" class="error">{{ error }}</view>
    <view v-if="loading" class="empty">正在加载…</view>
    <view v-else-if="!items.length" class="card">本月没有预约占用记录。</view>
    <view v-else><view class="muted">本月共 {{ items.length }} 条占用记录；其他用户的详情已隐藏。</view><view v-for="(item,index) in items" :key="item.id || index" class="card" @click="open(item)"><view class="row"><text class="strong grow">{{ item.equipmentName || '设备 #'+item.equipmentId }}</text><text class="tag">{{ label(item.status) }}</text></view><view class="details">{{ time(item.startTime) }} 至 {{ time(item.endTime) }}</view><view class="muted">{{ item.userName || '其他用户' }} · {{ item.id ? '查看预约 ›' : '时段已占用' }}</view></view></view>
  </view>
</template>
<script setup>
import { ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import EquipmentPicker from '../../components/EquipmentPicker.vue'
import { get } from '../../services/api'
import { requireLogin } from '../../services/session'
import { date, label, time, go } from '../../services/format'
const month=ref(date().slice(0,7)),equipment=ref(null),items=ref([]),loading=ref(false),error=ref('')
let version=0
function move(offset){const [year,m]=month.value.split('-').map(Number);const d=new Date(year,m-1+offset,1);month.value=date(d).slice(0,7)}
function open(item){if(item.id)go('/pages/reservations/detail?id='+item.id)}
async function load(){
  if(!requireLogin())return
  const current=++version;loading.value=true;error.value=''
  const [year,m]=month.value.split('-').map(Number)
  const start=`${month.value}-01 00:00:00`
  const end=`${date(new Date(year,m,0))} 23:59:59`
  try{const result=await get('/reservations/calendar',{start,end,...(equipment.value?{equipmentId:equipment.value.id}:{})});if(current===version)items.value=result}
  catch(e){if(current===version){items.value=[];error.value=e.message}}
  finally{if(current===version)loading.value=false}
}
watch([month,()=>equipment.value?.id],load)
onShow(load)
</script>
