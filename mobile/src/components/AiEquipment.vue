<template>
  <view class="card">
    <view class="strong">AI 辅助选设备</view><view class="muted">描述实验需求，推荐结果可逐台加入预约。</view>
    <textarea v-model="requirement" :disabled="disabled" maxlength="1000" placeholder="例如：需要进行光学观察和温度测量实验" style="margin:20rpx 0" />
    <button :disabled="disabled || loading || !requirement.trim()" :loading="loading" @click="suggest">推荐设备</button>
    <view v-if="error" class="error">{{ error }}</view>
    <view v-if="result">
      <view class="hint">{{ result.aiPowered ? 'AI 推荐' : '基础规则推荐（AI 暂不可用）' }}<view>{{ result.summary }}</view></view>
      <view v-for="(item,index) in result.equipmentSuggestions || []" :key="index" class="recommendation">
        <view class="strong">{{ item.name }}</view><view class="muted">{{ item.reason }}</view>
        <button class="small" :disabled="disabled || adding || !item.id" @click="add(item)">{{ selected.some(e=>String(e.id)===String(item.id)) ? '已加入' : item.id ? '加入预约' : '暂无可用设备编号' }}</button>
      </view>
      <view v-if="!result.equipmentSuggestions?.length" class="muted">没有匹配设备，请调整描述或手动选择。</view>
    </view>
  </view>
</template>
<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'
import { get, request } from '../services/api'
import { toast } from '../services/format'
const props=defineProps({selected:{type:Array,default:()=>[]},disabled:Boolean,max:{type:Number,default:10}})
const emit=defineEmits(['add'])
const requirement=ref(''),result=ref(null),error=ref(''),loading=ref(false),adding=ref(false)
let version=0,disposed=false
watch(requirement,()=>{version++;result.value=null;error.value=''})
onBeforeUnmount(()=>{disposed=true;version++})
async function suggest(){
  if(loading.value || props.disabled || !requirement.value.trim())return
  const current=++version;loading.value=true;error.value='';result.value=null
  try{const data=await request('/reservations/ai/suggest',{method:'POST',timeout:60000,data:{requirement:requirement.value.trim()}});if(current===version&&!disposed)result.value=data}
  catch(e){if(current===version&&!disposed)error.value=e.message+'，也可以手动选择设备'}finally{loading.value=false}
}
async function add(item){
  if(adding.value||props.disabled)return
  if(props.selected.some(e=>String(e.id)===String(item.id))){toast('该设备已加入');return}
  if(props.selected.length>=props.max){toast('已达到本次可选设备上限');return}
  adding.value=true;const current=version
  try{const data=await get('/equipment/'+encodeURIComponent(item.id));if(disposed||current!==version||props.disabled)return;if(!['IDLE','WORKING'].includes(data.status))throw new Error('设备当前不可预约，请重新推荐');emit('add',data)}catch(e){if(!disposed)error.value=e.message}finally{adding.value=false}
}
</script>
<style scoped>.recommendation{padding:20rpx 0;border-bottom:1rpx solid #e4eaf5}.recommendation button{margin-top:14rpx}</style>
