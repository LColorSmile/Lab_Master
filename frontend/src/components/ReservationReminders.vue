<template>
  <el-popover placement="bottom-end" :width="300" trigger="click">
    <template #reference><el-button text aria-label="预约提醒"><el-badge :value="items.length" :hidden="!items.length">预约提醒</el-badge></el-button></template>
    <div class="reminder-list"><h3>即将开始的预约</h3><p v-if="error">{{ error }} <el-button link @click="poll">重试</el-button></p><p v-else-if="!items.length">未来 15 分钟内暂无待签到预约</p>
      <div v-for="item in items" :key="`${item.id}-${item.start_time}`" class="reminder-item"><strong>{{ item.equipment_name }}</strong><p>{{ format(item.start_time) }} · {{ item.location || '地点未设置' }}</p><p>约 {{ item.minutes_left }} 分钟后开始</p><el-button link type="primary" @click="view">查看预约</el-button></div>
      <small>系统打开时每分钟检查；以最新预约状态为准。</small>
    </div>
  </el-popover>
</template>
<script setup>
import { ref, watch, onMounted, onBeforeUnmount, h } from 'vue'
import { ElNotification } from 'element-plus'
import 'element-plus/es/components/notification/style/css'
import { useRouter } from 'vue-router'
import request from '@/utils/request'
const props=defineProps({blocked:Boolean})
const router=useRouter(),items=ref([]),error=ref('')
let timer,busy=false,disposed=false
const notifications=new Map()
const format=v=>String(v).replace('T',' ').slice(0,16)
const key=item=>`${item.id}-${item.start_time}`
const minutesLeft=(start,now)=>Math.max(1,Math.ceil((new Date(String(start).replace(' ','T'))-new Date(String(now).replace(' ','T')))/60000))
function view(){router.push('/reservation/list')}
async function poll(){
  if(busy || disposed || document.hidden || !navigator.onLine) return
  busy=true
  try{
    const data=await request.get('/reservation-reminders')
    if(disposed)return
    data.items.forEach(item=>{item.minutes_left=minutesLeft(item.start_time,data.serverTime)})
    items.value=data.items;error.value=''
    const active=new Set(data.items.map(key))
    for(const [id,note] of notifications) if(!active.has(id)){note.close();notifications.delete(id)}
    if(props.blocked)return
    for(const item of data.items){
      if(item.acknowledged_at || notifications.has(key(item)) || props.blocked || disposed || document.hidden)continue
      const claim=await request.post(`/reservation-reminders/${item.id}/claim`)
      if(!claim.claimed || props.blocked || disposed || document.hidden)continue
      Object.assign(item,claim.item)
      item.minutes_left=minutesLeft(item.start_time,data.serverTime)
      const note=ElNotification({title:'预约即将开始',message:h('div',[h('p',`${item.equipment_name} · ${item.location||'地点未设置'}`),h('p',`开始时间：${format(item.start_time)}，约 ${item.minutes_left} 分钟后开始`),h('button',{type:'button',onClick:view,style:'margin-top:8px;color:#3269e8;cursor:pointer'},'查看预约')]),duration:12000,onClose:()=>notifications.delete(key(item))})
      notifications.set(key(item),note)
      await request.post(`/reservation-reminders/${item.id}/ack`,{token:claim.token})
    }
  }catch{if(!disposed)error.value='提醒暂时无法更新'}finally{busy=false}
}
watch(()=>props.blocked,value=>{if(!value)poll();else{for(const n of notifications.values())n.close();notifications.clear()}})
onMounted(()=>{poll();timer=setInterval(poll,60000);document.addEventListener('visibilitychange',poll);window.addEventListener('online',poll)})
onBeforeUnmount(()=>{disposed=true;clearInterval(timer);document.removeEventListener('visibilitychange',poll);window.removeEventListener('online',poll);for(const n of notifications.values())n.close()})
</script>
<style scoped>.reminder-list{max-height:60vh;overflow:auto}.reminder-list p{margin:10px 0;color:var(--app-muted)}.reminder-item{padding:12px 0;border-bottom:1px solid var(--app-border)}.reminder-list small{display:block;margin-top:12px;color:var(--app-muted)}</style>
