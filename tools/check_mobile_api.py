"""移动端所依赖的真实接口只读检查。不会创建预约、报修、学习任务或调用 AI。"""
import json, os, re, urllib.request, urllib.error
from pathlib import Path
from learning_db import sql

BASE = os.environ.get('LAB_TEST_API', 'http://127.0.0.1:8080/api')
OUT = Path(__file__).parent / 'verification-mobile-20261124'
results = []
token = ''

def api(path, data=None):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    req=urllib.request.Request(BASE+path,data=None if data is None else json.dumps(data).encode(),headers=headers)
    with urllib.request.urlopen(req,timeout=20) as response: body=json.load(response)
    assert body['code']==200, path+': '+str(body.get('message'))
    return body.get('data')

def check(name, valid):
    assert valid, name
    results.append(name)
    print('PASS '+name,flush=True)

try:
    db=sql('SELECT VERSION(),@@port,DATABASE(),@@datadir;').split('\t')
    normalized_dir=re.sub(r'/+', '/', db[3].replace('\\','/')).lower()
    check('连接 MySQL 8 / 3306 / lab_equipment 原数据目录',db[0].startswith('8.') and db[1]=='3306' and db[2]=='lab_equipment' and normalized_dir.rstrip('/')=='d:/study project/mysql/software/data')
    auth=api('/auth/login',{'username':os.environ.get('LAB_TEST_USERNAME','zhangsan'),'password':os.environ.get('LAB_TEST_PASSWORD','123456')})
    token=auth['token']
    check('普通账号登录返回令牌及角色',auth['user']['role'] in ['STUDENT','TEACHER'])
    profile=api('/auth/profile');check('个人资料与当前账号一致',profile['id']==auth['user']['id'])
    check('设备分类接口',isinstance(api('/equipment/categories'),list))
    equipment=api('/equipment?page=1&size=12');check('设备分页结构',isinstance(equipment['records'],list) and 'total' in equipment)
    if equipment['records']:
        detail=api('/equipment/'+str(equipment['records'][0]['id']));check('设备详情字段',all(k in detail for k in ['id','name','status']))
    reservations=api('/reservations/my?page=1&size=12');check('我的预约归属隔离',all(r['userId']==profile['id'] for r in reservations['records']))
    if reservations['records']:
        detail=api('/reservations/'+str(reservations['records'][0]['id']));check('预约详情履约字段',all(k in detail for k in ['canCheckIn','canCheckOut','status']))
    repairs=api('/repairs/my?page=1&size=12');check('我的报修归属隔离',all(r['reporterId']==profile['id'] for r in repairs['records']))
    if repairs['records']:
        detail=api('/repairs/'+str(repairs['records'][0]['id']));check('报修详情字段',all(k in detail for k in ['id','status','title']))
    check('预约规则可读取',api('/reservation-rules')['maxDaysInAdvance']>0)
    check('本人学习限制列表',isinstance(api('/learning/my'),list))
    reminder=api('/reservation-reminders');check('预约预警返回 15 分钟窗口',reminder['advanceMinutes']==15 and isinstance(reminder['items'],list))
finally:
    OUT.mkdir(exist_ok=True)
    (OUT/'real-api-results.json').write_text(json.dumps({'checks':results,'scope':'Existing MySQL80; login and read-only API checks; no booking/repair/learning writes or AI calls'},ensure_ascii=False,indent=2),encoding='utf-8')
