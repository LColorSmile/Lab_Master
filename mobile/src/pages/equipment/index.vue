<template>
  <view class="page">
    <view class="title">发现实验的可能</view><view class="subtitle">查找设备，安排适合你的使用时间</view>
    <button class="primary" style="margin-top:24rpx" @click="go('/pages/reservations/form')">预约设备 / AI 选设备</button>
    <view class="row" style="margin-top:28rpx"><input v-model="name" placeholder="搜索设备名称" confirm-type="search" @confirm="load(true)" /><button class="small" @click="load(true)">搜索</button></view>
    <view class="row" style="margin:20rpx 0">
      <picker class="grow" :range="categories" range-key="name" :value="categoryIndex" @change="changeCategory"><view class="picker">{{ categories[categoryIndex]?.name || '全部分类' }} ⌄</view></picker>
      <picker class="grow" :range="statuses" range-key="name" :value="statusIndex" @change="changeStatus"><view class="picker">{{ statuses[statusIndex].name }} ⌄</view></picker>
    </view>
    <view v-if="categoryError" class="hint">分类加载失败，仍可搜索设备。<text class="link" @click="loadCategories">重试</text></view>
    <view v-for="item in items" :key="item.id" class="card" @click="go('/pages/equipment/detail?id='+item.id)">
      <view class="row"><view class="strong grow">{{ item.name }}</view><text class="tag" :class="{good:item.status==='IDLE',warn:item.status==='FAULT'}">{{ label(item.status) }}</text></view>
      <view class="muted" style="margin-top:12rpx">{{ item.model || '型号未填写' }} · {{ item.categoryName || '未分类' }}</view>
      <view class="details row"><text class="muted">{{ item.location || '位置未填写' }}</text><text class="link">查看详情 ›</text></view>
    </view>
    <ListState :error="error" :loading="loading" :count="items.length" :total="total" empty="没有找到符合条件的设备" @retry="load(true)" @more="load()" />
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { get } from '../../services/api'
import { session } from '../../services/session'
import { label, go } from '../../services/format'
import { usePage } from '../../composables/usePage'
import ListState from '../../components/ListState.vue'
const name = ref(''), categories = ref([{ name: '全部分类', id: '' }]), categoryIndex = ref(0), statusIndex = ref(0), categoryError = ref(false)
const statuses = [{name:'全部状态',value:''},{name:'空闲',value:'IDLE'},{name:'使用中',value:'WORKING'},{name:'故障',value:'FAULT'},{name:'已停用',value:'DISABLED'}]
const { items, total, loading, error, load } = usePage('/equipment', () => ({ name: name.value.trim(), categoryId: categories.value[categoryIndex.value]?.id || '', status: statuses[statusIndex.value].value }))
function changeCategory(e) { categoryIndex.value = Number(e.detail.value); load(true) }
function changeStatus(e) { statusIndex.value = Number(e.detail.value); load(true) }
async function loadCategories() { if (!session.token) return; try { categories.value = [{ name: '全部分类', id: '' }, ...await get('/equipment/categories')]; categoryError.value = false } catch { categoryError.value = true } }
onShow(loadCategories)
</script>
