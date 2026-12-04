# -*- coding: utf-8 -*-
"""
黑名单登录弹窗 —— 端到端验证 GET /api/blacklist/my
自带清理：结束后删除测试用户与测试黑名单记录。
用 http.client 裸连（不走代理）。
"""
import http.client
import json
import time
import sys
import os
import atexit

# 日志同时写入文件（避免经过 PowerShell 管道时被二次转码导致中文乱码）
LOG_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '_e2e_result.txt')
_LINES = []


def log(msg=''):
    _LINES.append(str(msg))
    try:
        sys.stdout.write(str(msg) + '\n')
    except Exception:
        pass


def _flush_log():
    try:
        with open(LOG_FILE, 'w', encoding='utf-8') as f:
            f.write('\n'.join(_LINES) + '\n')
    except Exception:
        pass


atexit.register(_flush_log)

HOST, PORT = '127.0.0.1', 8080
ADMIN_USER, ADMIN_PWD = 'admin', '123456'
TEST_USER = '__POPUPTEST__'
TEST_PWD = '123456'
REASON = '__POPUPTEST__多次爽约，暂停预约权限30天'

passed, failed = 0, 0


def check(name, cond, detail=''):
    global passed, failed
    if cond:
        passed += 1
        log(f'  PASS  {name}')
    else:
        failed += 1
        log(f'  FAIL  {name}  {detail}')


def req(method, path, body=None, token=None):
    conn = http.client.HTTPConnection(HOST, PORT, timeout=15)
    headers = {'Content-Type': 'application/json; charset=utf-8'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    # http.client 默认按 latin-1 处理 str，中文必须显式编码成 utf-8 字节
    payload = json.dumps(body, ensure_ascii=False).encode('utf-8') if body is not None else None
    conn.request(method, path, body=payload, headers=headers)
    r = conn.getresponse()
    raw = r.read().decode('utf-8')
    conn.close()
    try:
        return r.status, json.loads(raw)
    except Exception:
        return r.status, raw


def wait_ready(timeout=120):
    """就绪判定：只要能拿到 HTTP 响应即可（未鉴权接口会返回 401/403，同样说明服务已起）"""
    for _ in range(timeout):
        try:
            s, _ = req('GET', '/api/reservation-rules')
            if s in (200, 401, 403):
                return True
        except Exception:
            pass
        time.sleep(1)
    return False


def login(u, p):
    s, d = req('POST', '/api/auth/login', {'username': u, 'password': p})
    if s == 200 and isinstance(d, dict) and d.get('code') == 200:
        return d['data'].get('token')
    return None


def main():
    log('等待后端就绪 ...')
    if not wait_ready():
        log('后端未就绪，退出')
        sys.exit(1)
    log('后端已就绪\n')

    admin_tok = login(ADMIN_USER, ADMIN_PWD)
    if not admin_tok:
        log('admin 登录失败，退出')
        sys.exit(1)
    log(f'1. admin 登录成功')

    # 清理可能存在的历史测试数据
    s, d = req('GET', '/api/users?username=' + TEST_USER, token=admin_tok)
    for u in (d.get('data', {}).get('records') or []):
        req('DELETE', f"/api/users/{u['id']}", token=admin_tok)

    # 2. 创建测试用户
    s, d = req('POST', '/api/users', {
        'username': TEST_USER, 'password': TEST_PWD,
        'nickname': '弹窗测试账号', 'role': 'STUDENT'
    }, token=admin_tok)
    check('2. 创建测试用户', s == 200, f'status={s} body={d}')
    test_uid = d['data']['id'] if s == 200 and isinstance(d, dict) else None

    # 3. 未拉黑时 /my 应为空
    user_tok = login(TEST_USER, TEST_PWD)
    check('3. 测试用户可登录', bool(user_tok))
    s, d = req('GET', '/api/blacklist/my', token=user_tok)
    empty_ok = s == 200 and isinstance(d, dict) and d.get('data') == []
    check('4. 未拉黑时 /blacklist/my 返回空数组', empty_ok, f'status={s} body={d}')

    # 5. admin 拉黑该用户（带原因 + 期限）
    expire = '2027-01-01 00:00:00'
    s, d = req('POST', '/api/blacklist', {
        'type': 'USER', 'userId': test_uid, 'reason': REASON, 'expireTime': expire
    }, token=admin_tok)
    check('5. 拉黑测试用户成功', s == 200 and d.get('code') == 200, f'status={s} body={d}')

    # 6. 被拉黑用户 /my 应返回记录且带原因
    s, d = req('GET', '/api/blacklist/my', token=user_tok)
    recs = d.get('data') if isinstance(d, dict) else None
    ok = s == 200 and isinstance(recs, list) and len(recs) == 1
    check('6. 被拉黑后 /blacklist/my 返回 1 条记录', ok, f'status={s} body={d}')
    if ok:
        r = recs[0]
        check('7. 返回记录带正确原因', r.get('reason') == REASON, f'reason={r.get("reason")}')
        check('8. 返回记录带生效期限', r.get('expireTime') is not None, f'expireTime={r.get("expireTime")}')
        check('9. 返回记录带操作人名称', bool(r.get('createdByName')), f'createdByName={r.get("createdByName")}')
        check('10. 返回记录带列入时间', bool(r.get('createTime')), f'createTime={r.get("createTime")}')

    # 11. 其他用户（admin）不应看到该记录
    s, d = req('GET', '/api/blacklist/my', token=admin_tok)
    check('11. 未拉黑的 admin /my 返回空', s == 200 and d.get('data') == [], f'status={s} body={d}')

    # 12. 无 token 访问应被拒（401/403）
    s, d = req('GET', '/api/blacklist/my')
    check('12. 未登录访问 /my 被拒绝', s in (401, 403), f'status={s}')

    # 13. 过期记录不应返回：把 expireTime 改成过去
    s, d = req('GET', f'/api/blacklist?userId={test_uid}&status=ACTIVE', token=admin_tok)
    bl_id = None
    if isinstance(d, dict) and (d.get('data', {}).get('records') or []):
        bl_id = d['data']['records'][0]['id']
    if bl_id:
        req('DELETE', f'/api/blacklist/{bl_id}', token=admin_tok)
        req('POST', '/api/blacklist', {
            'type': 'USER', 'userId': test_uid, 'reason': '__POPUPTEST__过期记录',
            'expireTime': '2020-01-01 00:00:00'
        }, token=admin_tok)
        s, d = req('GET', '/api/blacklist/my', token=user_tok)
        check('13. 已过期记录不返回（自动失效）', s == 200 and d.get('data') == [], f'status={s} body={d}')
    else:
        check('13. 已过期记录不返回（自动失效）', False, '未取到黑名单 id')

    # 清理
    s, d = req('GET', f'/api/blacklist?userId={test_uid}', token=admin_tok)
    for rec in (d.get('data', {}).get('records') or []):
        req('DELETE', f"/api/blacklist/{rec['id']}", token=admin_tok)
    if test_uid:
        req('DELETE', f'/api/users/{test_uid}', token=admin_tok)
    log('\n测试数据已清理')

    log(f'\n结果: {passed} 通过 / {failed} 失败')
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main()
