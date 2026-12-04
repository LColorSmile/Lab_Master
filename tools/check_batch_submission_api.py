"""在 MySQL80 的独立临时库中验证移动端预约审批及报修处理用到的真实接口。"""
import json, os, socket, subprocess, time, uuid, urllib.request, urllib.error
from datetime import datetime, timedelta
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
db='batch_submission_test_'+uuid.uuid4().hex[:10]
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
    with (ROOT/'.tmp/batch-submission-runtime.log').open('w',encoding='utf-8') as log:
        process=subprocess.Popen([r'C:\Users\Administrator\.jdks\ms-17.0.16\bin\java.exe','-jar',str(ROOT/'backend/target/lab-equipment-1.0.0.jar')],cwd=ROOT/'backend',env=run_env,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
        for _ in range(55):
            if process.poll() is not None:raise RuntimeError('backend exited')
            try:
                with socket.create_connection(('127.0.0.1',8088),timeout=.5):break
            except OSError:time.sleep(1)
        else:raise RuntimeError('backend startup timeout')
        admin=good('/auth/login','POST',{'username':'admin','password':'Demo123456!'})['token']
        start=(datetime.now()+timedelta(days=1)).replace(hour=14,minute=0,second=0,microsecond=0)
        fmt=lambda d:d.strftime('%Y-%m-%d %H:%M:%S')
        def body(second_start=None,second_equipment=2):
            return {'batchTitle':'批量失败回滚检查','reservations':[
                {'equipmentId':1,'startTime':fmt(start),'endTime':fmt(start+timedelta(hours=1)),'purpose':'临时验证'},
                {'equipmentId':second_equipment,'startTime':fmt(second_start or start),'endTime':fmt((second_start or start)+timedelta(hours=1)),'purpose':'临时验证'}]}
        def rejected(payload,label):
            result=api('/reservations/batch','POST',payload,admin)
            assert result['code']!=200,label
            assert sql('SELECT COUNT(*) FROM reservation')=='0',label+'留下了部分预约'
            checks.append(label)
        rejected(body(datetime.now()-timedelta(hours=1)),'第二条开始时间已过：整批拒绝且第一条回滚')
        sql("UPDATE equipment SET status='FAULT' WHERE id=2")
        rejected(body(),'第二台设备故障：整批拒绝且无部分预约')
        sql("UPDATE equipment SET status='IDLE' WHERE id=2")
        rejected(body(second_equipment=1),'同批次同设备时段重叠：整批回滚')
        sql('UPDATE reservation_rules SET max_daily_per_user=1 WHERE id=1')
        rejected(body(),'第二条超过每日额度：第一条也回滚')
        sql('UPDATE reservation_rules SET max_daily_per_user=10 WHERE id=1')
        subprocess.run([r'D:\node.js\node.exe',str(ROOT/'tools/check_batch_submission_edge.cjs')],env=dict(os.environ,BATCH_REAL='1'),cwd=ROOT,check=True)
        assert sql('SELECT COUNT(*) FROM reservation')=='2'
        assert sql('SELECT COUNT(DISTINCT batch_group_id) FROM reservation')=='1'
        checks.append('网页真实批量成功后仅保存2条同批次预约，后续冲突重试未新增记录')
finally:
    if process and process.poll() is None:
        process.terminate()
        try:process.wait(timeout=20)
        except subprocess.TimeoutExpired:process.kill();process.wait()
    if created:sql(f'DROP DATABASE IF EXISTS `{db}`')
result={'checks':checks,'temporary_database_removed':created}
(ROOT/'tools/verification-batch-20261127/api.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(result,ensure_ascii=False))
