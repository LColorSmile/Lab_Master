"""本机验证辅助：从私有配置读取密码，不向终端或命令参数输出凭据。"""
import json, os, subprocess
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
MYSQL = r'D:\Study Project\mysql\software\bin\mysql.exe'
def sql(statement):
    password = os.environ.get('LAB_DB_PASSWORD')
    if not password:
        for line in (ROOT/'backend/.secrets/local-secrets.yml').read_text(encoding='utf-8').splitlines():
            if line.startswith('    password: '): password=json.loads(line.split(':',1)[1].strip())
    if not password: raise RuntimeError('缺少本机数据库凭据')
    env=dict(os.environ, MYSQL_PWD=password)
    result=subprocess.run([MYSQL,'--host=127.0.0.1','--port='+os.environ.get('LAB_TEST_DB_PORT','3306'),'--user=root','--default-character-set=utf8mb4','--batch','--skip-column-names','lab_equipment'],input=statement,encoding='utf-8',capture_output=True,env=env)
    if result.returncode: raise RuntimeError(result.stderr)
    return result.stdout.strip()
if __name__=='__main__':
    print(sql('SELECT VERSION(),DATABASE();'))
    sql((ROOT/'数据库设计/12-learning-reminders.sql').read_text(encoding='utf-8'))
    print('Incremental migration applied (4 new tables).')
    print(sql("SELECT id,title FROM ai_knowledge WHERE category='SAFETY_RULE' AND enabled=1 AND deleted=0 ORDER BY id LIMIT 8;"))
