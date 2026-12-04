<template>
  <view class="page"><view class="title">反馈设备异常</view><view class="subtitle">详细描述问题，帮助管理员更快定位故障</view>
    <view class="card" style="margin-top:30rpx">
      <view class="field"><text class="label">故障设备</text><EquipmentPicker v-model="equipment" /></view>
      <view class="field"><text class="label">问题标题</text><input v-model="form.title" maxlength="100" placeholder="例如：设备无法正常启动" /></view>
      <view class="field"><text class="label">详细描述</text><textarea v-model="form.description" maxlength="1000" placeholder="发生时间、异常表现、已经尝试过的操作…" /></view>
      <view v-if="session.user?.status!=='DISABLED'">
        <button :disabled="busy || aiBusy || !equipment" :loading="aiBusy" @click="diagnose">AI 辅助诊断</button>
        <view v-if="aiError" class="error">{{ aiError }}，仍可直接提交报修。</view>
        <view v-if="diagnosis" class="hint">
          <view class="strong">{{ diagnosis.aiPowered ? 'AI 诊断参考' : '基础诊断参考（AI 暂不可用）' }}</view>
          <view class="paragraph">{{ diagnosis.diagnosis?.summary }}</view>
          <view v-for="(cause,index) in diagnosis.diagnosis?.causes || []" :key="index" class="paragraph">{{ cause.name }}：{{ cause.detail }}</view>
          <view v-for="(step,index) in diagnosis.diagnosis?.steps || []" :key="index" class="paragraph">{{ step }}</view>
          <view>{{ diagnosis.diagnosis?.warning || '仅供排查参考，请勿自行拆卸设备，必要时联系管理员。' }}</view>
          <button class="small" :disabled="busy" @click="applyDiagnosis">把诊断参考加入描述</button>
        </view>
      </view>
      <view class="field"><text class="label">紧急程度</text><picker :range="priorities" range-key="name" :value="priority" @change="priority=Number($event.detail.value)"><view class="picker">{{ priorities[priority].name }} ⌄</view></picker></view>
      <view v-if="error" class="error">{{ error }}</view><button v-if="!equipment && equipmentId" class="small" @click="load">重新加载设备</button>
      <button class="primary" :loading="busy" :disabled="busy || !equipment" @click="submit">提交报修</button>
    </view>
    <view class="hint">发现异常后请停止使用设备，避免自行拆卸。提交报修会将设备标记为故障。</view>
  </view>
</template>
<script setup>
import { reactive, ref, watch, onBeforeUnmount } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { get, post, request } from '../../services/api'
import { requireLogin, session } from '../../services/session'
import { toast } from '../../services/format'
import EquipmentPicker from '../../components/EquipmentPicker.vue'
const equipmentId = ref(''), equipment = ref(null), busy = ref(false), error = ref(''), priority = ref(1)
const priorities = [{name:'高 · 影响实验或存在安全风险',value:'HIGH'},{name:'中 · 影响正常使用',value:'MEDIUM'},{name:'低 · 一般问题',value:'LOW'}]
const form = reactive({ title: '', description: '' })
const aiBusy=ref(false),aiError=ref(''),diagnosis=ref(null)
let aiVersion=0,disposed=false
watch(()=>[equipment.value?.id,form.title,form.description],()=>{aiVersion++;diagnosis.value=null;aiError.value=''})
onBeforeUnmount(()=>{disposed=true;aiVersion++})
async function diagnose(){
  if(aiBusy.value||busy.value||!equipment.value)return
  const description=[form.title.trim(),form.description.trim()].filter(Boolean).join('；')
  if(!description){aiError.value='请先描述故障现象';return}
  const version=++aiVersion;aiBusy.value=true;aiError.value='';diagnosis.value=null
  try{const data=await request('/repairs/ai/diagnose',{method:'POST',timeout:60000,data:{equipmentId:equipment.value.id,description}});if(!disposed&&version===aiVersion)diagnosis.value=data}
  catch(e){if(!disposed&&version===aiVersion)aiError.value=e.message}finally{aiBusy.value=false}
}
function applyDiagnosis(){
  if(!diagnosis.value)return
  const d=diagnosis.value.diagnosis||{}
  const causes=(d.causes||[]).map(c=>c.name).join('、')
  const extra=`\n【${diagnosis.value.aiPowered?'AI':'基础'}诊断参考】${d.summary||''}${causes?'；可能原因：'+causes:''}`
  if(form.description.length+extra.length>1000){aiError.value='描述长度已接近上限，请精简后再追加';return}
  form.description+=extra
  toast('诊断参考已加入描述')
}
onLoad(q => { equipmentId.value = q.equipmentId || ''; if (requireLogin() && equipmentId.value) load() })
async function load() { try { equipment.value = await get('/equipment/'+equipmentId.value); error.value = '' } catch(e) { error.value = e.message } }
async function submit() {
  if (busy.value || !equipment.value) return
  if (!form.title.trim() || !form.description.trim()) { error.value = '请填写问题标题和详细描述'; return }
  busy.value = true; error.value = ''
  try {
    const r = await post('/repairs', { equipmentId: equipment.value.id, title: form.title.trim(), description: form.description.trim(), priority: priorities[priority.value].value })
    uni.redirectTo({ url: '/pages/repairs/detail?id='+r.id }); toast('报修已提交')
  } catch(e) { error.value = e.message } finally { busy.value = false }
}
</script>
