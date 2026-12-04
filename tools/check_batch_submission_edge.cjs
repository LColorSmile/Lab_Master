// Edge 批量预约回归：默认模拟异常；BATCH_REAL=1 时连接临时库验证后端。
const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const base=process.env.BATCH_WEB_URL || 'http://127.0.0.1:5175',real=process.env.BATCH_REAL==='1';
const out=path.join(__dirname,'verification-batch-20261127');fs.mkdirSync(out,{recursive:true});
const checks=[],errors=[];let browser,page,batches=0,singles=0,scenario='business';
function pass(s){checks.push(s);console.log('PASS '+s)}
(async()=>{
 browser=await chromium.launch({channel:'msedge',headless:true});const ctx=await browser.newContext({viewport:{width:1440,height:1100}});
 let login={token:'test',user:{id:1,username:'admin',nickname:'管理员',role:'SYS_ADMIN',status:'ACTIVE'}};
 let equipment=[{id:1,name:'正常设备一',status:'IDLE'},{id:2,name:'正常设备二',status:'WORKING'},{id:57,name:'故障培养箱',status:'FAULT'}];
 if(real){if(!process.env.LAB_DEMO_PASSWORD)throw new Error('请先设置 LAB_DEMO_PASSWORD 环境变量');const response=await ctx.request.post('http://127.0.0.1:8088/api/auth/login',{data:{username:'admin',password:process.env.LAB_DEMO_PASSWORD}});login=(await response.json()).data;const eq=await ctx.request.get('http://127.0.0.1:8088/api/equipment/all',{headers:{Authorization:'Bearer '+login.token}});equipment=(await eq.json()).data;}
 await ctx.addInitScript(data=>{localStorage.setItem('token',data.token);localStorage.setItem('userInfo',JSON.stringify(data.user))},login);
 await ctx.route(base+'/api/**',async route=>{
   const request=route.request(),u=new URL(request.url()),p=u.pathname.slice(4);
   if(p==='/reservations/batch'&&request.method()==='POST')batches++;
   if(p==='/reservations'&&request.method()==='POST')singles++;
   if(real){const response=await route.fetch({url:'http://127.0.0.1:8088'+u.pathname+u.search});await route.fulfill({response});return}
   let data=[];
   if(p==='/auth/profile')data=login.user;
   else if(p==='/equipment/all')data=equipment;
   else if(p==='/reservation-rules')data={enableBatch:1,minBatchItems:2,maxBatchItems:10,maxDurationHours:8,maxDaysInAdvance:7};
   else if(p==='/reservation-reminders')data={items:[]};
   else if(p==='/reservations/batch'){
     const body=request.postDataJSON();assert.equal(body.reservations.length,2);assert.equal(body.batchTitle,'批量回归');
     await new Promise(r=>setTimeout(r,250));
     if(scenario==='business')return route.fulfill({json:{code:400,message:'设备 [57] 当前不可预约，请选择正常设备'}});
     if(scenario==='network')return route.abort('failed');
     if(scenario==='partial')return route.fulfill({json:{code:200,data:[]}});
     data=body.reservations.map((r,i)=>({...r,id:i+1,status:'PENDING',batchGroupId:'same-batch'}));
   }
   await route.fulfill({json:{code:200,data}});
 });
 page=await ctx.newPage();page.on('pageerror',e=>errors.push(e.message));
 const date=offset=>{const d=new Date();d.setDate(d.getDate()+offset);return [d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-')};
 async function fill(offset=1){
   await page.goto(base+'/reservation/create');await page.getByRole('tab',{name:'课程/批量预约（教师）'}).click();
   await page.getByPlaceholder('如：XX 课程第 3 周实验 / 毕设项目批量预约').fill('批量回归');
   await page.getByRole('button',{name:'添加一条预约',exact:true}).click();
   for(let i=0;i<2;i++){
     const row=page.locator('.batch-item').nth(i);await row.locator('.el-select').click();
     if(!real&&i===0){const faulty=page.locator('.el-select-dropdown__item:visible').filter({hasText:'故障培养箱'});assert.match(await faulty.getAttribute('class'),/is-disabled/)}
     const eq=equipment.find(e=>e.id===i+1);await page.locator('.el-select-dropdown__item:visible').getByText(eq.name,{exact:true}).click();
     await row.locator('input.el-range-input').first().click();const panel=page.locator('.el-picker-panel:visible');
     for(const [label,value]of [['开始日期',date(offset)],['结束日期',date(offset)],['开始时间',offset===0?'00:00:00':'14:00:00'],['结束时间',offset===0?'01:00:00':'15:00:00']]){await panel.getByPlaceholder(label,{exact:true}).fill(value);await panel.getByPlaceholder(label,{exact:true}).press('Tab')}
     await panel.locator('.el-picker-panel__footer').getByRole('button',{name:'确定',exact:true}).click();await row.getByPlaceholder('如：XX 课程实验 / 小组项目').fill('验证用途');
   }
 }
 const submit=()=>page.getByRole('button',{name:'提交批量预约',exact:true});
 const error=()=>page.locator('.batch-section .el-alert__title');
 if(!real){
   await fill(0);await submit().click();await error().filter({hasText:'开始时间不能早于当前时间'}).waitFor();assert.equal(batches,0);pass('今天零点被前端拦截，不发送提交请求');pass('故障设备在批量下拉框中禁用');
   for(const [mode,message]of [['business','设备 [57] 当前不可预约'],['network','未能确认批量预约结果'],['partial','返回的预约数量与提交数量不一致']]){
     scenario=mode;await fill();const before=batches;await submit().dblclick();await error().filter({hasText:message}).waitFor();assert.equal(batches,before+1);assert.equal(singles,0);assert.equal(await page.locator('.el-message--success').count(),0);assert.equal(await page.locator('.batch-item').count(),2);assert.equal(await page.getByPlaceholder('如：XX 课程第 3 周实验 / 毕设项目批量预约').inputValue(),'批量回归');pass(mode+'：仅发一次批量请求，不拆单、不报成功、保留表单');
   }
 }
 scenario='success';await fill();let before=batches;await submit().dblclick();await page.locator('.el-message--success').filter({hasText:'批量预约提交成功，共 2 条'}).waitFor();assert.equal(batches,before+1);assert.equal(singles,0);assert.equal(await page.locator('.batch-item').count(),1);pass('成功时仅发一次批量请求，准确提示2条并清空表单');
 if(real){await fill();before=batches;await submit().click();await error().filter({hasText:'已被预约'}).waitFor();assert.equal(batches,before+1);assert.equal(singles,0);assert.equal(await page.locator('.el-message--success').count(),0);assert.equal(await page.locator('.batch-item').count(),2);pass('真实后端冲突拒绝后不拆单重试，表单保留');await page.screenshot({path:path.join(out,'real-conflict.png'),fullPage:true})}
 assert.equal(errors.length,0);pass('页面无脚本异常');
})().catch(async e=>{errors.push(e.stack);console.error(e);if(page){console.log((await page.locator('body').innerText()).slice(-4000));await page.screenshot({path:path.join(out,'failure.png'),fullPage:true})}process.exitCode=1}).finally(async()=>{fs.writeFileSync(path.join(out,real?'real-ui.json':'mock-ui.json'),JSON.stringify({checks,errors,batches,singles,scope:real?'Edge + actual backend temporary database':'Edge + mocked API'},null,2));if(browser)await browser.close()});
