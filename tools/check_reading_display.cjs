// Isolated Edge UI checks: all /api requests are mocked; no business database writes.
const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('assert'),fs=require('fs'),path=require('path');
const out=path.join(__dirname,'verification-20261124');fs.mkdirSync(out,{recursive:true});
const checks=[],errors=[];
function check(name,value){assert(value,name);checks.push(name);console.log('PASS '+name)}
(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true});
 try{
  const context=await browser.newContext({viewport:{width:1280,height:900}});
  await context.addInitScript(()=>{localStorage.setItem('token','isolated-ui-test');localStorage.setItem('userInfo',JSON.stringify({id:99001,username:'reading-ui-test',role:'STUDENT',status:'ACTIVE'}))});
  const task={id:1,blacklist_id:1,articles:[{knowledge_id:1,title:'文章一',content:'计时验证内容',required_seconds:60,read_seconds:12},{knowledge_id:2,title:'文章二',content:'切换验证内容',required_seconds:60,read_seconds:3}]};
  let last=0,heartbeats=0,failHeartbeat=false,session=0;
  await context.route('http://127.0.0.1:15173/api/**',async route=>{
   const url=new URL(route.request().url()),p=url.pathname;
   let data=[];
   if(p==='/api/learning/my')data=[{id:1,reason:'隔离测试限制',expire_time:'2099-01-01 00:00:00',task_id:1}];
   else if(p.endsWith('/start'))data=task;
   else if(p.includes('/articles/')){
    const body=route.request().postDataJSON(),article=task.articles.find(a=>a.knowledge_id===Number(p.split('/').pop()));
    if(body.action==='open'){last=Date.now();session++}
    else{
     if(body.action==='heartbeat'){heartbeats++;if(failHeartbeat)return route.fulfill({json:{code:4002,message:'模拟同步失败'}})}
     const elapsed=last?Math.floor((Date.now()-last)/1000):0;
     article.read_seconds=Math.min(article.required_seconds,article.read_seconds+(elapsed<=20?Math.min(15,elapsed):0));
     last=body.action==='pause'?0:Date.now();
     if(body.action==='confirm'){assert(article.read_seconds>=60);article.confirmed_at='2026-11-24 12:00:00'}
    }
    data={...task,token:'session-'+session};
   }else if(p==='/api/reservation-reminders')data={items:[],serverTime:'2026-11-24 12:00:00'};
   await route.fulfill({json:{code:200,data}});
  });
  const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message));
  await page.goto('http://127.0.0.1:15173/profile/learning');
  await page.getByRole('button',{name:'继续学习',exact:true}).click();
  await page.locator('.article-list button').first().click();
  const seconds=async()=>Number((await page.locator('.reading-time').innerText()).match(/· (\d+)\//)[1]);
  check('starts with saved server progress',await seconds()===12);
  await page.waitForTimeout(1100);check('seconds advance after one second',await seconds()===13);
  await page.waitForTimeout(1100);check('seconds advance again without waiting for heartbeat',await seconds()===14&&heartbeats===0);
  check('article list and progress bar match live seconds',(await page.locator('.article-list button').first().innerText()).includes('14/60')&&(await page.locator('.el-progress__text').innerText()).includes('23%'));
  await page.evaluate(()=>{Object.defineProperty(document,'hidden',{configurable:true,value:true});document.dispatchEvent(new Event('visibilitychange'))});
  await page.getByRole('button',{name:'继续阅读',exact:true}).waitFor();await page.waitForTimeout(200);const paused=await seconds();await page.waitForTimeout(2100);
  check('background pauses seconds',await seconds()===paused);
  await page.evaluate(()=>{delete document.hidden;document.dispatchEvent(new Event('visibilitychange'))});
  await page.getByRole('button',{name:'继续阅读',exact:true}).click();await page.waitForTimeout(1100);
  check('resume starts from saved progress',await seconds()===paused+1);
  await page.locator('.article-list button').nth(1).click();check('switching articles uses its own progress',await seconds()===3);
  await page.evaluate(()=>window.dispatchEvent(new Event('offline')));await page.getByRole('button',{name:'继续阅读',exact:true}).waitFor();await page.waitForTimeout(200);const offlineSeconds=await seconds();await page.waitForTimeout(1100);
  check('offline event stops counting',await seconds()===offlineSeconds);
  await page.reload();await page.getByRole('button',{name:'继续学习',exact:true}).click();
  check('reload uses persisted progress',(await page.locator('.article-list button').first().innerText()).includes(task.articles[0].read_seconds+'/60'));
  task.articles[0].read_seconds=59;
  await page.locator('.article-list button').first().click();await page.waitForTimeout(1100);
  check('display caps at requirement',await seconds()===60);
  check('local completion cannot unlock confirmation',await page.getByRole('button',{name:'我已阅读并理解',exact:true}).isDisabled());
  check('waiting for server is clearly labeled',(await page.locator('.reading-time').innerText()).includes('正在保存阅读进度'));
  await page.waitForFunction(()=>{const b=[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='我已阅读并理解');return b&&!b.disabled},null,{timeout:12000});
  check('server acknowledgement unlocks confirmation',true);
  await page.getByRole('button',{name:'我已阅读并理解',exact:true}).click();await page.getByRole('button',{name:'已确认阅读',exact:true}).waitFor();
  check('confirmation displays completed state',(await page.locator('.reading-time').innerText()).includes('已确认阅读'));
  failHeartbeat=true;await page.locator('.article-list button').nth(1).click();await page.getByRole('button',{name:'继续阅读',exact:true}).waitFor({timeout:13000});
  check('failed heartbeat reconciles to saved progress',await seconds()===task.articles[1].read_seconds);
  await page.setViewportSize({width:390,height:900});await page.waitForTimeout(400);check('mobile has no horizontal overflow',await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
  await page.screenshot({path:path.join(out,'reading-display.png'),fullPage:true});
  const count=heartbeats;await page.goto('http://127.0.0.1:15173/profile');await page.waitForTimeout(1100);check('leaving the page stops timers',heartbeats===count);
  check('no runtime errors',errors.length===0);
 }catch(e){const page=browser.contexts()[0]?.pages()[0];if(page){console.log('Failure URL:',page.url());console.log((await page.locator('body').innerText()).slice(0,1000));await page.screenshot({path:path.join(out,'reading-failure.png'),fullPage:true})}throw e}finally{await browser.close();fs.writeFileSync(path.join(out,'reading-display-results.json'),JSON.stringify({checks,errors},null,2))}
})().catch(e=>{console.error(e);process.exitCode=1});
