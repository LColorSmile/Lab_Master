const {chromium}=require('C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const fs=require('fs'),path=require('path');
(async()=>{const browser=await chromium.launch({channel:'msedge',headless:true});try{
 const context=await browser.newContext({viewport:{width:1440,height:1000}});
 const response=await context.request.post('http://127.0.0.1:8080/api/auth/login',{data:{username:'admin',password:'123456'}});
 const login=(await response.json()).data;
 await context.addInitScript(v=>{localStorage.setItem('token',v.token);localStorage.setItem('userInfo',JSON.stringify(v.user))},login);
 const headers={Authorization:'Bearer '+login.token};
 const course=await context.request.get('http://127.0.0.1:8080/api/learning/course',{headers});
 if(!(await course.json()).data.length){
   const configured=await context.request.put('http://127.0.0.1:8080/api/learning/course',{headers,data:[29,30,31].map(knowledgeId=>({knowledgeId,requiredSeconds:60}))});
   if((await configured.json()).code!==200)throw new Error('Default course configuration failed');
 }
 const errors=[],checks=[];
 const page=await context.newPage();page.on('pageerror',e=>errors.push(e.message));
 await page.goto('http://127.0.0.1:5173/system/learning-course');
 await page.locator('.course-row').nth(2).waitFor();checks.push('administrator sees three configured articles');
 const saved=page.waitForResponse(r=>r.url().endsWith('/api/learning/course')&&r.request().method()==='PUT');
 await page.getByRole('button',{name:'保存学习内容',exact:true}).click();
 if((await (await saved).json()).code!==200)throw new Error('Course save failed');checks.push('administrator saves course through UI');
 await page.screenshot({path:path.join(__dirname,'verification-20261123/learning-admin.png'),fullPage:true});
 await page.setViewportSize({width:390,height:900});await page.waitForTimeout(400);
 if(!await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))throw new Error('Mobile overflow');checks.push('mobile course configuration fits screen');
 if(errors.length)throw new Error(errors.join(';'));checks.push('no browser runtime errors');
 fs.writeFileSync(path.join(__dirname,'verification-20261123/admin-results.json'),JSON.stringify({checks,errors},null,2));
 console.log('ADMIN PASS '+checks.length+' checks; 3 articles configured at 60 seconds.');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
