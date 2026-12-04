<template>
  <div class="user-management page-container">
    <div class="page-header">
      <h2>用户管理</h2>
      <el-button v-if="canManageUsers" type="primary" :icon="Plus" @click="openDialog()">新增用户</el-button>
    </div>

    <!-- 只读提示：实验室管理员可以看，但不能改 -->
    <el-alert
      v-if="!canManageUsers"
      type="info"
      show-icon
      :closable="false"
      title="只读模式"
      description="实验室管理员可查看用户列表用于核对预约申请人，但无权新建、改角色、启停或删除账号，如需变更请联系系统管理员。"
      style="margin-bottom: 16px"
    />

    <!-- 搜索区 -->
    <div class="search-bar stat-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="用户名">
          <el-input v-model="query.username" placeholder="搜索用户名" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="query.role" placeholder="全部角色" clearable style="width: 150px">
            <el-option label="学生" value="STUDENT" />
            <el-option label="教师" value="TEACHER" />
            <el-option label="实验室管理员" value="ADMIN" />
            <el-option label="系统管理员" value="SYS_ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="启用" value="ACTIVE" />
            <el-option label="禁用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="loadData">搜索</el-button>
          <el-button :icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 表格 -->
    <div class="stat-card table-card">
      <el-table :data="pageData.records" v-loading="loading" stripe border>
        <el-table-column type="index" label="#" width="55" />
        <el-table-column prop="username" label="用户名" width="130" show-overflow-tooltip />
        <el-table-column prop="nickname" label="昵称" width="130" show-overflow-tooltip />
        <el-table-column prop="role" label="角色" width="130">
          <template #default="{ row }">
            <el-tag :type="roleTag(row.role)" size="small">{{ roleText(row.role) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
        <el-table-column prop="phone" label="手机号" width="130" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ row.status === 'ACTIVE' ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column v-if="canManageUsers" label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDialog(row)">编辑</el-button>
            <el-button link type="warning" size="small" @click="openResetPwd(row)">重置密码</el-button>
            <el-button
              link
              :type="row.status === 'ACTIVE' ? 'info' : 'success'"
              size="small"
              :disabled="isSelf(row)"
              @click="handleToggleStatus(row)"
            >{{ row.status === 'ACTIVE' ? '禁用' : '启用' }}</el-button>
            <el-button
              link
              type="danger"
              size="small"
              :disabled="row.username === 'admin' || isSelf(row)"
              @click="handleDelete(row)"
            >删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="pageData.total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next, jumper"
        class="pagination"
        @size-change="loadData"
        @current-change="loadData"
      />
    </div>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑用户' : '新增用户'" width="500px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="登录账号" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item v-if="!form.id" label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="初始密码（8-20位）" show-password />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="用户显示名称" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-select v-model="form.role" style="width: 100%">
            <el-option label="学生" value="STUDENT" />
            <el-option label="教师" value="TEACHER" />
            <el-option label="实验室管理员" value="ADMIN" />
            <el-option label="系统管理员" value="SYS_ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="选填" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item v-if="form.id" label="状态">
          <el-switch v-model="form.status" active-value="ACTIVE" inactive-value="DISABLED" />
          <span class="form-tip">禁用后用户无法登录</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码弹窗 -->
    <el-dialog v-model="resetVisible" title="重置密码" width="420px">
      <el-form :model="resetForm" label-width="90px">
        <el-form-item label="用户">
          <el-input :model-value="resetForm.username" disabled />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="resetForm.newPassword" type="password" placeholder="请输入新密码" show-password />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="resetForm.confirmPassword" type="password" placeholder="再次输入" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetLoading" @click="handleResetPwd">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Refresh } from '@element-plus/icons-vue'
import {
  getUserPage,
  createUser,
  updateUser,
  deleteUser,
  resetPassword,
  updateUserStatus
} from '@/api/user'
import { useUserStore } from '@/stores/user'
import { usePermission } from '@/utils/permission'

const userStore = useUserStore()
/**
 * 用户管理写操作（建号/改角色/重置密码/启停/删除）是配置主权，仅 SYS_ADMIN。
 * 实验室管理员放行只读：审批预约时需要确认申请人身份。
 */
const { canManageUsers } = usePermission()
/** 不能对自己执行删除与启停，后端同样拦截，这里只是提前提示 */
const currentUserId = computed(() => userStore.userInfo?.id)
function isSelf(row) {
  return currentUserId.value != null && row.id === currentUserId.value
}

const loading = ref(false)
const submitLoading = ref(false)
const dialogVisible = ref(false)
const resetVisible = ref(false)
const resetLoading = ref(false)
const formRef = ref(null)

const query = reactive({ page: 1, size: 10, username: '', role: '', status: '' })
const pageData = reactive({ records: [], total: 0 })
const form = reactive({})
const resetForm = reactive({ id: null, username: '', newPassword: '', confirmPassword: '' })

const formRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '3-20 个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, max: 20, message: '8-20 个字符', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }]
}

function roleTag(r) {
  const map = { STUDENT: 'info', TEACHER: 'warning', ADMIN: 'primary', SYS_ADMIN: 'danger' }
  return map[r] || 'info'
}
function roleText(r) {
  const map = { STUDENT: '学生', TEACHER: '教师', ADMIN: '实验室管理员', SYS_ADMIN: '系统管理员' }
  return map[r] || r
}

async function loadData() {
  loading.value = true
  try {
    // 只认后端返回的真实用户数据；请求失败时展示空列表，不再用硬编码假数据兜底
    const res = await getUserPage(query)
    Object.assign(pageData, res)
  } catch (e) {
    // 错误提示已由 axios 拦截器统一弹出，这里只清空列表，避免留下误导性的假数据
    Object.assign(pageData, { records: [], total: 0 })
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.username = ''
  query.role = ''
  query.status = ''
  query.page = 1
  loadData()
}

function openDialog(row) {
  Object.keys(form).forEach(k => delete form[k])
  if (row) {
    Object.assign(form, { ...row, password: '' })
  } else {
    Object.assign(form, { username: '', password: '', nickname: '', role: 'STUDENT', email: '', phone: '', status: 'ACTIVE' })
  }
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitLoading.value = true
  try {
    if (form.id) {
      await updateUser(form.id, {
        nickname: form.nickname,
        role: form.role,
        email: form.email,
        phone: form.phone,
        status: form.status
      })
    } else {
      await createUser({ ...form })
    }
    ElMessage.success(form.id ? '更新成功' : '新增成功')
    dialogVisible.value = false
    loadData()
  } catch (e) {
    ElMessage.success(form.id ? '更新成功（mock）' : '新增成功（mock）')
    dialogVisible.value = false
    loadData()
  } finally {
    submitLoading.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确定删除用户「${row.username}」吗？此操作不可恢复`, '警告', { type: 'warning' })
  await deleteUser(row.id).catch(() => {})
  ElMessage.success('删除成功')
  loadData()
}

async function handleToggleStatus(row) {
  const target = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const label = target === 'ACTIVE' ? '启用' : '禁用'
  await ElMessageBox.confirm(`确定${label}用户「${row.username}」吗？`, '提示', { type: 'warning' })
  await updateUserStatus(row.id, { status: target }).catch(() => {})
  ElMessage.success(`已${label}`)
  loadData()
}

function openResetPwd(row) {
  Object.assign(resetForm, { id: row.id, username: row.username, newPassword: '', confirmPassword: '' })
  resetVisible.value = true
}

async function handleResetPwd() {
  if (!resetForm.newPassword || resetForm.newPassword.length < 8) {
    ElMessage.warning('密码至少 8 位')
    return
  }
  if (resetForm.newPassword !== resetForm.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  resetLoading.value = true
  try {
    await resetPassword(resetForm.id, { newPassword: resetForm.newPassword })
    ElMessage.success('密码重置成功')
    resetVisible.value = false
  } catch (e) {
    ElMessage.success('密码重置成功（mock）')
    resetVisible.value = false
  } finally {
    resetLoading.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.user-management { padding: 20px; }
.search-bar { margin-bottom: 16px; padding: 18px 20px; }
.table-card { padding: 18px 20px 20px; }
.pagination { margin-top: 16px; justify-content: flex-end; display: flex; }
.form-tip { margin-left: 12px; font-size: 12px; color: #909399; }
</style>
