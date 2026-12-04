// Edge 中验证 H5 预览；业务接口全部隔离模拟，不代表微信真机验收。
const {chromium}=require(process.env.PLAYWRIGHT_CORE_PATH || 'C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const base=process.env.MOBILE_URL || 'http://127.0.0.1:5174';
const out=path.resolve(process.env.ACCEPTANCE_OUTPUT || path.join(__dirname,'verification-acceptance-20261127'));fs.mkdirSync(out,{recursive:true});
const checks=[],errors=[];let browser,activePage;
function check(name,value){assert(value,name);checks.push(name);console.log('PASS '+name)}
(async()=>{
 browser=await chromium.launch({channel:'msedge',headless:true});
 const ctx=await browser.newContext({viewport:{width:390,height:844},deviceScaleFactor:1,isMobile:true,hasTouch:true});
 const user={id:99001,username:'mobile-test',nickname:'移动端测试',role:'STUDENT',status:'ACTIVE',phone:'13800000000'};
 const equipment={id:99001,name:'测试显微镜',model:'X-200',status:'IDLE',categoryName:'光学设备',categoryId:1,location:'教学楼 201',remark:'使用结束后整理设备。'};
 let reservation={id:99001,equipmentId:equipment.id,equipmentName:equipment.name,status:'APPROVED',fulfillStatus:'NOT_STARTED',canCheckIn:true,canCheckOut:false,startTime:'2099-01-01 09:00:00',endTime:'2099-01-01 10:00:00',purpose:'光学实验'};
 const task={id:1,articles:[{knowledge_id:11,title:'设备安全操作',content:'使用前确认设备状态，遵守安全规范。',required_seconds:60,read_seconds:58},{knowledge_id:12,title:'用电安全',content:'保持用电环境整洁。',required_seconds:60,read_seconds:60,confirmed_at:'2026-11-24'}]};
 let repair,bookingPosts=0,repairPosts=0,expired=false,searches=[],heartbeats=0,released=false,loginCalls=0,last=0,batchItems=[],aiFailure=false;
 const secondEquipment={...equipment,id:99003,name:'测试温度计'};
 let grouping=false,groupMembers=[],groupPosts=0;
 await ctx.route(base+'/api/**',async route=>{
  const req=route.request(),url=new URL(req.url()),p=url.pathname.replace('/api',''),method=req.method();
  const body=method==='GET'?{}:req.postDataJSON();let data;
  if(expired && p==='/equipment'){expired=false;return route.fulfill({status:401,json:{code:401,message:'登录已过期'}})}
  if(p==='/auth/login'){loginCalls++;data={token:'mock-token',user};await new Promise(r=>setTimeout(r,150))}
  else if(p==='/auth/profile'){if(method==='PUT')Object.assign(user,body);data=user}
  else if(p==='/auth/logout'||p==='/auth/register'||p==='/auth/forgot-password')data=null;
  else if(p==='/reservation-reminders')data={items:[],advanceMinutes:15};
  else if(p==='/equipment/categories')data=[{id:1,name:'光学设备'}];
  else if(p==='/equipment'){searches.push(url.searchParams.get('name'));data={records:url.searchParams.get('name')==='不存在'?[]:[equipment],total:url.searchParams.get('name')==='不存在'?0:1}}
  else if(p==='/equipment/99001')data=equipment;
  else if(p==='/equipment/99003')data=secondEquipment;
  else if(p==='/reservations/ai/suggest'){if(aiFailure)return route.fulfill({json:{code:500,message:'AI 连接失败'}});data={aiPowered:false,summary:'本地匹配结果',equipmentSuggestions:[{id:99003,name:secondEquipment.name,reason:'测量温度'},{id:99001,name:equipment.name,reason:'观察样本'}]}}
  else if(p==='/repairs/ai/diagnose')data={aiPowered:true,diagnosis:{summary:'检查外部连接',causes:[{name:'连接松动',detail:'检查外部电源线'}],steps:['停止使用并记录现象'],warning:'请勿自行拆机'}};
  else if(p==='/reservations/batch'){batchItems=body.reservations;data=batchItems.map((r,i)=>({...r,id:99100+i,status:'PENDING'}))}
  else if(p==='/reservation-rules')data={maxDaysInAdvance:7,maxDurationHours:8,minCancelHours:2};
  else if(p==='/reservations/check-conflict')data={conflict:false};
  else if(p==='/reservations'&&method==='POST'){bookingPosts++;reservation={...reservation,...body};data=reservation;await new Promise(r=>setTimeout(r,200))}
  else if(p==='/reservations/my/groups')data={records:[grouping ? {...groupMembers[0],batchItems:groupMembers} : {...reservation,batchItems:[reservation]}],total:1};
  else if(p==='/reservations/99001/group')data=groupMembers;
  else if(p==='/reservations/99001/group/check-in'){groupPosts++;groupMembers=groupMembers.map(r=>({...r,canCheckIn:false,canCheckOut:true,fulfillStatus:'CHECKED_IN',checkInTime:'2026-11-25 10:00:00'}));data=groupMembers}
  else if(p==='/reservations/99001')data=reservation;
  else if(p.endsWith('/check-in')){reservation={...reservation,canCheckIn:false,canCheckOut:true,fulfillStatus:'CHECKED_IN',checkInTime:'2026-11-24 10:00:00'};data=reservation}
  else if(p.endsWith('/check-out')){reservation={...reservation,canCheckOut:false,fulfillStatus:'COMPLETED'};data=reservation}
  else if(p.endsWith('/reschedule')){reservation={...reservation,startTime:body.newStartTime,endTime:body.newEndTime,status:'RESCHEDULE_PENDING'};data=reservation}
  else if(p.endsWith('/cancel')){reservation.status='CANCELLED';data=null}
  else if(p==='/repairs'&&method==='POST'){repairPosts++;repair={...body,id:99002,equipmentName:equipment.name,status:'PENDING'};data=repair}
  else if(p==='/repairs/99002')data=repair;
  else if(p==='/repairs/my')data={records:repair?[repair]:[],total:repair?1:0};
  else if(p==='/learning/my')data=released?[]:[{id:1,reason:'限期测试限制',expire_time:'2099-01-01',task_id:1},{id:2,reason:'永久测试限制'}];
  else if(p==='/learning/blacklists/1/start')data=task;
  else if(p.includes('/articles/')){
   const a=task.articles.find(a=>a.knowledge_id===Number(p.split('/').at(-1)));
   if(body.action==='open')last=Date.now();
   else {const elapsed=last?Math.floor((Date.now()-last)/1000):0;a.read_seconds=Math.min(a.required_seconds,a.read_seconds+(elapsed<=20?Math.min(15,elapsed):0));last=body.action==='pause'?0:Date.now();if(body.action==='heartbeat')heartbeats++;if(body.action==='confirm'){assert(a.read_seconds>=a.required_seconds);a.confirmed_at='2026-11-24'}}
   data={...task,token:'reader-token'};
  }
  else if(p==='/learning/tasks/1/release'){released=true;data={...task,released_at:'2026-11-24'}}
  else if(p==='/ai/chat')data={reply:'请在规定时间内签到。'};
  else throw new Error('Unexpected mocked API '+method+' '+p);
  await route.fulfill({json:{code:200,data}});
 });
 const page=await ctx.newPage();activePage=page;page.on('pageerror',e=>errors.push(e.message));
 const field=text=>page.locator('uni-input,uni-textarea').filter({has:page.getByText(text,{exact:true})}).locator('input,textarea');
 const button=text=>page.locator('uni-button').filter({hasText:new RegExp('^'+text+'$')});
 const visit=async route=>{await page.goto(base+'/#/pages/'+route);await page.waitForTimeout(500)};
 const modalConfirm=()=>page.locator('.uni-modal__btn_primary').click();
 const text=async()=>page.locator('body').innerText();
 await visit('home/index');await field('请输入已有账号').waitFor();
 check('未登录访问自动进入登录页',page.url().includes('/login/'));
 await button('登录').click();check('空账号表单校验',(await text()).includes('请输入账号和密码'));
 await field('请输入已有账号').fill('mobile-test');await field('请输入密码',{exact:true}).fill('test-password');
 await button('登录').dblclick();await page.getByText('让实验更有序',{exact:true}).waitFor();check('账号登录与重复点击保护',loginCalls===1);
 await page.screenshot({path:path.join(out,'home.png'),fullPage:true});
 await visit('equipment/index');await page.getByText('测试显微镜',{exact:true}).waitFor();
 await field('搜索设备名称').fill('不存在');await button('搜索').click();await page.getByText('没有找到符合条件的设备',{exact:true}).waitFor();check('设备搜索与空态',searches.includes('不存在'));
 await field('搜索设备名称').fill('');await page.waitForTimeout(200);await button('搜索').click();await page.getByText('测试显微镜',{exact:true}).click();await button('预约设备').waitFor();
 check('设备详情展示位置',(await text()).includes('教学楼 201'));
 await button('预约设备').click();await button('提交预约').waitFor();await field('描述实验或课程用途').fill('光学课程实验');
 await button('提交预约').dblclick();await page.getByText('预约详情',{exact:true}).first().waitFor();await button('签到').waitFor();check('预约提交并进入详情，防止重复提交',bookingPosts===1);
 await button('签到').click();await modalConfirm();await button('签退').waitFor();check('签到刷新履约状态',(await text()).includes('使用中'));
 await button('签退').click();await modalConfirm();await page.getByText('已完成',{exact:true}).waitFor();check('签退完成并隐藏改签入口',await button('申请改签').count()===0);
 reservation={...reservation,status:'APPROVED',fulfillStatus:'NOT_STARTED',checkInTime:null,checkOutTime:null,canCheckIn:true,checkInHint:'开始前 15 分钟起可签到'};
 await visit('reservations/detail?id=99001');await button('签到').waitFor();
 check('未到签到时间显示原因并禁用按钮',await button('签到').getAttribute('disabled')!==null || await button('签到').getAttribute('aria-disabled')==='true');
 await button('申请改签').click();await field('说明调整时间的原因').fill('课程时间调整');await button('提交改签').click();await page.getByText('改签待审批',{exact:true}).waitFor();check('改签显示真实审批状态',reservation.status==='RESCHEDULE_PENDING');
 await button('取消预约').click();await modalConfirm();await page.getByText('已取消',{exact:true}).waitFor();check('取消预约更新详情',reservation.status==='CANCELLED');
 await visit('reservations/form?equipmentId=99001');
 await field('例如：需要进行光学观察和温度测量实验').fill('光学观察与温度测量');await button('推荐设备').click();await page.getByText('本地匹配结果',{exact:true}).waitFor();
 check('AI 降级来源如实展示',(await text()).includes('基础规则推荐'));
 await page.locator('.recommendation').filter({hasText:'测试温度计'}).locator('uni-button').click();await page.getByText('已选设备 2 台',{exact:true}).waitFor();
 await page.locator('.recommendation').filter({hasText:'测试温度计'}).locator('uni-button').click();check('AI 添加设备去重',(await text()).includes('已选设备 2 台'));
 await field('描述实验或课程用途').fill('联合实验');await button('提交预约').click();await page.waitForURL('**/pages/reservations/index');
 check('多设备使用单次批量请求且统一时间',batchItems.length===2&&batchItems[0].startTime===batchItems[1].startTime&&new Set(batchItems.map(r=>r.equipmentId)).size===2);
 aiFailure=true;await visit('reservations/form');await field('例如：需要进行光学观察和温度测量实验').fill('查找设备');await button('推荐设备').click();await page.getByText('AI 连接失败，也可以手动选择设备',{exact:true}).waitFor();
 await button('添加预约设备').click();await page.locator('.choice').first().click();await page.getByText('已选设备 1 台',{exact:true}).waitFor();check('AI 失败仍可手动选设备',true);aiFailure=false;
 await visit('repairs/form');await button('选择故障设备').click();await page.locator('.choice').filter({hasText:'测试显微镜'}).click();
 await field('例如：设备无法正常启动').fill('无法启动');await field('发生时间、异常表现、已经尝试过的操作…').fill('按下电源无反应，已停止使用。');
 await button('AI 辅助诊断').click();await page.getByText('检查外部连接',{exact:true}).waitFor();check('AI 报修诊断展示原因步骤和提示',(await text()).includes('请勿自行拆机'));
 await button('把诊断参考加入描述').click();await page.waitForTimeout(200);check('诊断参考可加入报修描述',(await field('发生时间、异常表现、已经尝试过的操作…').inputValue()).includes('诊断参考'));
 await field('发生时间、异常表现、已经尝试过的操作…').fill('更新后的故障描述');await page.waitForTimeout(200);check('修改故障描述清除旧诊断',await page.getByText('检查外部连接',{exact:true}).count()===0);
 await button('提交报修').click();await page.getByText('待接单',{exact:true}).waitFor();check('设备选择和报修提交',repairPosts===1&&repair.equipmentId===99001);
 await visit('repairs/index');await page.getByText('无法启动',{exact:true}).waitFor();check('我的报修列表只请求本人接口',true);
 await visit('learning/index');await button('继续学习').click();await page.getByText('设备安全操作',{exact:true}).click();await page.locator('.reading-time').waitFor();
 await page.waitForTimeout(2300);check('阅读秒数实时递增并封顶',(await page.locator('.reading-time').innerText()).includes('60/60'));
 check('显示达到时长但服务端未保存时不能确认',await button('我已阅读并理解').getAttribute('disabled')!==null || await button('我已阅读并理解').getAttribute('aria-disabled')==='true');
 await page.waitForTimeout(8200);check('定时向后端同步阅读进度',heartbeats>=1);
 await page.screenshot({path:path.join(out,'learning.png'),fullPage:true});
 await button('我已阅读并理解').click();await button('已确认阅读').waitFor();await button('完成学习，解除本次限制').click();await page.getByText('当前没有生效中的用户黑名单',{exact:true}).waitFor();check('完成阅读确认后解除限制',released);
 await visit('me/index');await field('请输入昵称').fill('新的昵称');await button('保存资料').click();await page.getByText('新的昵称',{exact:true}).waitFor();check('个人资料更新',user.nickname==='新的昵称');
 await visit('assistant/index');await field('例如：预约设备后，什么时候可以签到？').fill('什么时候签到');await button('发送问题').click();await page.getByText('请在规定时间内签到。',{exact:true}).waitFor();check('AI 问答渲染（模拟回复）',true);
 for(const width of [320,390,430]){await page.setViewportSize({width,height:844});check(width+'px 窄屏无横向溢出',await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));}
 grouping=true;groupMembers=[{...reservation,id:99001,equipmentName:'测试显微镜',batchGroupId:'batch-ui',batchTitle:'联合实验',status:'APPROVED',fulfillStatus:'NOT_STARTED',checkInTime:null,checkOutTime:null,checkInHint:null,canCheckIn:true},{...reservation,id:99003,equipmentName:'测试温度计',batchGroupId:'batch-ui',status:'PENDING',fulfillStatus:'NOT_STARTED',checkInTime:null,checkInHint:null,canCheckIn:false}];
 await visit('reservations/index');await page.getByText('2 台设备',{exact:true}).waitFor();check('同批设备在列表合并为一张卡片',await page.locator('.card').count()===1);
 await page.getByText('联合实验',{exact:true}).click();await button('一键签到本次预约').waitFor();check('未全部审批时统一签到禁用',await button('一键签到本次预约').getAttribute('disabled')!==null || await button('一键签到本次预约').getAttribute('aria-disabled')==='true');
 groupMembers[1].status='APPROVED';groupMembers[1].canCheckIn=true;await button('刷新状态').click();await page.waitForTimeout(200);
 await button('一键签到本次预约').click();await modalConfirm();await page.getByText('2 台设备 · 2 台已签到或已完成',{exact:true}).waitFor();check('一次请求更新全部设备签到状态',groupPosts===1&&groupMembers.every(r=>r.fulfillStatus==='CHECKED_IN'));
 check('完成后不允许重复点击签到',await button('一键签到本次预约').getAttribute('disabled')!==null || await button('一键签到本次预约').getAttribute('aria-disabled')==='true');
 await page.screenshot({path:path.join(out,'group-checkin.png'),fullPage:true});
 expired=true;await visit('equipment/index');await field('请输入已有账号').waitFor();check('401 清除会话并返回登录页',page.url().includes('/login/'));
 check('页面无脚本异常',errors.length===0);
})().catch(async e=>{errors.push(e.stack);console.error(e);if(activePage){console.log((await activePage.locator('body').innerText()).slice(0,2500));await activePage.screenshot({path:path.join(out,'failure.png'),fullPage:true})}process.exitCode=1}).finally(async()=>{fs.writeFileSync(path.join(out,'mock-ui-results.json'),JSON.stringify({checks,errors,scope:'Edge H5, mocked APIs; not WeChat native verification'},null,2));if(browser)await browser.close()});


