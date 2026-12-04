<template>
  <div class="page-container learning-page">
    <div class="page-header"><div><h2>学习解除限制</h2><p>阅读指定知识，完成后可提前解除本人的限期黑名单。</p></div><el-button @click="refresh">刷新状态</el-button></div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" />
    <el-empty v-if="!loading && !bans.length" description="当前没有生效中的用户黑名单" />
    <div v-for="ban in bans" :key="ban.id" class="stat-card ban-card">
      <div><h3>{{ ban.reason }}</h3><p>{{ ban.expire_time ? `限制截止：${formatTime(ban.expire_time)}` : '永久限制：请联系系统管理员，不能通过学习解除' }}</p></div>
      <el-button v-if="ban.expire_time" type="primary" :loading="busy" @click="begin(ban)">{{ ban.task_id ? '继续学习' : '开始学习' }}</el-button>
    </div>
    <section v-if="task && !task.released_at" class="stat-card">
      <h3>学习进度 {{ completed }}/{{ task.articles.length }}</h3>
      <p class="hint">请保持文章页面可见，每篇达到阅读时长后确认。切换到后台或离开页面会暂停计时。</p>
      <div class="learning-grid">
        <div class="article-list"><button v-for="article in task.articles" :key="article.knowledge_id" :class="{selected:activeId===article.knowledge_id}" @click="open(article)" :disabled="busy"><strong>{{ article.title }}</strong><span>{{ article.confirmed_at ? '已完成' : `${shownSeconds(article)}/${article.required_seconds} 秒` }}</span></button></div>
        <article v-if="current" class="reading-content">
          <h3>{{ current.title }}</h3><div class="article-text">{{ current.content }}</div>
          <el-progress :percentage="Math.min(100, Math.floor(displaySeconds/current.required_seconds*100))" />
          <p class="reading-time">{{ readingStatus }} · {{ displaySeconds }}/{{ current.required_seconds }} 秒</p>
          <el-button v-if="!running && !current.confirmed_at" @click="open(current)">继续阅读</el-button>
          <el-button type="primary" :disabled="busy || !!current.confirmed_at || current.read_seconds<current.required_seconds" @click="confirm">{{ current.confirmed_at ? '已确认阅读' : '我已阅读并理解' }}</el-button>
        </article>
        <el-empty v-else description="请选择文章开始阅读" />
      </div>
      <el-button type="success" :disabled="completed!==task.articles.length" :loading="busy" @click="release">完成学习，解除本次限制</el-button>
    </section>
  </div>
