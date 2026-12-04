"""原 MySQL80 上创建独立临时用户和预约验证整批签到，finally 删除全部测试数据。"""
import json, os, uuid, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from learning_db import sql

base=os.environ.get('LAB_TEST_API','http://127.0.0.1:8081/api')
tag='group_test_'+uuid.uuid4().hex[:10]
checks=[]; users=[]; token=''
def api(path,body=None,auth=None):
    headers={'Content-Type':'application/json','Authorization':'Bearer '+(token if auth is None else auth)}
    req=urllib.request.Request(base+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
    try:
        with urllib.request.urlopen(req,timeout=20) as response:return json.load(response)
    except urllib.error.HTTPError as e:return {'code':e.code}
def good(path,body=None,auth=None):
    data=api(path,body,auth);assert data['code']==200,(path,data);return data['data']
def check(name,condition):
    assert condition,name
    checks.append(name);print('PASS '+name,flush=True)
try:
    for i in range(2):
        name=tag+str(i)
        sql(f"INSERT INTO sys_user(username,password,nickname,role,status,deleted,create_time,update_time) SELECT '{name}',password,'批次测试','STUDENT','ACTIVE',0,NOW(),NOW() FROM sys_user WHERE username='zhangsan' AND deleted=0;")
        users.append(int(sql(f"SELECT id FROM sys_user WHERE username='{name}'")))
    token=good('/auth/login',{'username':tag+'0','password':os.environ.get('LAB_TEST_PASSWORD','123456')})['token']
    other=good('/auth/login',{'username':tag+'1','password':os.environ.get('LAB_TEST_PASSWORD','123456')})['token']
    equipment=int(sql('SELECT id FROM equipment WHERE deleted=0 LIMIT 1'))
    for group in ["'"+tag+"'","'"+tag+"'",'NULL']:
        sql(f"INSERT INTO reservation(equipment_id,user_id,start_time,end_time,purpose,status,batch_group_id,fulfill_status,deleted,create_time,update_time) VALUES({equipment},{users[0]},DATE_ADD(NOW(),INTERVAL 1 MINUTE),DATE_ADD(NOW(),INTERVAL 1 HOUR),'{tag}','APPROVED',{group},'NOT_STARTED',0,NOW(),NOW());")
    ids=list(map(int,sql(f"SELECT id FROM reservation WHERE user_id={users[0]} ORDER BY id").splitlines()))
    first,second,single=ids
    page=good('/reservations/my/groups?page=1&size=1')
    check('分页按两次预约计数，而不是三台设备',page['total']==2 and len(page['records'])==1)
    next_page=good('/reservations/my/groups?page=2&size=1')
    batch=next((r for r in page['records']+next_page['records'] if r.get('batchGroupId')),None)
    check('跨页仍包含同一批次完整明细',batch and len(batch['batchItems'])==2)
    check('批次查询仅返回本人预约',good('/reservations/my/groups',auth=other)['total']==0)
    check('他人不能查看批次',api(f'/reservations/{first}/group',auth=other)['code']==403)
    check('他人不能统一签到',api(f'/reservations/{first}/group/check-in',{},other)['code']==403)
    sql(f"UPDATE reservation SET start_time=DATE_ADD(NOW(),INTERVAL 1 DAY),end_time=DATE_ADD(NOW(),INTERVAL 25 HOUR) WHERE id={second}")
    check('任一设备未到时间则整批拒绝',api(f'/reservations/{first}/group/check-in',{})['code']!=200)
    check('失败没有部分签到',sql(f"SELECT COUNT(*) FROM reservation WHERE user_id={users[0]} AND check_in_time IS NOT NULL")=='0')
    sql(f"UPDATE reservation SET start_time=DATE_ADD(NOW(),INTERVAL 1 MINUTE),end_time=DATE_ADD(NOW(),INTERVAL 1 HOUR),status='PENDING' WHERE id={second}")
    check('待审批设备阻止整批签到',api(f'/reservations/{first}/group/check-in',{})['code']!=200)
    check('状态筛选保留完整批次',len(good('/reservations/my/groups?status=PENDING')['records'][0]['batchItems'])==2)
    sql(f"UPDATE reservation SET status='APPROVED' WHERE id={second}")
    with ThreadPoolExecutor(max_workers=2) as pool:
        results=list(pool.map(lambda _:api(f'/reservations/{first}/group/check-in',{}),range(2)))
    check('并发重复签到均幂等成功',all(r['code']==200 for r in results))
    members=good(f'/reservations/{first}/group')
    check('整批设备签到成功且时间一致',all(r['fulfillStatus']=='CHECKED_IN' for r in members) and len(set(r['checkInTime'] for r in members))==1)
    check('不会签到其他预约',sql(f'SELECT check_in_time IS NULL FROM reservation WHERE id={single}')=='1')
    again=good(f'/reservations/{second}/group/check-in',{})
    check('从批次任一设备重试不重置时间',[r['checkInTime'] for r in again]==[r['checkInTime'] for r in members])
    sql(f"UPDATE reservation SET check_in_time=NULL,fulfill_status='NOT_STARTED',status='CANCELLED' WHERE id={second}")
    check('已关闭记录不补签',next(r for r in good(f'/reservations/{first}/group/check-in',{}) if r['id']==second).get('checkInTime') is None)
    sql(f"UPDATE reservation SET status='APPROVED',fulfill_status='VIOLATED' WHERE id={second}")
    check('违约设备不能通过批次绕过',api(f'/reservations/{first}/group/check-in',{})['code']!=200)
finally:
    if users:
        values=','.join(map(str,users))
        sql(f'DELETE FROM reservation_reminder WHERE user_id IN ({values}); DELETE FROM reservation WHERE user_id IN ({values}); DELETE FROM sys_user WHERE id IN ({values});')
        check('临时用户与预约全部清理',sql(f"SELECT (SELECT COUNT(*) FROM sys_user WHERE username LIKE '{tag}%')+(SELECT COUNT(*) FROM reservation WHERE purpose='{tag}')")=='0')
    out=Path(__file__).parent/'verification-group-20261125';out.mkdir(exist_ok=True)
    (out/'api-results.json').write_text(json.dumps({'checks':checks},ensure_ascii=False,indent=2),encoding='utf-8')
