<template>
  <div class="login-page">
    <div class="login-box">
      <div class="login-header">
        <img src="/favicon.svg" class="logo" alt="" />
        <h1>找回密码</h1>
        <p>通过昵称（或手机号）和注册手机号验证身份后即可重置密码</p>
      </div>

      <!-- Step 1: 身份验证 -->
      <el-form
        v-if="step === 1"
        ref="verifyFormRef"
        :model="verifyForm"
        :rules="verifyRules"
        class="auth-form"
        @keyup.enter="handleVerify"
      >
        <el-form-item prop="username">
          <el-input
            v-model="verifyForm.username"
            placeholder="请输入昵称（或手机号）"
            size="large"
            :prefix-icon="User"
          />
        </el-form-item>
        <el-form-item prop="phone">
          <el-input
            v-model="verifyForm.phone"
            placeholder="请输入注册时的手机号"
            size="large"
            :prefix-icon="Iphone"
            maxlength="11"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            size="large"
            class="auth-btn"
            :loading="verifying"
            @click="handleVerify"
          >下一步</el-button>
        </el-form-item>
        <div class="back-link">
          <router-link to="/login">← 返回登录</router-link>
        </div>
      </el-form>

      <!-- Step 2: 重置密码 -->
      <el-form
        v-else
        ref="resetFormRef"
        :model="resetForm"
        :rules="resetRules"
        class="auth-form"
        @keyup.enter="handleReset"
      >
        <el-alert
          type="success"
          :closable="false"
          show-icon
          class="step-tip"
        >
          <template #title>身份验证通过，请设置新密码</template>
        </el-alert>
        <el-form-item prop="newPassword" style="margin-top:16px">
          <el-input
            v-model="resetForm.newPassword"
            type="password"
            placeholder="新密码（至少 8 位，含数字/字母/符号）"
            size="large"
            :prefix-icon="Lock"
            show-password
          />
        </el-form-item>
        <el-form-item prop="confirmPassword">
          <el-input
            v-model="resetForm.confirmPassword"
            type="password"
            placeholder="再次输入新密码"
            size="large"
            :prefix-icon="Lock"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            size="large"
            class="auth-btn"
            :loading="resetting"
            @click="handleReset"
          >确认重置</el-button>
        </el-form-item>
        <div class="back-link">
          <router-link to="/login">← 返回登录</router-link>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, Iphone, User } from '@element-plus/icons-vue'
import { verifyAndReset } from '@/api/auth'

const router = useRouter()

const step = ref(1) // 1=验证, 2=重置密码
const verifyFormRef = ref(null)
const resetFormRef = ref(null)
const verifying = ref(false)
const resetting = ref(false)

// ============ Step 1 验证（昵称/用户名 + 手机号） ============
const PHONE_RE = /^1[3-9]\d{9}$/

const verifyForm = reactive({
  username: '',
  phone: ''
})

const verifyRules = {
  username: [{ required: true, message: '请输入昵称或手机号', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: PHONE_RE, message: '手机号格式不正确', trigger: 'blur' }
  ]
}

// ============ Step 2 重置密码 ============
const PASSWORD_RE = /^(?=.*\d)(?=.*[a-zA-Z])(?=.*[^a-zA-Z0-9]).{8,}$/

const resetForm = reactive({
  newPassword: '',
  confirmPassword: ''
})

const resetRules = {
  newPassword: [
    { required: true, message: '请设置新密码', trigger: 'blur' },
    { pattern: PASSWORD_RE, message: '至少 8 位，且必须包含数字、字母和符号', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_, value, cb) => {
        if (value !== resetForm.newPassword) cb(new Error('两次输入的密码不一致'))
        else cb()
      },
      trigger: 'blur'
    }
  ]
}

async function handleVerify() {
  const valid = await verifyFormRef.value.validate().catch(() => false)
  if (!valid) return

  verifying.value = true
  try {
    await verifyAndReset({ username: verifyForm.username, phone: verifyForm.phone })
    step.value = 2
    ElMessage.success('身份验证通过')
  } catch (e) {
    // axios 拦截器已经弹过错误了
  } finally {
    verifying.value = false
  }
}

async function handleReset() {
  const valid = await resetFormRef.value.validate().catch(() => false)
  if (!valid) return

  resetting.value = true
  try {
    await verifyAndReset({
      username: verifyForm.username,
      phone: verifyForm.phone,
      newPassword: resetForm.newPassword
    })
    ElMessage.success('密码重置成功，请使用新密码登录')
    router.push('/login')
  } catch (e) {
    // axios 拦截器已经弹过错误了
  } finally {
    resetting.value = false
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
  margin-bottom: 20px;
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

.auth-form { margin-top: 0; }

.auth-btn {
  width: 100%;
  height: 44px;
  font-size: 16px;
  letter-spacing: 2px;
}

.back-link {
  text-align: center;
  margin-top: 4px;
}
.back-link a {
  font-size: 13px;
  color: #606266;
  text-decoration: none;
}
.back-link a:hover {
  color: #409eff;
}

.step-tip { margin-bottom: 4px; }
</style>
