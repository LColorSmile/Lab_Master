<template>
  <div class="page-container">
    <div class="page-header"><div><h2>学习内容配置</h2><p>指定用于解除限期黑名单的文章。建议选择 3 篇，每篇至少 60 秒。</p></div></div>
    <el-alert v-if="error" type="error" :title="error" :closable="false" />
    <div class="stat-card">
      <el-alert title="保存后用于新学习任务；已有任务继续使用创建时的文章快照和阅读要求。" type="info" :closable="false" />
      <el-select v-model="selection" multiple filterable remote :remote-method="search" :loading="searching" placeholder="搜索并选择已启用的知识文章（最多 10 篇）" :multiple-limit="10" style="width:100%;margin:20px 0">
        <el-option v-for="item in options" :key="item.id" :label="item.title" :value="item.id" />
      </el-select>
      <div v-for="id in selection" :key="id" class="course-row"><span>{{ options.find(o=>o.id===id)?.title || `文章 ${id}` }}</span><el-input-number v-model="seconds[id]" :min="60" :max="1800" :step="10" aria-label="最低阅读秒数" /><span>秒</span></div>
      <el-button type="primary" :loading="saving" :disabled="!selection.length" @click="save">保存学习内容</el-button>
    </div>
    <div class="stat-card" style="margin-top:20px"><div class="page-header"><h3>学习与解除记录（最近 200 条）</h3><el-button @click="load">刷新</el-button></div>
      <el-table :data="history"><el-table-column prop="user_id" label="用户编号" width="100"/><el-table-column prop="blacklist_id" label="处罚编号" width="100"/><el-table-column prop="original_reason" label="原限制原因" min-width="200"/><el-table-column prop="original_expire_time" label="原截止时间" min-width="180"/><el-table-column label="解除时间" min-width="180"><template #default="{row}">{{ row.released_at || '学习中' }}</template></el-table-column></el-table>
    </div>
  </div>
</template>
<script setup>
import {ref,reactive,watch,onMounted} from 'vue'
import {ElMessage} from 'element-plus'
import {getAiKnowledgePage} from '@/api/system'
import {getCourse,saveCourse,getLearningHistory} from '@/api/learning'
const selection=ref([]),options=ref([]),history=ref([]),seconds=reactive({}),saving=ref(false),searching=ref(false),error=ref('')
let searchVersion=0
watch(selection,ids=>ids.forEach(id=>{seconds[id]??=60}))
async function search(keyword=''){const version=++searchVersion;searching.value=true;try{const data=await getAiKnowledgePage({page:1,size:100,keyword,enabled:1});if(version===searchVersion){const merged=new Map(options.value.filter(o=>selection.value.includes(o.id)).map(o=>[o.id,o]));(data.records||[]).forEach(o=>merged.set(o.id,o));options.value=[...merged.values()]}}catch{error.value='知识文章加载失败'}finally{if(version===searchVersion)searching.value=false}}
async function load(){try{const [course,records]=await Promise.all([getCourse(),getLearningHistory()]);selection.value=course.map(c=>c.knowledge_id);course.forEach(c=>{seconds[c.knowledge_id]=c.required_seconds});options.value=course.map(c=>({id:c.knowledge_id,title:c.title}));history.value=records;await search();error.value=''}catch{error.value='配置加载失败，请刷新重试'}}
async function save(){saving.value=true;try{await saveCourse(selection.value.map(id=>({knowledgeId:id,requiredSeconds:seconds[id]})));ElMessage.success('学习内容已保存')}catch(e){error.value=e.message||'保存失败'}finally{saving.value=false}}
onMounted(load)
</script>
<style scoped>.course-row{display:flex;gap:16px;align-items:center;margin:16px 0}.course-row>span:first-child{flex:1}@media(max-width:767px){.course-row{flex-wrap:wrap}.course-row>span:first-child{flex-basis:100%}}</style>
