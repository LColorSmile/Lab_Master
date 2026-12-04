// Edge H5 interaction check with isolated API responses; no business database writes.
const {chromium}=require('C:/Users/Administrator/.codex/visualizations/2026/10/18/01a14ed0-dc9d-74e0-aee4-afd9905edd2d/lab-master-verification-20261023/edge-driver/node_modules/playwright-core');
const assert=require('node:assert/strict');
(async()=>{
  const base='http://127.0.0.1:5174';
  const browser=await chromium.launch({channel:'msedge',headless:true});
  const checks=[],errors=[];
  try{
    const ctx=await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true});
    const user={id:1,username:'admin',nickname:'演示管理员',role:'SYS_ADMIN',status:'ACTIVE'};
    const equipment={id:1,name:'测试显微镜',model:'X-1',status:'IDLE',location:'A101'};
    let reservation={id:11,equipmentId:1,equipmentName:equipment.name,userId:4,userName:'演示学生',status:'PENDING',fulfillStatus:'NOT_STARTED',startTime:'2099-01-02 09:00:00',endTime:'2099-01-02 10:00:00',purpose:'实验课'};
    let repair={id:7,equipmentId:1,equipmentName:equipment.name,reporterId:4,reporterName:'演示学生',status:'PENDING',priority:'HIGH',title:'测试设备异常',description:'开机失败',createTime:'2026-11-25 09:00:00'};
    let approved=0,assigned=0,completed=0,allBookings=0,allRepairs=0,calendar=0,groupChanged=0;
    let groupMembers=[];
    await ctx.route(base+'/api/**',async route=>{
      const req=route.request(),url=new URL(req.url()),p=url.pathname.slice(4),method=req.method();
      const body=method==='GET'?{}:req.postDataJSON();let data;
      if(p==='/auth/login')data={token:'admin-test-token',user};
      else if(p==='/auth/profile')data=user;
      else if(p==='/reservation-reminders')data={items:[]};
      else if(p==='/reservations/my/groups')data={records:[],total:0};
      else if(p==='/reservations'&&method==='GET'){allBookings++;data={records:[reservation],total:1}}
      else if(p==='/reservations/11'&&method==='GET')data=reservation;
      else if(p==='/reservations/11/approve'){assert.equal(body.approved,true);approved++;reservation={...reservation,status:'APPROVED',remark:body.remark};data=reservation}
      else if(p==='/reservations/11/group')data=groupMembers;
      else if(p==='/reservations/11/group/reschedule'){groupChanged++;assert(body.newStartTime&&body.newEndTime&&body.reason);groupMembers=groupMembers.map(r=>({...r,status:'RESCHEDULE_PENDING',startTime:body.newStartTime,endTime:body.newEndTime}));data=groupMembers}
      else if(p==='/reservation-rules')data={maxDaysInAdvance:30,maxDurationHours:8,minCancelHours:2};
      else if(p==='/equipment/1')data=equipment;
      else if(p==='/reservations/calendar'){calendar++;data=[reservation]}
      else if(p==='/equipment')data={records:[equipment],total:1};
      else if(p==='/repairs/my')data={records:[],total:0};
      else if(p==='/repairs'&&method==='GET'){allRepairs++;data={records:[repair],total:1}}
      else if(p==='/repairs/7'&&method==='GET')data=repair;
      else if(p==='/repairs/7/assign'){assigned++;repair={...repair,status:'PROCESSING',handlerName:'演示管理员',acceptTime:'2026-11-25 09:30:00'};data=repair}
      else if(p==='/repairs/7/status'){assert.equal(method,'PUT');assert.equal(body.status,'DONE');completed++;repair={...repair,status:'DONE',repairResult:body.result,completeTime:'2026-11-25 10:00:00'};data=repair}
      else throw Error('unexpected '+method+' '+p);
      await route.fulfill({json:{code:200,data}});
    });
    const page=await ctx.newPage();page.on('pageerror',e=>errors.push(e.message));
    const visit=async r=>{await page.goto(base+'/#/pages/'+r);await page.waitForTimeout(350)};
    const button=t=>page.locator('uni-button').filter({hasText:new RegExp('^'+t+'$')});
    const check=(name,ok)=>{assert(ok,name);checks.push(name)};
    await visit('login/index');
    await page.locator('input').first().fill('admin');await page.locator('input').last().fill('Demo123456!');await button('登录').click();
    await page.getByText('让实验更有序',{exact:true}).waitFor();
    await visit('reservations/index');
    await page.getByText('全部预约 / 审批',{exact:true}).click();
    await page.getByText('演示学生',{exact:false}).first().waitFor();
    check('管理员可切换并查看全部预约',allBookings>0);
    await page.locator('.card').filter({hasText:'测试显微镜'}).first().click();
    await button('通过').click();await page.locator('.uni-modal__btn_primary').click();
    await page.getByText('已通过',{exact:true}).first().waitFor();
    check('管理员可在移动端审批预约',approved===1);
    reservation={...reservation,batchGroupId:'demo-group',batchTitle:'联合实验'};
    groupMembers=[reservation,{...reservation,id:12,equipmentId:2,equipmentName:'测试温度计'}];
    await visit('reservations/group?id=11');
    await button('改签本次预约').click();
    await page.locator('textarea').fill('调整实验时段');
    await button('提交改签').click();
    await page.getByText('改签待审批',{exact:true}).first().waitFor();
    check('两台设备统一改签只提交一次批次请求',groupChanged===1);
    await visit('reservations/calendar');
    await page.getByText('预约日历',{exact:true}).first().waitFor();
    check('移动端日历调用占用接口',calendar>0);
    await visit('repairs/index');
    await page.getByText('全部工单 / 处理',{exact:true}).click();
    await page.getByText('测试设备异常',{exact:true}).waitFor();
    check('管理员可切换并查看全部工单',allRepairs>0);
    await page.locator('.card').filter({hasText:'测试设备异常'}).click();
    await button('接单处理').click();await page.locator('.uni-modal__btn_primary').click();
    await button('标记完成').waitFor();check('管理员可在移动端接单',assigned===1);
    await page.locator('textarea').fill('更换保险丝并完成测试');
    await button('标记完成').click();await page.locator('.uni-modal__btn_primary').click();
    await page.getByText('已修复',{exact:true}).waitFor();
    check('管理员可提交维修结果并完工',completed===1&&repair.repairResult==='更换保险丝并完成测试');
    check('无页面脚本异常',errors.length===0);
    console.log(JSON.stringify({checks,errors},null,2));
  }finally{await browser.close()}
})().catch(e=>{console.error(e.stack);process.exit(1)});
