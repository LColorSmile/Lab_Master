"""在 MySQL80 的独立临时库中验证移动端预约审批及报修处理用到的真实接口。"""
import json, os, socket, subprocess, time, uuid, urllib.request, urllib.error
from datetime import datetime, timedelta
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
db='mobile_flow_test_'+uuid.uuid4().hex[:10]
password=os.environ.get('LAB_DB_PASSWORD')
if not password:
    for line in (ROOT/'backend/.secrets/local-secrets.yml').read_text(encoding='utf-8').splitlines():
        if line.startswith('    password: '): password=json.loads(line.split(':',1)[1].strip())
assert password
env=dict(os.environ,MYSQL_PWD=password)
mysql=r'D:\Study Project\mysql\software\bin\mysql.exe'
checks=[];process=None;created=False
def sql(query):
    args=[mysql,'-h','127.0.0.1','-P','3306','-u','root','--default-character-set=utf8mb4','--batch','--skip-column-names']
    if created and 'DROP DATABASE' not in query:args.append(db)
    result=subprocess.run(args,input=query,encoding='utf-8',capture_output=True,env=env)
    if result.returncode:raise RuntimeError(result.stderr.replace(password,'[redacted]'))
    return result.stdout.strip()
def api(path,method='GET',data=None,token=''):
    request=urllib.request.Request('http://127.0.0.1:8088/api'+path,method=method,data=None if data is None else json.dumps(data).encode(),headers={'Content-Type':'application/json','Authorization':'Bearer '+token})
    try:
        with urllib.request.urlopen(request,timeout=15) as response:return json.load(response)
    except urllib.error.HTTPError as error:return {'code':error.code}
def good(path,method='GET',data=None,token=''):
    result=api(path,method,data,token)
    assert result['code']==200,(path,result.get('message'))
    return result.get('data')
