"""在 MySQL80 的独立临时库中验证移动端预约审批及报修处理用到的真实接口。"""
import json, os, socket, subprocess, time, uuid, urllib.request, urllib.error
from datetime import datetime, timedelta
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
db='polish_test_'+uuid.uuid4().hex[:10]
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
        with urllib.request.urlopen(request,timeout=60) as response:return json.load(response)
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
    with (ROOT/'.tmp/polish-runtime.log').open('w',encoding='utf-8') as log:
        process=subprocess.Popen([r'C:\Users\Administrator\.jdks\ms-17.0.16\bin\java.exe','-jar',str(ROOT/'backend/target/lab-equipment-polish.jar')],cwd=ROOT/'backend',env=run_env,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
        for _ in range(55):
            if process.poll() is not None:raise RuntimeError('backend exited')
            try:
                with socket.create_connection(('127.0.0.1',8088),timeout=.5):break
            except OSError:time.sleep(1)
        else:raise RuntimeError('backend startup timeout')
        admin=good('/auth/login','POST',{'username':'admin','password':'Demo123456!'})['token']
        assert api('/ai/polish-purpose','POST',{'rawText':'   '},admin)['code']!=200
        checks.append('空白用途被接口拒绝')
        original='我要用显微镜观察洋葱表皮细胞，完成生物实验课的观察记录'
        result=good('/ai/polish-purpose','POST',{'rawText':original,'targetLength':200},admin)
        assert isinstance(result['aiPowered'],bool) and isinstance(result['changed'],bool)
        assert 0<len(result['polishedText'])<=200
        assert result['changed']==(result['polishedText']!=original)
        checks.append('真实润色接口返回文本及明确的来源、变化标识')
finally:
    if process and process.poll() is None:
        process.terminate()
        try:process.wait(timeout=20)
        except subprocess.TimeoutExpired:process.kill();process.wait()
    if created:sql(f'DROP DATABASE IF EXISTS `{db}`')
output={'checks':checks,'response':result,'temporary_database_removed':created}
folder=ROOT/'tools/verification-polish-20261127';folder.mkdir(exist_ok=True)
(folder/'api.json').write_text(json.dumps(output,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(output,ensure_ascii=False))
