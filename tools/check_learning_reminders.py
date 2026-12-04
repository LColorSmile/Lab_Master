"""真实接口回归。仅写入带唯一前缀的临时用户/文章/预约，finally 清理；课程配置恢复。"""
import json, time, urllib.request, urllib.error, uuid, os, subprocess
from concurrent.futures import ThreadPoolExecutor
from learning_db import sql, ROOT
BASE='http://127.0.0.1:8080/api'
results=[]
def api(method,path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=headers,method=method)
    try:
        with urllib.request.urlopen(req,timeout=30) as response: return json.load(response)
    except urllib.error.HTTPError as e: return {'code':e.code}
def good(method,path,body=None,token=None):
    r=api(method,path,body,token)
    assert r['code']==200, (path,r)
    return r.get('data')
def check(name,value):
    assert value,name
    results.append(name); print('PASS',name,flush=True)
def scalar(s): return int(sql(s))
tag='learning_test_'+uuid.uuid4().hex[:10]
users=[]; articles=[]; bans=[]; reservations=[]; original=None
admin=good('POST','/auth/login',{'username':'admin','password':'123456'})['token']
try:
    original=good('GET','/learning/course',token=admin)
    for i in range(2):
        name=tag+str(i)
        sql(f"INSERT INTO sys_user(username,password,nickname,role,status,deleted,create_time,update_time) SELECT '{name}',password,'学习测试{i}','STUDENT','ACTIVE',0,NOW(),NOW() FROM sys_user WHERE username='admin';")
        users.append(scalar(f"SELECT id FROM sys_user WHERE username='{name}'"))
    first=good('POST','/auth/login',{'username':tag+'0','password':'123456'})
    second=good('POST','/auth/login',{'username':tag+'1','password':'123456'})
    token=first['token']; other=second['token']
    check('ordinary user cannot configure learning',api('PUT','/learning/course',[],token)['code']==403)
    check('unauthenticated requests rejected',api('GET','/learning/my')['code'] in (401,403))
    for i in range(3):
        sql(f"INSERT INTO ai_knowledge(category,title,keywords,content,enabled,deleted,create_time,update_time) VALUES('SAFETY_RULE','{tag}_article{i}','test','学习测试文章：使用前确认设备状态，遵守安全规范，结束后整理现场。',1,0,NOW(),NOW());")
        articles.append(scalar(f"SELECT id FROM ai_knowledge WHERE title='{tag}_article{i}'"))
    good('PUT','/learning/course',[{'knowledgeId':i,'requiredSeconds':60} for i in articles],admin)
    def ban(user,expiry):
        sql(f"INSERT INTO blacklist(type,user_id,reason,expire_time,create_time) VALUES('USER',{user},'{tag}',{expiry},NOW());")
        bid=scalar(f"SELECT MAX(id) FROM blacklist WHERE reason='{tag}'");bans.append(bid);return bid
    permanent=ban(users[0],'NULL'); expired=ban(users[0],'DATE_SUB(NOW(),INTERVAL 1 DAY)'); finite=ban(users[0],'DATE_ADD(NOW(),INTERVAL 7 DAY)')
    foreign=ban(users[1],'DATE_ADD(NOW(),INTERVAL 7 DAY)')
    check('permanent restriction rejected',api('POST',f'/learning/blacklists/{permanent}/start',{},token)['code']==4002)
    check('expired restriction rejected',api('POST',f'/learning/blacklists/{expired}/start',{},token)['code']==4002)
    check('cannot start another users task',api('POST',f'/learning/blacklists/{foreign}/start',{},token)['code']==4002)
    task=good('POST',f'/learning/blacklists/{finite}/start',{},token); tid=task['id']
    check('course snapshots all three articles',len(task['articles'])==3)
    check('start is idempotent',good('POST',f'/learning/blacklists/{finite}/start',{},token)['id']==tid)
    check('other user cannot read task',api('GET',f'/learning/tasks/{tid}',token=other)['code']==4002)
    check('unfinished task cannot release',api('POST',f'/learning/tasks/{tid}/release',{},token)['code']==4002)
    def read(article,action,session=None):return api('POST',f'/learning/tasks/{tid}/articles/{article}',{'action':action,'token':session},token)
    opened=read(articles[0],'open')['data']; session=opened['token']
    check('early confirm rejected',read(articles[0],'confirm',session)['code']==4002)
    check('forged session rejected',read(articles[0],'heartbeat','wrong')['code']==4002)
    renewed=read(articles[1],'open')['data']['token']
    check('older tab cannot accumulate',read(articles[0],'heartbeat',session)['code']==4002)
    sql(f"UPDATE blacklist_learning SET heartbeat_at=DATE_SUB(NOW(),INTERVAL 60 SECOND) WHERE id={tid}")
    check('background gap not credited',read(articles[1],'heartbeat',renewed)['data']['articles'][1]['read_seconds']==0)
    # 移动服务端测试时钟检查边界；Edge 部分另以真实等待验证计时。
    for aid in articles:
        session=read(aid,'open')['data']['token']
        for _ in range(4):
            sql(f"UPDATE blacklist_learning SET heartbeat_at=DATE_SUB(NOW(),INTERVAL 15 SECOND) WHERE id={tid}")
            assert read(aid,'heartbeat',session)['code']==200
        assert read(aid,'confirm',session)['code']==200
    good('POST',f'/learning/tasks/{tid}/release',{},token)
    check('completed learning releases only finite record',scalar(f"SELECT COUNT(*) FROM blacklist WHERE id={finite} AND expire_time<=NOW()")==1 and scalar(f"SELECT COUNT(*) FROM blacklist WHERE id={permanent} AND expire_time IS NULL")==1)
    check('release keeps original expiry audit',scalar(f"SELECT COUNT(*) FROM blacklist_learning WHERE id={tid} AND original_expire_time>NOW() AND released_at IS NOT NULL")==1)
    good('POST',f'/learning/tasks/{tid}/release',{},token);check('repeat release succeeds without duplicate records',scalar(f"SELECT COUNT(*) FROM blacklist_learning WHERE blacklist_id={finite}")==1)
    # 不改变已有设备，只创建独立测试预约。
    eq=scalar("SELECT id FROM equipment WHERE deleted=0 LIMIT 1")
    for minutes,status in [(10,'APPROVED'),(16,'APPROVED'),(8,'CANCELLED'),(9,'PENDING')]:
        sql(f"INSERT INTO reservation(equipment_id,user_id,start_time,end_time,purpose,status,fulfill_status,violation_counted,deleted,create_time,update_time) VALUES({eq},{users[0]},DATE_ADD(NOW(),INTERVAL {minutes} MINUTE),DATE_ADD(NOW(),INTERVAL 1 HOUR),'{tag}','{status}','NOT_STARTED',0,0,NOW(),NOW());")
        reservations.append(scalar(f"SELECT MAX(id) FROM reservation WHERE purpose='{tag}'"))
    rid=reservations[0]; listed=good('GET','/reservation-reminders',token=token)['items']
    check('only approved within 15 minutes is reminded',[r['id'] for r in listed]==[rid])
    check('reminders isolated by owner',good('GET','/reservation-reminders',token=other)['items']==[])
    with ThreadPoolExecutor(max_workers=2) as pool:
        claims=list(pool.map(lambda _:good('POST',f'/reservation-reminders/{rid}/claim',{},token),range(2)))
    check('concurrent tabs only one claims',sum(c['claimed'] for c in claims)==1)
    claim=next(c for c in claims if c['claimed'])
    good('POST',f'/reservation-reminders/{rid}/ack',{'token':claim['token']},other)
    check('other user cannot acknowledge reminder',scalar(f"SELECT COUNT(*) FROM reservation_reminder WHERE reservation_id={rid} AND acknowledged_at IS NULL")==1)
    good('POST',f'/reservation-reminders/{rid}/ack',{'token':claim['token']},token)
    check('acknowledged reminder not reclaimed',not good('POST',f'/reservation-reminders/{rid}/claim',{},token)['claimed'])
    sql(f"UPDATE reservation SET start_time=DATE_ADD(start_time,INTERVAL 1 MINUTE) WHERE id={rid}")
    check('reschedule creates new reminder',good('POST',f'/reservation-reminders/{rid}/claim',{},token)['claimed'])
    sql(f"UPDATE reservation SET status='CANCELLED' WHERE id={rid}")
    check('cancel stops reminder',not good('POST',f'/reservation-reminders/{rid}/claim',{},token)['claimed'])
    sql(f"UPDATE reservation SET status='APPROVED',fulfill_status='CHECKED_IN',check_in_time=NOW() WHERE id={rid}")
    check('checkin stops reminder',good('GET','/reservation-reminders',token=token)['items']==[])
    # 真实浏览器使用新的有限期任务，无需改动现有业务账号。
    sql(f"DELETE FROM blacklist WHERE id={permanent}")
    uiBan=ban(users[0],'DATE_ADD(NOW(),INTERVAL 7 DAY)')
    sql(f"UPDATE reservation SET fulfill_status='NOT_STARTED',check_in_time=NULL,start_time=DATE_ADD(NOW(),INTERVAL 12 MINUTE) WHERE id={rid}")
    fixture={'login':first,'adminToken':admin,'ban':uiBan,'articles':articles,'reservation':rid}
    fixturePath=ROOT/'tools/_learning-fixture.json';fixturePath.write_text(json.dumps(fixture),encoding='utf-8')
    subprocess.run([r'D:\node.js\node.exe',str(ROOT/'tools/check_learning_edge.cjs')],check=True)
