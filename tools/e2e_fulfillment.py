# -*- coding: utf-8 -*-
"""
预约履约（签到 / 签退）+ 违约自动拉黑 —— 端到端验证脚本

覆盖：
 1. 黑名单规则读写（默认值、SYS_ADMIN 可改）
 2. 签到时间窗：窗口外拒绝、窗口内通过、重复签到拒绝
 3. 签退：提前签退通过、重复签退拒绝
 4. 违约判定：超时未签到由定时任务置为 VIOLATED
 5. 自动拉黑：第 4 次违约触发，期限取规则配置，created_by 为空（系统自动）
 6. 被自动拉黑后无法再预约

运行：python tools/e2e_fulfillment.py
结果写入 tools/_e2e_fulfill_out.txt
"""
import http.client
import json
import os
import subprocess
import time
from datetime import datetime, timedelta

HOST, PORT = '127.0.0.1', 8080
MYSQL = r"D:\Study Project\mysql\software\bin\mysql.exe"
def local_db_password():
    secrets_file = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                '..', 'backend', '.secrets', 'local-secrets.yml')
    if os.path.exists(secrets_file):
        with open(secrets_file, encoding='utf-8') as f:
            for line in f:
                if line.startswith('    password: '):
                    return json.loads(line.split(':', 1)[1].strip())
    raise RuntimeError('Set LAB_DB_PASSWORD or provide backend/.secrets/local-secrets.yml')

PWD = os.environ.get('LAB_DB_PASSWORD') or local_db_password()
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '_e2e_fulfill_out.txt')

lines = []


def log(msg):
    lines.append(str(msg))


def flush():
    with open(OUT, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))


def is_ok(s, d):
    """业务成功判定：HTTP 200 且 body.code 为 200（后端异常常以 HTTP 200 + code 非 200 返回）"""
    if s != 200:
        return False
    if isinstance(d, dict) and 'code' in d:
        return d.get('code') == 200
    return True


def data_of(d):
    """后端统一包装 {code, message, data}，取业务数据；无包装时原样返回"""
    if isinstance(d, dict) and 'data' in d:
        return d.get('data')
    return d


