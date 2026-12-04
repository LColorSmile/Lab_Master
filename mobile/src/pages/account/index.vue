<template>
  <view class="page">
    <view class="title">{{ isRegister ? '加入实验室' : '找回密码' }}</view>
    <view class="subtitle">{{ isRegister ? '注册后即可使用网页与移动端' : '通过账号和绑定手机号验证身份' }}</view>
    <view class="card" style="margin-top:30rpx">
      <view v-if="!isRegister" class="field"><text class="label">账号</text><input v-model="form.username" placeholder="请输入账号" maxlength="64" /></view>
      <view class="field"><text class="label">{{ isRegister ? '手机号（作为登录账号）' : '绑定手机号' }}</text><input v-model="form.phone" type="number" maxlength="11" placeholder="请输入手机号" /></view>
      <view v-if="isRegister" class="field"><text class="label">昵称</text><input v-model="form.nickname" maxlength="20" placeholder="2～20 个字符" /></view>
      <view class="field"><text class="label">{{ isRegister ? '密码' : '新密码' }}</text><input v-model="form.password" password maxlength="64" placeholder="8～64 位密码" /></view>
      <view class="field"><text class="label">再次输入密码</text><input v-model="repeat" password maxlength="64" placeholder="请再次输入" /></view>
      <view v-if="error" class="error">{{ error }}</view>
      <button class="primary" :loading="busy" :disabled="busy" @click="submit">{{ isRegister ? '注册' : '验证并重置密码' }}</button>
    </view>
  </view>
</template>
<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '../../services/api'
import { toast } from '../../services/format'
const mode = ref('register'), isRegister = computed(() => mode.value === 'register')
const form = reactive({ username: '', phone: '', nickname: '', password: '' }), repeat = ref(''), busy = ref(false), error = ref('')
onLoad(q => { mode.value = q.mode || 'register' })
async function submit() {
  if (busy.value) return
  error.value = ''
  if (!/^1[3-9]\d{9}$/.test(form.phone)) { error.value = '请输入正确的手机号'; return }
  if (isRegister.value ? form.nickname.trim().length < 2 : !form.username.trim()) { error.value = isRegister.value ? '昵称至少 2 个字符' : '请输入账号'; return }
  if (form.password.length < 8 || form.password.length > 64) { error.value = '密码长度为 8～64 位'; return }
  if (form.password !== repeat.value) { error.value = '两次密码不一致'; return }
  busy.value = true
  try {
    await request(isRegister.value ? '/auth/register' : '/auth/forgot-password', { method: 'POST', public: true,
      data: isRegister.value ? { phone: form.phone, nickname: form.nickname.trim(), password: form.password } : { username: form.username.trim(), phone: form.phone, newPassword: form.password } })
    uni.reLaunch({ url: '/pages/login/index' }); toast(isRegister.value ? '注册成功，请登录' : '密码已重置，请登录')
    form.password = ''; repeat.value = ''
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
</script>
