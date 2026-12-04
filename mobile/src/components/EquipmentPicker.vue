<template>
  <view>
    <button class="small" :disabled="disabled" @click="toggle">{{ multiple ? '添加预约设备' : modelValue ? modelValue.name+' · 更换' : '选择故障设备' }}</button>
    <view v-if="expanded" class="chooser">
      <view class="row"><input v-model="name" placeholder="搜索设备名称" @confirm="load(true)" /><button class="small" @click="load(true)">搜索</button></view>
      <view v-for="item in items" :key="item.id" class="choice" @click="choose(item)"><view>{{ item.name }} {{ multiple && modelValue.some(e=>e.id===item.id) ? '✓ 已选择' : '' }}</view><view class="muted">{{ item.model }} · {{ item.location }} · {{ label(item.status) }}</view></view>
      <view v-if="error" class="error">{{ error }}<button class="small ghost" @click="load(true)">重试</button></view>
      <view v-else-if="loading" class="muted">正在加载…</view><view v-else-if="!items.length" class="muted">没有找到设备</view>
      <button v-else-if="items.length<total" class="small ghost" @click="load(false)">加载更多</button>
    </view>
  </view>
</template>
<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { get } from '../services/api'
import { label, toast } from '../services/format'
const props=defineProps({ modelValue: [Object, Array], multiple: Boolean, disabled: Boolean, max: {type:Number,default:10} })
const emit = defineEmits(['update:modelValue'])
const name=ref(''), expanded=ref(false), items=ref([]), total=ref(0), loading=ref(false), error=ref('')
let page=0, generation=0
function choose(item) {
  if(props.disabled)return
  if(props.multiple){
    if(!['IDLE','WORKING'].includes(item.status)){toast('该设备当前不可预约');return}
    const selected=props.modelValue || []
    if(selected.some(e=>e.id===item.id)){emit('update:modelValue',selected.filter(e=>e.id!==item.id));return}
    if(selected.length>=props.max){toast('已达到本次可选设备上限');return}
    emit('update:modelValue',[...selected,item])
  } else { emit('update:modelValue',item); expanded.value=false }
}
function toggle() { expanded.value=!expanded.value; if (expanded.value) load(true) }
async function load(reset) {
  if (loading.value && !reset) return
  const version=++generation
  if(reset) { page=0; items.value=[]; total.value=0 }
  const next=page+1
  loading.value=true; error.value=''
  try { const data=await get('/equipment',{page:next,size:10,name:name.value.trim()}); if(version!==generation)return; items.value=reset?data.records:[...items.value,...data.records]; total.value=data.total; page=next }
  catch(e) { if(version===generation)error.value=e.message } finally { if(version===generation)loading.value=false }
}
onBeforeUnmount(()=>generation++)
</script>
<style scoped>.chooser{margin-top:20rpx;background:#f5f7fc;padding:18rpx;border-radius:16rpx}.choice{padding:20rpx 6rpx;border-bottom:1rpx solid #e2e8f2}</style>