def req(method, path, body=None, token=None):
    conn = http.client.HTTPConnection(HOST, PORT, timeout=20)
    headers = {'Content-Type': 'application/json; charset=utf-8'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    payload = json.dumps(body, ensure_ascii=False).encode('utf-8') if body is not None else None
    conn.request(method, path, body=payload, headers=headers)
    r = conn.getresponse()
    raw = r.read().decode('utf-8', 'ignore')
    try:
        data = json.loads(raw)
    except Exception:
        data = raw
    conn.close()
    return r.status, data


def sql(query):
    p = subprocess.run(
        [MYSQL, '-uroot', '-p' + PWD, 'lab_equipment', '-N', '--default-character-set=utf8mb4', '-e', query],
        capture_output=True, text=True, encoding='utf-8', errors='ignore')
    return (p.stdout or '').strip()


def wait_ready(timeout=150):
    for _ in range(timeout):
        try:
            c = http.client.HTTPConnection(HOST, PORT, timeout=3)
            c.request('GET', '/api/blacklist-rules')
            c.getresponse().read()
            c.close()
            return True
        except Exception:
            time.sleep(1)
    return False


def login(u, p):
    s, d = req('POST', '/api/auth/login', {'username': u, 'password': p})
    return (d or {}).get('data', {}).get('token') if s == 200 else None


def check(name, ok, detail=''):
    log(('[PASS] ' if ok else '[FAIL] ') + name + ((' | ' + str(detail)) if detail else ''))
    return ok


def fmt(dt):
    return dt.strftime('%Y-%m-%d %H:%M:%S')


passed = failed = 0


def assert_true(name, ok, detail=''):
    global passed, failed
    if ok:
        passed += 1
    else:
        failed += 1
    check(name, ok, detail)


PHONE_A = '13500000001'   # 正常履约用户
PHONE_B = '13500000002'   # 违约累计用户
# 注册校验：至少 8 位，且必须包含数字、字母、符号三种
PWD_RAW = 'Test@12345'

if not wait_ready():
    log('backend not ready')
    flush()
    raise SystemExit(1)

log('=== 预约履约 + 违约自动拉黑 端到端验证 ===')
log('time: ' + fmt(datetime.now()))

# ---------- 清理历史测试数据 ----------
sql("DELETE FROM blacklist WHERE user_id IN (SELECT id FROM sys_user WHERE username IN ('%s','%s'));" % (PHONE_A, PHONE_B))
sql("DELETE FROM reservation WHERE user_id IN (SELECT id FROM sys_user WHERE username IN ('%s','%s'));" % (PHONE_A, PHONE_B))
sql("DELETE FROM sys_user WHERE username IN ('%s','%s');" % (PHONE_A, PHONE_B))

# ---------- 1. 规则读写 ----------
admin = login('admin', '123456')
assert_true('admin 登录', admin is not None)

s, rules = req('GET', '/api/blacklist-rules', token=admin)
rules = data_of(rules) or {}
assert_true('读取黑名单规则 200', s == 200, s)
assert_true('规则默认值正确',
            rules.get('checkinBeforeMinutes') == 15 and rules.get('checkinLateMinutes') == 15
            and rules.get('checkoutWindowMinutes') == 30 and rules.get('violationLimit') == 3
            and rules.get('enableAutoBlacklist') == 1 and rules.get('autoBlacklistDays') == 7,
            json.dumps(rules, ensure_ascii=False))

# 改成 20/20/40 再改回，验证 SYS_ADMIN 写入生效
s, r2 = req('PUT', '/api/blacklist-rules', {'checkinBeforeMinutes': 20, 'checkinLateMinutes': 20,
                                            'checkoutWindowMinutes': 40}, token=admin)
r2 = data_of(r2) or {}
assert_true('SYS_ADMIN 更新规则', s == 200 and r2.get('checkinBeforeMinutes') == 20, '%s %s' % (s, r2))
req('PUT', '/api/blacklist-rules', {'checkinBeforeMinutes': 15, 'checkinLateMinutes': 15,
                                    'checkoutWindowMinutes': 30}, token=admin)

# ---------- 准备：注册两个测试用户 ----------
for phone, nick in ((PHONE_A, 'E2E履约'), (PHONE_B, 'E2E违约')):
    s, d = req('POST', '/api/auth/register', {'phone': phone, 'password': PWD_RAW, 'nickname': nick})
    if not (isinstance(d, dict) and d.get('code') == 200):
        log('register %s -> %s %s' % (phone, s, json.dumps(d, ensure_ascii=False)[:200]))

uid_a = sql("SELECT id FROM sys_user WHERE username='%s';" % PHONE_A)
uid_b = sql("SELECT id FROM sys_user WHERE username='%s';" % PHONE_B)
assert_true('测试用户已创建', bool(uid_a and uid_b), 'a=%s b=%s' % (uid_a, uid_b))

token_a = login(PHONE_A, PWD_RAW)
token_b = login(PHONE_B, PWD_RAW)
assert_true('测试用户可登录', token_a is not None and token_b is not None)

equip_id = sql("SELECT id FROM equipment WHERE status='IDLE' AND deleted=0 LIMIT 1;")
assert_true('取到可用设备', bool(equip_id), equip_id)

# ---------- 2. 签到时间窗 ----------
now = datetime.now()
start = now + timedelta(hours=2)
end = now + timedelta(hours=3)
s, res = req('POST', '/api/reservations',
             {'equipmentId': int(equip_id), 'startTime': fmt(start), 'endTime': fmt(end),
              'purpose': '__E2E4__ 履约测试'}, token=token_a)
rid = (res or {}).get('data', {}).get('id') if isinstance(res, dict) else None
status_now = (res or {}).get('data', {}).get('status') if isinstance(res, dict) else None
assert_true('创建预约成功', s == 200 and rid, s)

if status_now != 'APPROVED':
    req('POST', '/api/reservations/%s/approve' % rid, {'approved': True, 'remark': ''}, token=admin)
    sql("UPDATE reservation SET status='APPROVED' WHERE id=%s;" % rid)

# 窗口外（开始前 2 小时）→ 拒绝
s, d = req('POST', '/api/reservations/%s/check-in' % rid, token=token_a)
assert_true('窗口外签到被拒', not is_ok(s, d), 'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:160]))

# 把开始时间挪到「5 分钟前」→ 落在 [start-15, start+15] 窗口内
sql("UPDATE reservation SET start_time=DATE_SUB(NOW(), INTERVAL 5 MINUTE), "
    "end_time=DATE_ADD(NOW(), INTERVAL 55 MINUTE) WHERE id=%s;" % rid)
s, d = req('POST', '/api/reservations/%s/check-in' % rid, token=token_a)
dd = data_of(d) or {}
ok_in = is_ok(s, d) and dd.get('fulfillStatus') == 'CHECKED_IN'
assert_true('窗口内签到成功且状态为 CHECKED_IN', ok_in,
            'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:200]))

# 重复签到 → 拒绝
s, d = req('POST', '/api/reservations/%s/check-in' % rid, token=token_a)
assert_true('重复签到被拒', not is_ok(s, d), 'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:160]))

# ---------- 3. 签退 ----------
s, d = req('POST', '/api/reservations/%s/check-out' % rid, token=token_a)
dd = data_of(d) or {}
ok_out = is_ok(s, d) and dd.get('fulfillStatus') == 'COMPLETED'
assert_true('签退成功且状态为 COMPLETED', ok_out,
            'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:200]))

s, d = req('POST', '/api/reservations/%s/check-out' % rid, token=token_a)
assert_true('重复签退被拒', not is_ok(s, d), 'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:160]))

# ---------- 4. 违约：超时未签到（用户 B，造 4 条过期预约） ----------
created_ids = []
for i in range(4):
    # 先用「未来时间」创建：后端拒绝过去时间，且受 max_days_in_advance=7 限制，
    # 所以取 now+1..4 天（彼此不同天，避开冲突与每日上限）；建好后再用 SQL 挪到过去。
    st = now + timedelta(days=1 + i)
    s, res = req('POST', '/api/reservations',
                 {'equipmentId': int(equip_id), 'startTime': fmt(st), 'endTime': fmt(st + timedelta(hours=1)),
                  'purpose': '__E2E4__ 违约测试%d' % (i + 1)}, token=token_b)
    body = data_of(res) if isinstance(res, dict) else None
    if is_ok(s, res) and isinstance(body, dict) and body.get('id'):
        created_ids.append(body['id'])
    else:
        log('违约预约创建失败: %s %s' % (s, json.dumps(res, ensure_ascii=False)[:300]))
assert_true('创建 4 条违约测试预约', len(created_ids) == 4, created_ids)

# 统一置为已批准 + 时间落在过去（跳过冲突校验，直接改库）
for rid2 in created_ids:
    sql("UPDATE reservation SET status='APPROVED', fulfill_status='NOT_STARTED', violation_counted=0, "
        "start_time=DATE_SUB(NOW(), INTERVAL 3 HOUR), end_time=DATE_SUB(NOW(), INTERVAL 2 HOUR) WHERE id=%s;" % rid2)

log('等待定时任务扫描（最多 7 分钟）...')
violated_cnt = 0
blacklisted = False
for _ in range(84):
    time.sleep(5)
    violated_cnt = int(sql("SELECT COUNT(*) FROM reservation WHERE user_id=%s AND fulfill_status='VIOLATED';" % uid_b) or 0)
    if violated_cnt >= 4:
        break
flush()
assert_true('超时未签到被判违约（4 条）', violated_cnt == 4, 'violated=%s' % violated_cnt)

# ---------- 5. 自动拉黑（第 4 次起） ----------
for _ in range(12):
    cnt = int(sql("SELECT COUNT(*) FROM blacklist WHERE user_id=%s AND type='USER';" % uid_b) or 0)
    if cnt > 0:
        blacklisted = True
        break
    time.sleep(5)
assert_true('第 4 次违约触发自动拉黑', blacklisted)

if blacklisted:
    row = sql("SELECT TIMESTAMPDIFF(DAY, NOW(), expire_time), created_by FROM blacklist "
              "WHERE user_id=%s AND type='USER' LIMIT 1;" % uid_b)
    log('自动拉黑记录: 剩余天数/created_by = ' + row.replace('\n', ' | '))
    assert_true('拉黑期限≈7 天', row.split('\t')[0] == '6' or row.split('\t')[0] == '7', row)
    assert_true('created_by 为空（系统自动）', row.split('\t')[-1] in ('NULL', ''), row)

    # ---------- 6. 被拉黑后不能预约 ----------
    s, d = req('POST', '/api/reservations',
               {'equipmentId': int(equip_id), 'startTime': fmt(now + timedelta(days=3)),
                'endTime': fmt(now + timedelta(days=3, hours=1)), 'purpose': '__E2E4__ 拉黑后预约'},
               token=token_b)
    assert_true('黑名单用户无法预约', not is_ok(s, d),
                'status=%s body=%s' % (s, json.dumps(d, ensure_ascii=False)[:200]))

    # 再次扫描不应重复插入
    time.sleep(3)
    cnt2 = int(sql("SELECT COUNT(*) FROM blacklist WHERE user_id=%s AND type='USER';" % uid_b) or 0)
    assert_true('不会重复插入黑名单', cnt2 == 1, 'count=%s' % cnt2)

# ---------- 清理 ----------
sql("DELETE FROM blacklist WHERE user_id IN (SELECT id FROM sys_user WHERE username IN ('%s','%s'));" % (PHONE_A, PHONE_B))
sql("DELETE FROM reservation WHERE user_id IN (SELECT id FROM sys_user WHERE username IN ('%s','%s'));" % (PHONE_A, PHONE_B))
sql("DELETE FROM sys_user WHERE username IN ('%s','%s');" % (PHONE_A, PHONE_B))
log('测试数据已清理')

log('')
log('=== 结果: %d passed, %d failed ===' % (passed, failed))
flush()
