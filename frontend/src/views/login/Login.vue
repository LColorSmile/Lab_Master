<template>
  <div class="login-page">
    <div class="login-box">
      <div class="login-header">
        <img src="/favicon.svg" class="logo" alt="" />
        <h1>实验室器材管理系统</h1>
        <p>AI 驱动的智能化预约与报修平台</p>
      </div>

      <el-tabs v-model="mode" class="auth-tabs" stretch>
        <!-- ============ 登录 ============ -->
        <el-tab-pane label="登录" name="login">
          <el-form
            ref="loginFormRef"
            :model="loginForm"
            :rules="loginRules"
            class="auth-form"
            @keyup.enter="handleLogin"
          >
            <el-form-item prop="username">
              <el-input
                v-model="loginForm.username"
                placeholder="请输入用户名 / 手机号"
                size="large"
                :prefix-icon="User"
              />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="loginForm.password"
                type="password"
                placeholder="请输入密码"
                size="large"
                :prefix-icon="Lock"
                show-password
              />
            </el-form-item>
            <el-form-item>
              <div class="form-options">
                <el-checkbox v-model="remember">记住密码</el-checkbox>
                <a href="#" class="forgot" @click.prevent="router.push('/forgot-password')">忘记密码？</a>
              </div>
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                size="large"
                class="auth-btn"
                :loading="loginLoading"
                @click="handleLogin"
              >登 录</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>

        <!-- ============ 注册 ============ -->
        <el-tab-pane label="注册" name="register">
          <el-form
            ref="registerFormRef"
            :model="registerForm"
            :rules="registerRules"
            class="auth-form"
            @keyup.enter="handleRegister"
          >
            <el-form-item prop="phone">
              <el-input
                v-model="registerForm.phone"
                placeholder="请输入手机号"
                size="large"
                :prefix-icon="Iphone"
                maxlength="11"
              />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="registerForm.password"
                type="password"
                placeholder="请设置密码（至少 8 位，含数字/字母/符号）"
                size="large"
                :prefix-icon="Lock"
                show-password
              />
            </el-form-item>
            <el-form-item prop="confirmPassword">
              <el-input
                v-model="registerForm.confirmPassword"
                type="password"
                placeholder="请再次输入密码"
                size="large"
                :prefix-icon="Lock"
                show-password
              />
            </el-form-item>
            <el-form-item prop="nickname">
              <el-input
                v-model="registerForm.nickname"
                placeholder="昵称（必填，2~20 个字符，用于找回密码）"
                size="large"
                :prefix-icon="User"
              />
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                size="large"
                class="auth-btn"
                :loading="registerLoading"
                @click="handleRegister"
              >注 册</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="login-tip">
        <el-alert v-if="mode === 'login'" type="info" :closable="false" show-icon>
          <template #title>
            可用账号：admin / manager / teacher / zhangsan &nbsp;&nbsp; 密码统一：123456
          </template>
        </el-alert>
        <el-alert v-else type="success" :closable="false" show-icon>
          <template #title>注册后默认为学生角色，可使用手机号作为登录账号</template>
        </el-alert>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Iphone } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { register as registerApi } from '@/api/auth'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const mode = ref('login')
const loginFormRef = ref(null)
const registerFormRef = ref(null)
const loginLoading = ref(false)
const registerLoading = ref(false)
const remember = ref(false)

// tab 切换时清空表单，避免输入残留
watch(mode, (val) => {
  if (val === 'login' && loginFormRef.value) loginFormRef.value.resetFields()
  if (val === 'register' && registerFormRef.value) registerFormRef.value.resetFields()
})

// ============ 登录表单 ============
const loginForm = reactive({
  username: '',
  password: ''
})

const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

// ============ 注册表单 ============
const PASSWORD_RE = /^(?=.*\d)(?=.*[a-zA-Z])(?=.*[^a-zA-Z0-9]).{8,}$/
const PHONE_RE = /^1[3-9]\d{9}$/

const registerForm = reactive({
  phone: '',
  password: '',
  confirmPassword: '',
  nickname: ''
})

