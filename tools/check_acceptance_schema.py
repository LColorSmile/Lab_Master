import json,os,subprocess
from pathlib import Path
root=Path(__file__).resolve().parents[1]
password=os.environ.get('LAB_DB_PASSWORD')
if not password:
    for line in (root/'backend/.secrets/local-secrets.yml').read_text(encoding='utf-8').splitlines():
        if line.startswith('    password: '):password=json.loads(line.split(':',1)[1].strip())
query="SELECT VERSION(); SHOW TABLES; SELECT table_name,column_name FROM information_schema.columns WHERE table_schema='lab_equipment' AND ((table_name='reservation' AND column_name IN ('batch_group_id','batch_title','fulfill_status','check_in_time','check_out_time')) OR (table_name='repair' AND column_name IN ('repair_result','accept_time','complete_time')));"
r=subprocess.run([r'D:\Study Project\mysql\software\bin\mysql.exe','-h','127.0.0.1','-P','3306','-u','root','--default-character-set=utf8mb4','--batch','--skip-column-names','lab_equipment','-e',query],env=dict(os.environ,MYSQL_PWD=password),capture_output=True,encoding='utf-8')
assert r.returncode==0,'原业务库只读结构检查失败'
required=['blacklist_learning','blacklist_learning_article','learning_course','reservation_reminder','batch_group_id','batch_title','fulfill_status','check_in_time','check_out_time','repair_result','accept_time','complete_time']
assert all(x in r.stdout for x in required)
result={'scope':'MySQL80 / 3306 / lab_equipment, read-only schema check','version':r.stdout.splitlines()[0],'required_tables_and_columns':required,'passed':True}
(root/'tools/verification-acceptance-20261127/original-schema.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(result,ensure_ascii=False))
