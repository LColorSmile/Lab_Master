<template>
  <div class="knowledge-page page-container">
    <div class="page-header">
      <div>
        <h2>AI 知识库</h2>
        <p>维护经过确认的设备操作、故障处理、安全规范、设备维护和试剂知识。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openDialog()">新增知识</el-button>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="知识类型">
          <el-select v-model="query.category" clearable placeholder="全部类型" style="width: 190px">
            <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.enabled" clearable placeholder="全部状态" style="width: 120px">
            <el-option label="已启用" :value="1" />
            <el-option label="已停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" clearable placeholder="标题、关键词或正文" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="title" label="知识标题" min-width="210" show-overflow-tooltip />
        <el-table-column label="类型" width="130">
          <template #default="{ row }">
            <el-tag :type="categoryTag(row.category)">{{ categoryLabel(row.category) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="keywords" label="检索关键词" min-width="180" show-overflow-tooltip />
        <el-table-column label="关联设备" min-width="150">
          <template #default="{ row }">{{ equipmentName(row.equipmentId) }}</template>
        </el-table-column>
        <el-table-column prop="sourceName" label="知识来源" min-width="150" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled"
              :active-value="1"
              :inactive-value="0"
              @change="value => handleToggle(row, value)"
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, sizes, prev, pager, next"
        :page-sizes="[10, 20, 50]"
        @current-change="loadData"
        @size-change="handleSizeChange"
      />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑知识' : '新增知识'" width="720px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="知识类型" prop="category">
              <el-select v-model="form.category" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in categories" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关联设备">
              <el-select v-model="form.equipmentId" clearable filterable placeholder="通用知识可不选" style="width: 100%">
                <el-option v-for="item in equipments" :key="item.id" :label="`${item.name}（${item.model}）`" :value="item.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="知识标题" prop="title">
          <el-input v-model="form.title" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="检索关键词">
          <el-input v-model="form.keywords" maxlength="500" placeholder="使用逗号分隔，如：离心机,震动,配平" />
        </el-form-item>
        <el-form-item label="知识正文" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="8" placeholder="填写经过确认的操作步骤、注意事项或故障处理知识" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="来源名称">
              <el-input v-model="form.sourceName" placeholder="如：实验室操作规范" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="来源网址">
              <el-input v-model="form.sourceUrl" placeholder="可不填" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { getEquipmentAll } from '@/api/equipment'
import {
  getAiKnowledgePage,
  createAiKnowledge,
  updateAiKnowledge,
  toggleAiKnowledge,
  deleteAiKnowledge
} from '@/api/system'

const categories = [
  { value: 'EQUIPMENT_OPERATION', label: '设备操作' },
  { value: 'TROUBLESHOOTING', label: '故障处理' },
  { value: 'SAFETY_RULE', label: '安全规范' },
  { value: 'MAINTENANCE', label: '设备维护' },
  { value: 'REAGENT_INFO', label: '试剂说明' }
]

const query = reactive({ page: 1, size: 10, category: '', keyword: '', enabled: null })
const records = ref([])
const total = ref(0)
const loading = ref(false)
const equipments = ref([])
const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref(null)
const form = reactive(emptyForm())
const rules = {
  category: [{ required: true, message: '请选择知识类型', trigger: 'change' }],
  title: [{ required: true, message: '请输入知识标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入知识正文', trigger: 'blur' }]
}

function emptyForm() {
  return { id: null, category: '', title: '', keywords: '', content: '', equipmentId: null, sourceName: '', sourceUrl: '', enabled: 1 }
}

function categoryLabel(value) {
  return categories.find(item => item.value === value)?.label || value
}

function categoryTag(value) {
  return ({ EQUIPMENT_OPERATION: 'primary', TROUBLESHOOTING: 'warning', SAFETY_RULE: 'danger', MAINTENANCE: 'success', REAGENT_INFO: 'info' })[value] || 'info'
}

function equipmentName(id) {
  if (!id) return '通用知识'
  return equipments.value.find(item => String(item.id) === String(id))?.name || `设备 #${id}`
}

async function loadData() {
  loading.value = true
  try {
    const res = await getAiKnowledgePage(query)
    records.value = res?.records || []
    total.value = res?.total || 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  loadData()
}

function resetQuery() {
  Object.assign(query, { page: 1, size: 10, category: '', keyword: '', enabled: null })
  loadData()
}

function handleSizeChange() {
  query.page = 1
  loadData()
}

function openDialog(row) {
  Object.assign(form, emptyForm(), row || {})
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = { ...form }
    if (payload.id) await updateAiKnowledge(payload.id, payload)
    else await createAiKnowledge(payload)
    ElMessage.success('知识条目已保存')
    dialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function handleToggle(row, enabled) {
  try {
    await toggleAiKnowledge(row.id, enabled)
    row.enabled = enabled
    ElMessage.success(enabled === 1 ? '知识条目已启用' : '知识条目已停用')
  } catch {
    await loadData()
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确定删除“${row.title}”吗？`, '删除知识', { type: 'warning' })
  await deleteAiKnowledge(row.id)
  ElMessage.success('知识条目已删除')
  if (records.value.length === 1 && query.page > 1) query.page--
  await loadData()
}

onMounted(async () => {
  const [equipmentList] = await Promise.all([getEquipmentAll(), loadData()])
  equipments.value = Array.isArray(equipmentList) ? equipmentList : []
})
</script>

<style scoped>
.knowledge-page { padding: 20px; }
.page-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; }
.page-header h2 { margin: 0; font-size: 20px; color: #303133; }
.page-header p { margin: 6px 0 0; color: #909399; font-size: 13px; }
.filter-card { margin-bottom: 16px; }
.filter-card :deep(.el-form-item) { margin-bottom: 0; }
.el-pagination { justify-content: flex-end; margin-top: 16px; }
</style>