const registerRules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: PHONE_RE, message: '手机号格式不正确', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请设置密码', trigger: 'blur' },
    { pattern: PASSWORD_RE, message: '至少 8 位，且必须包含数字、字母和符号', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_, value, cb) => {
        if (value !== registerForm.password) cb(new Error('两次输入的密码不一致'))
        else cb()
      },
      trigger: 'blur'
    }
  ],
  nickname: [
    { required: true, message: '请设置昵称', trigger: 'blur' },
    { min: 2, max: 20, message: '昵称长度需在 2~20 个字符之间', trigger: 'blur' }
  ]
}

// ============ 登录 ============
import { findAccount } from '@/constants/accounts'
const DEV_MODE = true

async function handleLogin() {
  const valid = await loginFormRef.value.validate().catch(() => false)
  if (!valid) return

  loginLoading.value = true
  try {
    await userStore.login(loginForm)
    ElMessage.success('登录成功')
    const redirect = route.query.redirect || '/dashboard'
    router.push(redirect)
  } catch (e) {
    // 判断是后端返回的业务错误（有 response / code）还是网络连接错误
    const isNetworkError = !e?.response && !e?.code
    if (isNetworkError && DEV_MODE) {
      // 后端真的没连上，才走 mock 兜底
      console.warn('[DEV MODE] 后端未连接，使用 mock 登录')
      mockLoginStrict()
    }
    // 后端业务错误：request.js 拦截器已经弹过后端 message 了，这里不重复弹
  } finally {
    loginLoading.value = false
  }
}

function mockLoginStrict() {
  const { username, password } = loginForm
  if (!username || !password) { ElMessage.error('请输入账号密码'); return }
  const user = findAccount(username)
  if (!user) { ElMessage.error('用户不存在，请检查账号'); return }
  if (user.password !== password) { ElMessage.error('密码错误，请重新输入'); return }
  userStore.token = 'mock-token-' + Date.now()
  userStore.userInfo = { id: user.id, username, nickname: user.nickname, role: user.role, avatar: '' }
  localStorage.setItem('token', userStore.token)
  localStorage.setItem('userInfo', JSON.stringify(userStore.userInfo))
  ElMessage.success(`登录成功 · ${roleText(user.role)}`)
  router.push(route.query.redirect || '/dashboard')
}

function roleText(r) {
  return { STUDENT: '学生', TEACHER: '教师', ADMIN: '实验室管理员', SYS_ADMIN: '系统管理员' }[r] || r
}

// ============ 注册 ============
async function handleRegister() {
  const valid = await registerFormRef.value.validate().catch(() => false)
  if (!valid) return

  registerLoading.value = true
  try {
    await registerApi({
      phone: registerForm.phone,
      password: registerForm.password,
      nickname: registerForm.nickname || undefined
    })
    ElMessage.success('注册成功！请使用手机号登录')
    mode.value = 'login'
    loginForm.username = registerForm.phone
    loginForm.password = ''
    registerFormRef.value.resetFields()
  } catch (e) {
    // axios 拦截器已经弹过错误提示了
  } finally {
    registerLoading.value = false
  }
}
</script>

<style scoped>
.login-page {
  width: 100%;
  height: 100vh;
  background-image: url('@/img/login_background.jpg');
  background-size: cover;
  background-position: center;
  background-repeat: no-repeat;
  display: flex;
  align-items: center;
  justify-content: center;
}
.login-box {
  width: 440px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  border-radius: 12px;
  padding: 40px 36px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.3);
}
.login-header {
  text-align: center;
  margin-bottom: 16px;
}
.logo {
  width: 56px;
  height: 56px;
  margin-bottom: 16px;
}
.login-header h1 {
  font-size: 22px;
  color: #303133;
  margin-bottom: 6px;
}
.login-header p {
  font-size: 13px;
  color: #909399;
}

.auth-tabs { margin-bottom: 8px; }
.auth-tabs :deep(.el-tabs__item) { font-size: 15px; }
.auth-tabs :deep(.el-tabs__item.is-active) { font-weight: 600; }

.auth-form { margin-top: 12px; }

.form-options {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.forgot-placeholder { width: 60px; }

.auth-btn {
  width: 100%;
  height: 44px;
  font-size: 16px;
  letter-spacing: 4px;
}

.login-tip { margin-top: 8px; }
</style>
