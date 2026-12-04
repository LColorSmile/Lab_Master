<template>
  <div class="profile page-container">
    <div class="page-header"><h2>个人中心</h2><el-button type="primary" @click="$router.push('/profile/learning')">学习解除限制</el-button></div>
    <el-row :gutter="16">
      <!-- 左侧：头像卡片 -->
      <el-col :xs="24" :md="8">
        <div class="stat-card profile-card">
          <el-avatar :size="90" :src="userStore.userInfo?.avatar">
            {{ userStore.userInfo?.nickname?.[0] || userStore.userInfo?.username?.[0] || 'U' }}
          </el-avatar>
          <h3>{{ userStore.userInfo?.nickname || userStore.userInfo?.username || '用户' }}</h3>
          <el-tag :type="roleTag" size="large">{{ roleText }}</el-tag>
        </div>
      </el-col>

      <!-- 右侧：基本信息 -->
      <el-col :xs="24" :md="16">
        <div class="stat-card">
          <div class="section-header">
            <h3 class="section-title">基本信息</h3>
            <el-button type="primary" :icon="Edit" @click="openEditDialog">编辑资料</el-button>
          </div>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="用户名">{{ userStore.userInfo?.username || '-' }}</el-descriptions-item>
            <el-descriptions-item label="邮箱">
              <span v-if="userStore.userInfo?.email">{{ userStore.userInfo.email }}</span>
              <span v-else class="muted">未设置</span>
            </el-descriptions-item>
            <el-descriptions-item label="手机号">{{ userStore.userInfo?.phone || '-' }}</el-descriptions-item>
            <el-descriptions-item label="角色">{{ roleText }}</el-descriptions-item>
            <el-descriptions-item label="注册时间">{{ userStore.userInfo?.createTime || '-' }}</el-descriptions-item>
          </el-descriptions>
        </div>
      </el-col>
    </el-row>

    <!-- 编辑资料对话框 -->
    <el-dialog v-model="editVisible" title="编辑个人资料" width="480px" :close-on-click-modal="false">
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="80px">
        <el-form-item label="昵称" prop="nickname">
          <el-input
            v-model="editForm.nickname"
            placeholder="请输入昵称"
            maxlength="30"
            show-word-limit
            clearable
          />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input
            v-model="editForm.email"
            placeholder="请输入邮箱地址"
            clearable
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { Edit } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { updateProfile } from '@/api/auth'

const userStore = useUserStore()

// 编辑对话框
const editVisible = ref(false)
const editFormRef = ref(null)
const saving = ref(false)

const editForm = reactive({
  nickname: '',
  email: ''
})

const emailValidator = (rule, value, callback) => {
  if (!value || !value.trim()) {
    callback() // 允许为空
  } else if (!/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(value.trim())) {
    callback(new Error('邮箱格式不正确'))
  } else {
    callback()
  }
}

const editRules = {
  nickname: [{ max: 30, message: '昵称不能超过 30 个字符', trigger: 'blur' }],
  email: [{ validator: emailValidator, trigger: 'blur' }]
}

function openEditDialog() {
  editForm.nickname = userStore.userInfo?.nickname || ''
  editForm.email = userStore.userInfo?.email || ''
  editVisible.value = true
}

async function handleSave() {
  if (!editFormRef.value) return
  await editFormRef.value.validate(async (valid) => {
    if (!valid) return
    saving.value = true
    try {
      const res = await updateProfile({
        nickname: editForm.nickname || null,
        email: editForm.email?.trim() || null
      })
      // 更新本地 userStore
      const updated = res.data || res
      userStore.userInfo = { ...userStore.userInfo, ...updated }
      localStorage.setItem('userInfo', JSON.stringify(userStore.userInfo))

      // 同步更新 token 中的昵称显示（如果用到的话）
      // 刷新工作台等页面的昵称显示
      window.dispatchEvent(new CustomEvent('user-profile-updated'))

      ElMessage.success('资料更新成功')
      editVisible.value = false
    } catch (e) {
      // request.js 拦截器已统一弹错误提示
    } finally {
      saving.value = false
    }
  })
}

// 角色展示
const roleTag = computed(() => {
  const map = { SYS_ADMIN: 'danger', ADMIN: 'warning', TEACHER: 'success', STUDENT: 'primary' }
  return map[userStore.userInfo?.role] || 'info'
})
const roleText = computed(() => {
  const map = { SYS_ADMIN: '系统管理员', ADMIN: '实验室管理员', TEACHER: '教师', STUDENT: '学生' }
  return map[userStore.userInfo?.role] || '未知角色'
})
</script>

<style scoped>
.profile {
  padding: 20px;
}
.profile-card {
  text-align: center;
  padding: 40px 20px;
}
.profile-card h3 {
  margin: 16px 0 8px;
  font-size: 18px;
}
.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.section-title {
  font-size: 16px;
  margin: 0;
  padding-bottom: 10px;
  border-bottom: 1px solid #ebeef5;
}
.section-header .section-title {
  flex: 1;
}
.muted {
  color: #c0c4cc;
}
</style>