try:
    assert sql(f"SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='{db}'")=='0'
    sql((ROOT/'分享包/lab-master/database/init-demo.sql').read_text(encoding='utf-8').replace('lab_equipment_demo',db))
    created=True
    sql('UPDATE reservation_rules SET enable_auto_approve=0,max_daily_per_user=10 WHERE id=1;')
    run_env=dict(os.environ,LAB_DB_PASSWORD=password,LAB_DB_USER='root',LAB_JWT_SECRET=uuid.uuid4().hex*2,SPRING_PROFILES_ACTIVE='demo',SPRING_DATASOURCE_URL=f'jdbc:mysql://127.0.0.1:3306/{db}?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true',SERVER_PORT='8088',SERVER_ADDRESS='127.0.0.1')
    with (ROOT/'.tmp/mobile-admin-runtime.log').open('w',encoding='utf-8') as log:
        process=subprocess.Popen([r'C:\Users\Administrator\.jdks\ms-17.0.16\bin\java.exe','-jar',str(ROOT/'backend/target/lab-equipment-1.0.0.jar')],cwd=ROOT/'backend',env=run_env,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
        for _ in range(55):
            if process.poll() is not None:raise RuntimeError('backend exited')
            try:
                with socket.create_connection(('127.0.0.1',8088),timeout=.5):break
            except OSError:time.sleep(1)
        else:raise RuntimeError('backend startup timeout')
        student=good('/auth/login','POST',{'username':'student','password':'Demo123456!'})['token']
        admin=good('/auth/login','POST',{'username':'admin','password':'Demo123456!'})['token']
        start=(datetime.now()+timedelta(days=2)).replace(hour=14,minute=0,second=0,microsecond=0)
        end=start+timedelta(hours=1)
        fmt=lambda d:d.strftime('%Y-%m-%d %H:%M:%S')
        reservations=good('/reservations/batch','POST',{'batchTitle':'移动端预约验证','reservations':[{'equipmentId':e,'startTime':fmt(start),'endTime':fmt(end),'purpose':'移动端流程验证'} for e in (1,2)]},student)
        assert len(reservations)==2 and all(r['status']=='PENDING' for r in reservations);checks.append('学生一次预约两台设备并进入待审批')
        group=good('/reservations/my/groups?page=1&size=10',token=student)
        assert group['total']==1 and len(group['records'][0]['batchItems'])==2;checks.append('移动端我的预约显示完整批次')
        all_page=good('/reservations?page=1&size=10&status=PENDING',token=admin)
        assert all_page['total']==2;checks.append('管理员全部预约筛选可见两条待审批记录')
        assert api(f"/reservations/{reservations[0]['id']}/approve",'POST',{'approved':True},student)['code']==403;checks.append('学生无法审批预约')
        for item in reservations:good(f"/reservations/{item['id']}/approve",'POST',{'approved':True,'remark':'同意'},admin)
        assert all(r['status']=='APPROVED' for r in good(f"/reservations/{reservations[0]['id']}/group",token=student));checks.append('管理员审批后学生可见批次状态')
        calendar=good('/reservations/calendar?start='+fmt(start.replace(day=1)).replace(' ','%20')+'&end='+fmt(end+timedelta(days=1)).replace(' ','%20'),token=student)
        assert len(calendar)>=2;checks.append('移动端预约日历接口返回占用记录')
        repair=good('/repairs','POST',{'equipmentId':1,'title':'移动端测试故障','description':'启动异常','priority':'HIGH'},student)
        rid=repair['id'];assert rid;checks.append('学生提交报修')
        assert good('/repairs/my?page=1&size=10',token=student)['total']==1;checks.append('学生我的报修可查')
        assert good('/repairs?page=1&size=10&status=PENDING&priority=HIGH',token=admin)['total']==1;checks.append('管理员全部工单筛选可见待处理故障')
        second=good('/repairs','POST',{'equipmentId':1,'title':'同设备第二个故障','description':'运行异常','priority':'MEDIUM'},student)
        assert api(f'/repairs/{rid}/assign','POST',{},student)['code']==403;checks.append('学生不能接单')
        assigned=good(f'/repairs/{rid}/assign','POST',{},admin)
        assert assigned['status']=='PROCESSING' and assigned['handlerId'];checks.append('管理员接单并记录处理人')
        done=good(f'/repairs/{rid}/status','PUT',{'status':'DONE','result':'已完成检修'},admin)
        assert done['status']=='DONE' and done['repairResult']=='已完成检修';checks.append('管理员填写维修结果并完工')
        assert good(f'/repairs/{rid}',token=student)['status']=='DONE';checks.append('学生报修详情看到最新状态')
        assert good('/equipment/1',token=student)['status']=='FAULT';checks.append('同设备仍有待修工单时保持故障状态')
        good(f"/repairs/{second['id']}/assign",'POST',{},admin)
        good(f"/repairs/{second['id']}/status",'PUT',{'status':'DONE','result':'第二处故障已修复'},admin)
        assert good('/equipment/1',token=student)['status']=='IDLE';checks.append('维修完成后设备恢复可预约')
        from check_acceptance_extra import run
        run(good,api,sql,student,admin,reservations,checks,mysql,env,db)
        ui_env=dict(os.environ,REPAIR_ID=str(rid))
        subprocess.run([r"D:\node.js\node.exe",str(ROOT/"tools/check_acceptance_edge.cjs")],cwd=ROOT,env=ui_env,check=True)
finally:
    if process and process.poll() is None:
        process.terminate()
        try:process.wait(timeout=20)
        except subprocess.TimeoutExpired:process.kill();process.wait()
    if created:sql(f'DROP DATABASE IF EXISTS `{db}`')
(ROOT/"tools/verification-acceptance-20261127/api-results.json").write_text(json.dumps({"checks":checks,"temporary_database_removed":created},ensure_ascii=False,indent=2),encoding="utf-8")
print(json.dumps({'checks':checks,'temporary_database_removed':created},ensure_ascii=False))



