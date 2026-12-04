// 仅模拟模型响应，验证页面回填、提示和迟到响应保护。
const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const base=process.env.POLISH_WEB_URL || 'http://127.0.0.1:5175',out=path.join(__dirname,'verification-polish-20261127');fs.mkdirSync(out,{recursive:true});
let browser,page,scenario='ai',calls=0;const checks=[],errors=[];
function pass(s){checks.push(s);console.log('PASS '+s)}
(async()=>{
 browser=await chromium.launch({channel:'msedge',headless:true});const ctx=await browser.newContext();
 const user={id:1,username:'admin',nickname:'测试管理员',role:'SYS_ADMIN',status:'ACTIVE'};
 await ctx.addInitScript(user=>{localStorage.setItem('token','test');localStorage.setItem('userInfo',JSON.stringify(user))},user);
 await ctx.route(base+'/api/**',async route=>{
   const p=new URL(route.request().url()).pathname;let data=[];
   if(p==='/api/auth/profile')data=user;
   else if(p==='/api/reservation-reminders')data={items:[]};
   else if(p==='/api/ai/polish-purpose'){
     calls++;const body=route.request().postDataJSON();assert.equal(body.rawText,'看看细胞');assert.equal(body.targetLength,200);
     if(scenario==='network')return route.abort('failed');
     if(['edit','reset'].includes(scenario))await new Promise(resolve=>setTimeout(resolve,700));
     data={polishedText:'使用显微镜观察细胞形态。',aiPowered:true,changed:true,tips:['AI 润色完成，请确认内容符合实际用途']};
     if(scenario==='same')data={polishedText:body.rawText,aiPowered:true,changed:false,tips:['AI 未给出不同表述，已保留原文']};
     if(scenario==='legacy')data={polishedText:body.rawText,tips:['润色完成']};
     if(scenario==='fallback')data={polishedText:'预约用途：看看细胞。',aiPowered:false,changed:true,tips:['AI 暂不可用，已进行基础格式整理']};
     if(scenario==='long')data.polishedText='字'.repeat(201);
   }
   await route.fulfill({json:{code:200,data}});
 });
 page=await ctx.newPage();page.on('pageerror',e=>errors.push(e.message));
 const field=()=>page.getByPlaceholder('请简要说明预约用途，如：毕业论文实验、科研项目测试……');
 const button=()=>page.getByRole('button',{name:'🤖 AI 帮我润色预约理由',exact:true});
 async function open(mode){scenario=mode;await page.goto(base+'/reservation/create');await field().fill('看看细胞')}
 for(const [mode,value,success,tip]of [
   ['ai','使用显微镜观察细胞形态。',true,'AI 润色完成'],
   ['same','看看细胞',false,'未给出不同表述'],
   ['legacy','看看细胞',false,'本次未生成不同表述'],
   ['fallback','预约用途：看看细胞。',false,'AI 暂不可用'],
   ['long','看看细胞',false,'润色未完成'],
   ['network','看看细胞',false,'润色未完成']]){
   await open(mode);const before=calls;await button().dblclick();await page.locator('.polish-tip').filter({hasText:tip}).waitFor();assert.equal(await field().inputValue(),value);assert.equal(calls,before+1);assert.equal((await page.locator('.el-message--success').count())>0,success);pass(mode+'：回填与提示正确，不重复请求');
 }
 for(const mode of ['edit','reset']){
   await open(mode);await button().click();
   if(mode==='edit')await field().fill('新的实验用途');else await page.getByRole('button',{name:'重置',exact:true}).click();
   await page.waitForTimeout(1000);assert.equal(await field().inputValue(),mode==='edit'?'新的实验用途':'');assert.equal(await page.locator('.el-message--success').count(),0);pass(mode+'：迟到结果未覆盖编辑或重置后的内容');
 }
 assert.equal(errors.length,0);pass('无页面脚本异常');
})().catch(async e=>{errors.push(e.stack);console.error(e);if(page)await page.screenshot({path:path.join(out,'failure.png'),fullPage:true});process.exitCode=1}).finally(async()=>{fs.writeFileSync(path.join(out,'ui.json'),JSON.stringify({checks,errors,scope:'Edge, mocked AI responses'},null,2));if(browser)await browser.close()});