finally:
    if original is not None:
        restore=[{'knowledgeId':c['knowledge_id'],'requiredSeconds':c['required_seconds']} for c in original]
        if restore: good('PUT','/learning/course',restore,admin)
        else: sql('DELETE FROM learning_course')
    if users:
        ids=','.join(map(str,users))
        sql(f"DELETE a FROM blacklist_learning_article a JOIN blacklist_learning t ON t.id=a.task_id WHERE t.user_id IN ({ids}); DELETE FROM blacklist_learning WHERE user_id IN ({ids}); DELETE FROM reservation_reminder WHERE user_id IN ({ids}); DELETE FROM blacklist WHERE user_id IN ({ids}); DELETE FROM reservation WHERE user_id IN ({ids}); DELETE FROM audit_log WHERE user_id IN ({ids}); DELETE FROM sys_user WHERE id IN ({ids});")
    if articles:sql('DELETE FROM ai_knowledge WHERE id IN ('+','.join(map(str,articles))+')')
    (ROOT/'tools/_learning-fixture.json').unlink(missing_ok=True)
    (ROOT/'tools/_learning-api-results.json').write_text(json.dumps({'passed':len(results),'checks':results},ensure_ascii=False,indent=2),encoding='utf-8')
    print('Temporary fixtures cleaned; original course restored.',flush=True)
