// Real Microsoft Edge + live backend. Invoked by check_learning_reminders.py with disposable fixtures.
const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const fs=require('fs'),path=require('path'),assert=require('assert');
const fixture=JSON.parse(fs.readFileSync(path.join(__dirname,'_learning-fixture.json'),'utf8'));
const out=path.join(__dirname,'verification-20261123');fs.mkdirSync(out,{recursive:true});
const checks=[],errors=[];
function check(name,value){assert(value,name);checks.push(name);console.log('EDGE PASS '+name)}
(async()=>{
 const browser=await chromium.launch({channel:'msedge',headless:true});
 try{
  const context=await browser.newContext({viewport:{width:1440,height:1000},locale:'zh-CN'});
  await context.addInitScript(login=>{localStorage.setItem('token',login.token);localStorage.setItem('userInfo',JSON.stringify(login.user))},fixture.login);
  const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message));
  await page.goto('http://127.0.0.1:5173/profile');
  await page.getByRole('button',{name:'学习并申请解除',exact:true}).waitFor();
  check('blacklist popup offers learning',true);
  check('reminder waits behind blacklist popup',await page.locator('.el-notification').count()===0);
  await page.getByRole('button',{name:'学习并申请解除',exact:true}).click();
  await page.waitForURL('**/profile/learning');
  await page.getByRole('button',{name:'开始学习',exact:true}).click();
  await page.locator('.article-list button').first().waitFor();
  check('three configured articles loaded',await page.locator('.article-list button').count()===3);
  await page.getByText('预约即将开始',{exact:true}).waitFor({timeout:65000});
  check('upcoming reminder appears after modal closes',true);
  check('notification stylesheet loaded',await page.locator('.el-notification').first().evaluate(el=>getComputedStyle(el).position==='fixed'));
  if(process.env.EDGE_REMINDER_ONLY==='1'){
    await page.setViewportSize({width:390,height:900});await page.waitForTimeout(400);
    check('mobile notification fits screen',await page.locator('.el-notification').first().evaluate(el=>{const r=el.getBoundingClientRect();return r.left>=0&&r.right<=innerWidth}));
    await page.screenshot({path:path.join(out,'reminder-mobile.png'),fullPage:true});return;
  }
  await page.getByRole('button',{name:'预约提醒',exact:true}).click();
  await page.getByText('即将开始的预约',{exact:true}).waitFor();check('header reminder list accessible',true);
  await page.getByRole('button',{name:'预约提醒',exact:true}).click();
  await page.getByRole('heading',{name:'学习解除限制',exact:true}).click();
  await page.setViewportSize({width:390,height:900});
  await page.locator('.article-list button').first().click();
  await page.waitForTimeout(400);
  check('early confirmation disabled',await page.getByRole('button',{name:'我已阅读并理解',exact:true}).isDisabled());
  check('mobile page has no outer overflow',await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
  await page.screenshot({path:path.join(out,'learning-mobile.png'),fullPage:true});
  // Visibility event controls timer; backend long-gap rejection is checked separately.
  await page.evaluate(()=>{Object.defineProperty(document,'hidden',{configurable:true,value:true});document.dispatchEvent(new Event('visibilitychange'))});
  await page.getByRole('button',{name:'继续阅读',exact:true}).waitFor();
  check('hidden page pauses reading',true);
  await page.evaluate(()=>{delete document.hidden;document.dispatchEvent(new Event('visibilitychange'))});
  await page.getByRole('button',{name:'继续阅读',exact:true}).click();
  await page.setViewportSize({width:1440,height:1000});
  for(let i=0;i<3;i++){
   if(i>0)await page.locator('.article-list button').nth(i).click();
   // Real elapsed time; no frontend or database acceleration here.
   await page.waitForFunction(()=>{const b=[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='我已阅读并理解');return b&&!b.disabled},{},{timeout:95000});
   await page.getByRole('button',{name:'我已阅读并理解',exact:true}).click();
   await page.getByRole('button',{name:'已确认阅读',exact:true}).waitFor();
   check(`article ${i+1} completed after real reading time`,true);
   if(i===0){await page.reload();await page.getByRole('button',{name:'学习并申请解除',exact:true}).click();await page.getByRole('button',{name:'继续学习',exact:true}).click();await page.getByText('学习进度 1/3',{exact:true}).waitFor();check('reading progress survives reload',true)}
  }
  await page.screenshot({path:path.join(out,'learning-desktop-complete.png'),fullPage:true});
  await page.getByRole('button',{name:'完成学习，解除本次限制',exact:true}).click();
  await page.getByText('当前没有生效中的用户黑名单',{exact:true}).waitFor();check('completed course releases restriction through UI',true);
  await page.reload();await page.waitForTimeout(1500);check('acknowledged reminder does not repeat after refresh',await page.locator('.el-notification').count()===0);
  const adminContext=await browser.newContext({viewport:{width:1440,height:1000}});
  const adminLogin=await adminContext.request.post('http://127.0.0.1:8080/api/auth/login',{data:{username:'admin',password:'123456'}});
  await adminContext.addInitScript(v=>{localStorage.setItem('token',v.token);localStorage.setItem('userInfo',JSON.stringify(v.user))},(await adminLogin.json()).data);
  const adminPage=await adminContext.newPage();adminPage.on('pageerror',e=>errors.push(e.message));
  await adminPage.goto('http://127.0.0.1:5173/system/learning-course');
  await adminPage.getByRole('button',{name:'保存学习内容',exact:true}).waitFor();
  await adminPage.locator('.course-row').nth(2).waitFor();
  check('administrator course configuration loads',await adminPage.locator('.course-row').count()===3);
  await adminPage.screenshot({path:path.join(out,'learning-admin.png'),fullPage:true});
  check('no browser runtime errors',errors.length===0);
 } finally {await browser.close();fs.writeFileSync(path.join(out,process.env.EDGE_REMINDER_ONLY==='1'?'edge-reminder-style-results.json':'edge-results.json'),JSON.stringify({checks,errors},null,2))}
})().catch(e=>{console.error(e);process.exitCode=1});