</template>
<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { getLearningBans, startLearning, readArticle, releaseBlacklist } from '@/api/learning'
const bans=ref([]), task=ref(null), activeId=ref(null), busy=ref(false), loading=ref(false), error=ref(''), running=ref(false)
let token=null, timer, displayTimer, syncedAt=0, disposed=false, generation=0
const displaySeconds=ref(0)
const current=computed(()=>task.value?.articles.find(a=>a.knowledge_id===activeId.value))
const completed=computed(()=>task.value?.articles.filter(a=>a.confirmed_at).length || 0)
const readingStatus=computed(()=>{
  if(current.value?.confirmed_at) return '已确认阅读'
  if(!running.value) return '阅读已暂停'
  if(displaySeconds.value>=current.value?.required_seconds && current.value.read_seconds<current.value.required_seconds) return '正在保存阅读进度'
  return '正在记录阅读时间'
})
const shownSeconds=article=>article.knowledge_id===activeId.value ? displaySeconds.value : article.read_seconds
// 每秒只更新显示；持久化时长及确认按钮仍由服务端结果决定。
function syncProgress(data){
  task.value=data
  syncedAt=performance.now()
  displaySeconds.value=current.value?.read_seconds || 0
}
function stopTimers(){running.value=false;clearInterval(timer);clearInterval(displayTimer)}
function tick(){
  if(!running.value || !current.value) return
  if(document.hidden || !navigator.onLine){pause();return}
  const elapsed=Math.floor((performance.now()-syncedAt)/1000)
  if(elapsed>20){error.value='阅读进度同步超时，请继续阅读';pause();return}
  displaySeconds.value=Math.min(current.value.required_seconds,current.value.read_seconds+Math.min(elapsed,15))
}
const formatTime=value=>String(value).replace('T',' ').slice(0,16)
async function refresh(){ loading.value=true; try { bans.value=await getLearningBans(); error.value='' } catch { error.value='限制信息暂时无法加载，请重试' } finally { loading.value=false } }
async function pause(){
  stopTimers()
  const oldToken=token, oldTask=task.value?.id, oldArticle=activeId.value
  token=null; generation++
  const version=generation
  if(oldToken) {
    try {
      const data=await readArticle(oldTask,oldArticle,{token:oldToken,action:'pause'})
      if(!disposed && version===generation) syncProgress(data)
    } catch {
      if(!disposed && version===generation) displaySeconds.value=current.value?.read_seconds || 0
    }
  }
}
async function begin(ban){ busy.value=true; await pause(); try { task.value=await startLearning(ban.id); activeId.value=null; error.value='' } catch(e){error.value=e.message||'无法开始学习'} finally {busy.value=false} }
async function open(article){
  if(busy.value || document.hidden) return
  if(!navigator.onLine){error.value='网络已断开，请联网后继续阅读';return}
  busy.value=true; await pause(); activeId.value=article.knowledge_id
  displaySeconds.value=current.value?.read_seconds || 0
  const version=generation
  try {
    const result=await readArticle(task.value.id,activeId.value,{action:'open'})
    if(disposed || document.hidden || version!==generation) return
    syncProgress(result); token=result.token; running.value=true; error.value=''
    timer=setInterval(()=>heartbeat(),10000)
    displayTimer=setInterval(tick,1000)
  } catch(e){error.value=e.message||'无法开启阅读'} finally {busy.value=false}
}
async function heartbeat(){
  if(!running.value || busy.value || document.hidden) return
  const version=generation; busy.value=true
  try {const data=await readArticle(task.value.id,activeId.value,{action:'heartbeat',token}); if(version===generation && !disposed) syncProgress(data)}
  catch(e){if(version===generation && !disposed){stopTimers();displaySeconds.value=current.value?.read_seconds || 0;error.value=e.message||'连接中断，请继续阅读'}} finally {busy.value=false}
}
async function confirm(){busy.value=true;const version=generation;try {const data=await readArticle(task.value.id,activeId.value,{action:'confirm',token});if(!disposed && version===generation){syncProgress(data);stopTimers();ElMessage.success('已确认阅读')}}catch(e){if(!disposed && version===generation)error.value=e.message}finally{busy.value=false}}
async function release(){busy.value=true; await pause();try {await releaseBlacklist(task.value.id);task.value=null;await refresh();ElMessage.success(bans.value.length?'本次限制已解除，仍有其他限制，请查看列表':'学习完成，限制已解除');window.dispatchEvent(new Event('blacklist-updated'))}catch(e){error.value=e.message||'解除失败，请刷新后重试'}finally{busy.value=false}}
function visibility(){if(document.hidden) pause()}
function offline(){error.value='网络已断开，请联网后继续阅读';pause()}
onMounted(()=>{refresh();document.addEventListener('visibilitychange',visibility);window.addEventListener('offline',offline)})
onBeforeUnmount(()=>{disposed=true;pause();document.removeEventListener('visibilitychange',visibility);window.removeEventListener('offline',offline)})
</script>
<style scoped>
.learning-page{max-width:1200px;margin:auto}.ban-card{display:flex;justify-content:space-between;gap:16px;align-items:center;margin:16px 0}.ban-card p,.hint{color:var(--app-muted);margin:12px 0}.learning-grid{display:grid;grid-template-columns:260px minmax(0,1fr);gap:24px;margin:20px 0}.article-list button{display:flex;flex-direction:column;gap:8px;width:100%;text-align:left;padding:16px;border:1px solid var(--app-border);background:white;border-radius:10px;margin-bottom:10px;cursor:pointer}.article-list button.selected{border-color:var(--app-primary);background:#edf3ff}.article-list span{color:var(--app-muted)}.article-text{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.9;margin:20px 0}.reading-content p{margin:12px 0}@media(max-width:767px){.learning-grid{grid-template-columns:1fr}.ban-card{flex-direction:column;align-items:flex-start}.page-header{flex-wrap:wrap}}
</style>
