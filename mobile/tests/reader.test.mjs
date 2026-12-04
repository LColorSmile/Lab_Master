import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createReader } from '../src/services/reader.mjs'

function fixture(seconds=0, required=60) {
  let clock=0, online=true, snapshot, timers=new Set(), calls=[]
  let task={id:1,articles:[{knowledge_id:11,read_seconds:seconds,required_seconds:required},{knowledge_id:12,read_seconds:0,required_seconds:60}]}
  let response=async(t,a,data)=>{ calls.push({t,a,...data}); return structuredClone({...task,token:'session-token'}) }
  const reader=createReader({send:(...args)=>response(...args),changed:s=>snapshot=s,available:()=>online,now:()=>clock,every:cb=>{timers.add(cb);return cb},cancel:id=>timers.delete(id)})
  return {reader,task,timers,calls,get state(){return snapshot},advance:n=>{clock+=n},online:v=>{online=v},respond:fn=>{response=fn},update:value=>{task=value}}
}
test('每秒递增显示，不在本地修改后端已保存秒数',async()=>{
  const f=fixture(12);await f.reader.open(f.task,11);f.advance(1000);f.reader.tick()
  assert.equal(f.state.seconds,13);assert.equal(f.state.task.articles[0].read_seconds,12)
  f.advance(1000);f.reader.tick();assert.equal(f.state.seconds,14);await f.reader.dispose()
})
test('显示到达要求不能提前确认，服务端同步后才能确认',async()=>{
  const f=fixture(59);await f.reader.open(f.task,11);f.advance(1000);f.reader.tick()
  assert.equal(f.state.seconds,60);assert.equal(await f.reader.confirm(),false)
  assert.equal(f.calls.some(c=>c.action==='confirm'),false)
  f.task.articles[0].read_seconds=60;await f.reader.heartbeat();assert.equal(await f.reader.confirm(),true)
  assert.equal(f.state.running,false);assert.equal(f.timers.size,0)
})
test('后台暂停并清理全部定时器，不累计隐藏时间',async()=>{
  const f=fixture(12);await f.reader.open(f.task,11);f.advance(2000);f.reader.tick();await f.reader.pause()
  assert.equal(f.timers.size,0);assert.equal(f.state.running,false)
  f.advance(60000);f.reader.tick();assert.equal(f.state.seconds,12);assert.equal(f.calls.at(-1).action,'pause')
})
test('心跳错误停止计时并回退到已保存值',async()=>{
  const f=fixture(12);await f.reader.open(f.task,11);f.advance(5000);f.reader.tick()
  f.respond(async()=>{throw new Error('网络断开')});await f.reader.heartbeat()
  assert.equal(f.state.seconds,12);assert.equal(f.state.error,'网络断开');assert.equal(f.timers.size,0)
})
test('打开请求未返回就隐藏，迟到响应不能重新计时',async()=>{
  const f=fixture();let resolve
  f.respond(()=>new Promise(r=>resolve=r));const pending=f.reader.open(f.task,11);await Promise.resolve();await Promise.resolve()
  f.online(false);await f.reader.pause();resolve({...f.task,token:'late'});await pending
  assert.equal(f.state.running,false);assert.equal(f.timers.size,0)
})
test('离线时禁止开启阅读',async()=>{
  const f=fixture();f.online(false);await f.reader.open(f.task,11);assert.equal(f.calls.length,0);assert.equal(f.timers.size,0)
})
test('心跳迟到不能覆盖已切换文章',async()=>{
  const f=fixture();await f.reader.open(f.task,11);let resolve
  f.respond((t,a,data)=>data.action==='heartbeat'?new Promise(r=>resolve=r):Promise.resolve({...f.task,token:'next'}))
  const pending=f.reader.heartbeat();await f.reader.open(f.task,12)
  resolve({id:1,token:'old',articles:[{knowledge_id:11,read_seconds:50,required_seconds:60}]});await pending
  assert.equal(f.state.articleId,12);assert.equal(f.state.seconds,0);assert.equal(f.state.task.articles.length,2);await f.reader.dispose()
})
test('超时停止展示，显示预估不超过 15 秒',async()=>{
  const f=fixture();await f.reader.open(f.task,11);f.advance(19000);f.reader.tick();assert.equal(f.state.seconds,15)
  f.advance(2000);f.reader.tick();assert.equal(f.state.running,false);assert.equal(f.timers.size,0)
})
test('重新选择任务后暂停不会恢复旧任务',async()=>{
  const f=fixture();await f.reader.open(f.task,11);await f.reader.pause()
  f.reader.setTask({id:2,articles:[]});await f.reader.pause();assert.equal(f.state.task.id,2);assert.equal(f.state.articleId,null)
})
test('重复心跳在上一请求进行时不重复发送',async()=>{
  const f=fixture();await f.reader.open(f.task,11);let resolve,count=0
  f.respond(()=>{count++;return new Promise(r=>resolve=r)})
  const pending=f.reader.heartbeat();await f.reader.heartbeat();assert.equal(count,1)
  resolve({...f.task,token:'token'});await pending
})
