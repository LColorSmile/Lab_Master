const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const out=path.resolve(__dirname,'../tools/verification-acceptance-20261127');fs.mkdirSync(out,{recursive:true});
const checks=[],errors=[],apiErrors=[];let browser,page;
function pass(name){checks.push(name);console.log('PASS '+name)}
(async()=>{
 browser=await chromium.launch({channel:'msedge',headless:true});
 async function context(mobile=false){
   const ctx=await browser.newContext({viewport:mobile?{width:390,height:844}:{width:1440,height:1000},isMobile:mobile,hasTouch:mobile});
   await ctx.route('**/api/**',async route=>{
     const u=new URL(route.request().url());
     if(!u.pathname.startsWith('/api/'))return route.continue();
     try{const response=await route.fetch({url:'http://127.0.0.1:8088'+u.pathname+u.search});
       const body=await response.json();if(response.status()>=400||body.code!==200)apiErrors.push({path:u.pathname,status:response.status(),code:body.code,message:body.message});
       await route.fulfill({response});
     }catch(e){errors.push(u.pathname+': '+e.message);await route.abort()}
   });
   const p=await ctx.newPage();p.on('pageerror',e=>errors.push(e.message));return {ctx,p};
 }
 let {ctx,p}=await context();page=p;
 async function loginWeb(user){await p.goto('http://127.0.0.1:5173/login');await p.getByPlaceholder('请输入用户名 / 手机号').fill(user);await p.getByPlaceholder('请输入密码',{exact:true}).fill('Demo123456!');await p.getByRole('button',{name:'登 录',exact:true}).click();await p.waitForURL('**/dashboard');pass('网页真实登录：'+user)}
 async function webVisit(route,label){await p.goto('http://127.0.0.1:5173'+route);await p.waitForLoadState('networkidle');assert.equal(new URL(p.url()).pathname,route);assert((await p.locator('main').innerText()).trim().length>10,label);assert.equal(await p.locator('.el-message--error').count(),0,label);pass('网页页面和接口：'+label)}
 await loginWeb('admin');
 const routes=[['/dashboard','工作台'],['/equipment/list','设备列表'],['/equipment/category','设备分类'],['/reservation/list','预约记录'],['/reservation/create','预约表单'],['/reservation/calendar','预约日历'],['/repair/list','报修工单'],['/repair/create','报修表单'],['/repair/detail/'+process.env.REPAIR_ID,'报修详情'],['/statistics','数据统计'],['/system/users','用户管理'],['/system/reservation-rule','预约规则'],['/system/audit-log','审计日志'],['/system/ai-knowledge','知识库'],['/system/blacklist','黑名单'],['/system/blacklist-rule','黑名单规则'],['/system/learning-course','学习内容配置'],['/profile/learning','学习解限'],['/profile','个人资料']];
 for(const [r,label]of routes)await webVisit(r,label);
 await webVisit('/reservation/list','预约记录截图');await p.screenshot({path:path.join(out,'web-reservations.png'),fullPage:true});
 await ctx.close();({ctx,p}=await context());page=p;await loginWeb('student');
 await p.goto('http://127.0.0.1:5173/system/users');await p.waitForURL('**/dashboard');pass('网页学生不能进入用户管理');
 await webVisit('/reservation/create','学生预约表单');
 await p.locator('.el-select').first().click();await p.locator('.el-select-dropdown__item:visible:not(.is-disabled)').first().click();
 const tomorrow=new Date();tomorrow.setDate(tomorrow.getDate()+1);const day=[tomorrow.getFullYear(),String(tomorrow.getMonth()+1).padStart(2,'0'),String(tomorrow.getDate()).padStart(2,'0')].join('-');
 await p.locator('input.el-range-input').first().click();const panel=p.locator('.el-picker-panel:visible');
 for(const [label,value]of [['开始日期',day],['结束日期',day],['开始时间','14:00:00'],['结束时间','15:00:00']]){await panel.getByPlaceholder(label,{exact:true}).fill(value);await panel.getByPlaceholder(label,{exact:true}).press('Tab')}
 await panel.locator('.el-picker-panel__footer').getByRole('button',{name:'确定',exact:true}).click();
 await p.getByPlaceholder('请简要说明预约用途，如：毕业论文实验、科研项目测试……').fill('网页真实预约验收');
 const webBookingResponse=p.waitForResponse(r=>new URL(r.url()).pathname==='/api/reservations'&&r.request().method()==='POST');await p.getByRole('button',{name:'提交预约',exact:true}).click();assert.equal((await(await webBookingResponse).json()).code,200);pass('网页表单选择设备与时间，真实预约提交成功');
 await webVisit('/repair/create','学生报修表单');
 await p.locator('.el-select').first().click();await p.locator('.el-select-dropdown__item:visible').first().click();
 await p.getByPlaceholder('故障一句话，如：离心机无法启动').fill('网页验收报修');
 await p.getByPlaceholder('请描述故障现象，如：通电不亮、无法启动、报错信息等').fill('验收临时数据：启动无反应，已经停止使用。');
 const repairResponse=p.waitForResponse(r=>new URL(r.url()).pathname==='/api/repairs'&&r.request().method()==='POST');
 await p.getByRole('button',{name:'提交报修',exact:true}).click();const webRepair=(await(await repairResponse).json());assert.equal(webRepair.code,200);pass('网页表单提交报修成功并写入真实临时库');
 await ctx.close();({ctx,p}=await context(true));page=p;
 const base='http://127.0.0.1:5174/#/pages/';
 const field=text=>p.locator('uni-input,uni-textarea').filter({has:p.getByText(text,{exact:true})}).locator('input,textarea');
 const button=text=>p.locator('uni-button').filter({hasText:new RegExp('^'+text+'$')});
 const visit=async r=>{await p.goto(base+r);await p.waitForTimeout(600)};
 await visit('login/index');await field('请输入已有账号').fill('student');await field('请输入密码').fill('Demo123456!');await button('登录').click();await p.getByText('你好，演示学生',{exact:true}).waitFor();pass('移动端真实学生登录');
 for(const r of ['home/index','equipment/index','reservations/index','repairs/index','me/index','learning/index','reservations/calendar']){await visit(r);assert(!p.url().includes('login'));assert((await p.locator('body').innerText()).trim().length>20);pass('移动端真实接口页面：'+r)}
 await visit('reservations/form?equipmentId=4');await field('描述实验或课程用途').fill('移动端真实预约验收');
 await button('添加预约设备').click();await p.locator('.choice').filter({hasText:'空闲'}).first().click();await p.getByText('已选设备 2 台',{exact:true}).waitFor();
 const batchResponse=p.waitForResponse(r=>new URL(r.url()).pathname==='/api/reservations/batch'&&r.request().method()==='POST');
 await button('提交预约').click();const batch=await(await batchResponse).json();assert.equal(batch.code,200,JSON.stringify(batch));assert.equal(batch.data.length,2);pass('移动端表单一次提交两台设备，真实批次接口成功');
 await visit('reservations/group?id='+batch.data[0].id);await p.getByText('移动端真实预约验收',{exact:true}).first().waitFor();await p.screenshot({path:path.join(out,'mobile-reservations.png'),fullPage:true});
 await visit('repairs/form?equipmentId=4');await field('例如：设备无法正常启动').fill('移动端真实报修验收');await field('发生时间、异常表现、已经尝试过的操作…').fill('验收临时数据：无法启动，已停止使用。');
 const mobileRepairResponse=p.waitForResponse(r=>new URL(r.url()).pathname==='/api/repairs'&&r.request().method()==='POST');await button('提交报修').click();const mobileRepair=await(await mobileRepairResponse).json();assert.equal(mobileRepair.code,200);await p.getByText('待接单',{exact:true}).waitFor();pass('移动端表单提交报修，真实库保存并进入详情');await p.screenshot({path:path.join(out,'mobile-repair.png'),fullPage:true});
 assert.equal(apiErrors.length,0,JSON.stringify(apiErrors));assert.equal(errors.length,0,JSON.stringify(errors));pass('两端真实联调无接口业务错误和页面脚本异常');
})().catch(async e=>{errors.push(e.stack);console.error(e);if(page&&!page.isClosed()){console.log((await page.locator('body').innerText()).slice(-5000));await page.screenshot({path:path.join(out,'failure.png'),fullPage:true})}process.exitCode=1}).finally(async()=>{fs.writeFileSync(path.join(out,'real-ui-results.json'),JSON.stringify({checks,errors,apiErrors,scope:'Edge web + mobile H5, actual backend on MySQL80 disposable schema'},null,2));if(browser)await browser.close()});

