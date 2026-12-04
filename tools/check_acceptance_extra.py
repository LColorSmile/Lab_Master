from concurrent.futures import ThreadPoolExecutor
import subprocess,time,json

def run(good,api,sql,student,admin,reservations,checks,mysql,env,db):
    teacher=good('/auth/login','POST',{'username':'teacher','password':'Demo123456!'})['token']
    ids=','.join(str(r['id']) for r in reservations)
    rid=reservations[0]['id']
    sql(f"UPDATE reservation SET start_time=DATE_ADD(NOW(),INTERVAL 5 MINUTE),end_time=DATE_ADD(NOW(),INTERVAL 65 MINUTE) WHERE id IN ({ids})")
    assert api(f'/reservations/{rid}/group/check-in','POST',{},teacher)['code']!=200
    checks.append('其他用户不能签到本人的预约批次')
    upcoming=good('/reservation-reminders',token=student)['items']
    assert len(upcoming)==2
    assert good('/reservation-reminders',token=teacher)['items']==[]
    checks.append('预约开始前15分钟提醒且按用户隔离')
    with ThreadPoolExecutor(max_workers=2) as pool:
        claims=list(pool.map(lambda _:good(f'/reservation-reminders/{rid}/claim','POST',{},student),range(2)))
    assert sum(c['claimed'] for c in claims)==1
    claim=next(c for c in claims if c['claimed'])
    good(f'/reservation-reminders/{rid}/ack','POST',{'token':claim['token']},student)
    assert not good(f'/reservation-reminders/{rid}/claim','POST',{},student)['claimed']
    checks.append('并发页面只显示一次提醒，确认后不会重复认领')
    sql(f"UPDATE reservation SET status='PENDING' WHERE id={reservations[1]['id']}")
    assert api(f'/reservations/{rid}/group/check-in','POST',{},student)['code']!=200
    assert sql(f'SELECT COUNT(*) FROM reservation WHERE id IN ({ids}) AND check_in_time IS NOT NULL')=='0'
    checks.append('批次有未审批成员时全部禁止签到且无部分写入')
    sql(f"UPDATE reservation SET status='APPROVED' WHERE id={reservations[1]['id']}")
    signed=good(f'/reservations/{rid}/group/check-in','POST',{},student)
    assert len(signed)==2 and all(r['fulfillStatus']=='CHECKED_IN' for r in signed)
    assert signed[0]['checkInTime']==signed[1]['checkInTime']
    assert [r['checkInTime'] for r in good(f'/reservations/{rid}/group/check-in','POST',{},student)]==[r['checkInTime'] for r in signed]
    checks.append('一次签到两台设备并保持相同时间，重试不重复签到')
    assert good('/reservation-reminders',token=student)['items']==[]
    checks.append('签到后预约退出提醒列表')
    for r in signed:assert good(f"/reservations/{r['id']}/check-out",'POST',{},student)['fulfillStatus']=='COMPLETED'
    checks.append('批次成员可正常签退完成履约')
    # 只在本轮临时库构造并发场景，暂持设备行锁让两次完工请求同时等待。
    repairs=[good('/repairs','POST',{'equipmentId':5,'title':f'并发验收{i}','description':'临时测试','priority':'LOW'},student) for i in range(2)]
    for repair in repairs:good(f"/repairs/{repair['id']}/assign",'POST',{},admin)
    lock=subprocess.Popen([mysql,'-h','127.0.0.1','-P','3306','-u','root',db,'-e','START TRANSACTION; SELECT id FROM equipment WHERE id=5 FOR UPDATE; SELECT SLEEP(4); COMMIT;'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try:
        time.sleep(.7)
        with ThreadPoolExecutor(max_workers=2) as pool:
            results=list(pool.map(lambda r:good(f"/repairs/{r['id']}/status",'PUT',{'status':'DONE','result':'并发维修完成'},admin),repairs))
        assert all(r['status']=='DONE' for r in results)
    finally:lock.wait(timeout=10)
    equipment=good('/equipment/5',token=student)
    assert equipment['status']=='IDLE','并发完工后仍处于故障状态：'+equipment['status']
    checks.append('同设备两张工单同时完成后正确恢复可预约')
    # 学习测试仅调整临时库心跳时间，验证服务端计时边界；不是实际阅读耗时。
    sql("INSERT INTO blacklist(type,user_id,reason,expire_time,create_time) VALUES('USER',4,'验收永久限制',NULL,NOW())")
    permanent=int(sql('SELECT MAX(id) FROM blacklist'))
    assert api(f'/learning/blacklists/{permanent}/start','POST',{},student)['code']!=200
    checks.append('永久黑名单不能通过学习解除')
    sql("INSERT INTO blacklist(type,user_id,reason,expire_time,create_time) VALUES('USER',4,'验收限期限制',DATE_ADD(NOW(),INTERVAL 7 DAY),NOW())")
    finite=int(sql('SELECT MAX(id) FROM blacklist'))
    task=good(f'/learning/blacklists/{finite}/start','POST',{},student);tid=task['id']
    assert len(task['articles'])==3
    assert api(f'/learning/tasks/{tid}','GET',token=teacher)['code']!=200
    assert api(f'/learning/tasks/{tid}/release','POST',{},student)['code']!=200
    checks.append('学习任务包含三篇文章，隔离他人访问并拒绝提前解除')
    for article in task['articles']:
        aid=article['knowledge_id'];url=f'/learning/tasks/{tid}/articles/{aid}'
        session=good(url,'POST',{'action':'open'},student)['token']
        assert api(url,'POST',{'action':'confirm','token':session},student)['code']!=200
        assert api(url,'POST',{'action':'heartbeat','token':'wrong'},student)['code']!=200
        for _ in range(4):
            sql(f'UPDATE blacklist_learning SET heartbeat_at=DATE_SUB(NOW(),INTERVAL 15 SECOND) WHERE id={tid}')
            good(url,'POST',{'action':'heartbeat','token':session},student)
        good(url,'POST',{'action':'confirm','token':session},student)
    checks.append('阅读未达标不能确认、伪造心跳无效、服务端累计达标后可确认')
    good(f'/learning/tasks/{tid}/release','POST',{},student)
    assert sql(f'SELECT COUNT(*) FROM blacklist WHERE id={finite} AND expire_time<=NOW()')=='1'
    assert sql(f'SELECT COUNT(*) FROM blacklist WHERE id={permanent} AND expire_time IS NULL')=='1'
    checks.append('完成学习只解除对应有限期黑名单，不解除永久限制')
    sql(f'UPDATE blacklist SET expire_time=NOW() WHERE id={permanent}')
