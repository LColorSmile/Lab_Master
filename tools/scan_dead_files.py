# -*- coding: utf-8 -*-
"""扫描 Lab_Master 前后端，找出疑似无效文件（只读，不做任何修改）"""
import os, re, json, io, sys
from collections import defaultdict

ROOT = r"C:\Users\Administrator\Desktop\Lab_Master"
FRONT = os.path.join(ROOT, "frontend")
BACK = os.path.join(ROOT, "backend")

out = io.StringIO()
def w(s=""):
    out.write(s + "\n")

# ---------- 工具 ----------
TEXT_EXT = {".vue", ".js", ".ts", ".jsx", ".tsx", ".css", ".scss", ".html", ".json", ".java", ".xml", ".yml", ".yaml", ".md", ".sql"}

def read(p):
    try:
        with open(p, "r", encoding="utf-8", errors="ignore") as f:
            return f.read()
    except Exception:
        return ""

def walk(base, exts=None):
    res = []
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = [d for d in dirnames if d not in ("node_modules", ".git", "dist", "target", ".idea", ".vscode", "build")]
        for fn in filenames:
            ext = os.path.splitext(fn)[1].lower()
            if exts is None or ext in exts:
                res.append(os.path.join(dirpath, fn))
    return res

# =====================================================================
# 1. 前端：孤儿文件分析（没有任何文件 import 它）
# =====================================================================
w("=" * 78)
w("一、前端 orphan 分析（无任何文件 import 的源码文件）")
w("=" * 78)

all_src = walk(os.path.join(FRONT, "src"))
exts = {".vue", ".js", ".css"}
candidates = [p for p in all_src if os.path.splitext(p)[1].lower() in exts]
candidates += [p for p in all_src if os.path.splitext(p)[1].lower() == ".js"]

# 收集所有源码文本，建立一次总文本用于快速 grep
src_texts = {}
for p in all_src:
    src_texts[p] = read(p)

# 另加 index.html / vite.config / package.json
extra = []
for name in ("index.html", "vite.config.js", "package.json", "vite.config.ts"):
    fp = os.path.join(FRONT, name)
    if os.path.exists(fp):
        extra.append(fp)
        src_texts[fp] = read(fp)

all_files_for_scan = list(src_texts.keys())

def count_refs(target_path):
    """统计 target_path 被其它文件 import/引用的次数（排除自引用）"""
    rel_root = FRONT
    base = os.path.basename(target_path)
    stem, ext = os.path.splitext(base)
    n = 0
    witnesses = []
    for p in all_files_for_scan:
        if os.path.abspath(p) == os.path.abspath(target_path):
            continue
        t = src_texts[p]
        if not t:
            continue
        # 直接按文件名/不带扩展名的字符串命中
        if ext == ".vue":
            pat = re.compile(r"['\"][^'\"]*" + re.escape(base) + r"['\"]")
            pat2 = re.compile(r"['\"][^'\"]*/" + re.escape(stem) + r"['\"]")
        else:
            pat = re.compile(r"['\"][^'\"]*" + re.escape(base) + r"['\"]")
            pat2 = re.compile(r"from\s+['\"][^'\"]*/" + re.escape(stem) + r"['\"]")
        if pat.search(t) or pat2.search(t):
            n += 1
            witnesses.append(os.path.relpath(p, FRONT))
    return n, witnesses

# 入口文件视为活
ENTRY = {"main.js", "App.vue", "index.html", "vite.config.js", "vite.config.ts", "package.json"}
# 路由 / 布局 / 全局样式通常由入口间接引用

orphans = []
for p in candidates:
    base = os.path.basename(p)
    if base in ENTRY:
        continue
    n, wit = count_refs(p)
    if n == 0:
        orphans.append(p)

if orphans:
    w("")
    w("以下文件在 frontend/src 内找不到任何 import 引用：")
    w("")
    for p in sorted(orphans):
        rel = os.path.relpath(p, FRONT)
        size = os.path.getsize(p)
        lines = len(src_texts.get(p, "").splitlines())
        w("  [孤儿] %-58s %6d B  %4d 行" % (rel, size, lines))
else:
    w("")
    w("  未发现孤儿源码文件。")

# =====================================================================
# 2. 前端：具名导出未被使用
# =====================================================================
w("")
w("=" * 78)
w("二、前端 js 中「导出但无人使用」的函数/常量")
w("=" * 78)

named_export_re = re.compile(r"export\s+(?:async\s+)?(?:function|const|let|var|class)\s+([A-Za-z0-9_$]+)")
unused_exports = []
for p in candidates:
    if not p.endswith(".js"):
        continue
    t = src_texts.get(p, "")
    names = named_export_re.findall(t)
    if not names:
        continue
    dead = []
    for nm in names:
        used = False
        for q in all_files_for_scan:
            if os.path.abspath(q) == os.path.abspath(p):
                continue
            tq = src_texts.get(q, "")
            # 被 import 引用
            if re.search(r"import\s*\{[^}]*\b" + re.escape(nm) + r"\b[^}]*\}", tq):
                used = True
                break
            if re.search(r"import\s+" + re.escape(nm) + r"\b", tq):
                used = True
                break
        if not used:
            dead.append(nm)
    if dead:
        unused_exports.append((p, dead))

if unused_exports:
    w("")
    for p, dead in sorted(unused_exports):
        rel = os.path.relpath(p, FRONT)
        w("  %s" % rel)
        w("     未被使用: %s" % ", ".join(dead))
else:
    w("")
    w("  未发现未使用的导出。")

# =====================================================================
# 3. 后端：类文件分析
# =====================================================================
w("")
w("=" * 78)
w("三、后端 Java 类分析")
w("=" * 78)

java_files = walk(os.path.join(BACK, "src"), {".java"})
jtexts = {p: read(p) for p in java_files}

def class_name_of(p):
    return os.path.splitext(os.path.basename(p))[0]

SPRING_ANN = ["@RestController", "@Controller", "@Service", "@Component", "@Repository",
              "@Configuration", "@ConfigurationProperties", "@Mapper", "@RestControllerAdvice",
              "@ControllerAdvice", "@Aspect", "@SpringBootApplication", "@Entity"]

# 3.1 无 Spring 注解 且 无人 import 的类
w("")
w("-- 3.1 既无 Spring 注解、也没有被任何类 import 的类（高置信度死代码）--")
maybe_dead = []
for p in java_files:
    t = jtexts[p]
    cn = class_name_of(p)
    if any(a in t for a in SPRING_ANN):
        continue
    if re.search(r"@(Entity|Table)\b", t):
        continue
    n = 0
    for q in java_files:
        if os.path.abspath(q) == os.path.abspath(p):
            continue
        if re.search(r"\b" + re.escape(cn) + r"\b", jtexts[q]):
            n += 1
            break
    if n == 0:
        maybe_dead.append(p)

if maybe_dead:
    w("")
    for p in sorted(maybe_dead):
        rel = os.path.relpath(p, BACK)
        lines = len(jtexts[p].splitlines())
        w("  [可疑] %-60s %4d 行" % (rel, lines))
else:
    w("")
    w("  无。")

# 3.2 未被使用的 import
w("")
w("-- 3.2 文件中 import 了但正文没用到的类 --")
unused_imports = []
for p in java_files:
    t = jtexts[p]
    lines = t.splitlines()
    body = "\n".join(l for l in lines if not l.strip().startswith("import "))
    for m in re.finditer(r"import\s+(?:static\s+)?([\w.]+);", t):
        fqn = m.group(1)
        simple = fqn.split(".")[-1]
        if simple == "*":
            continue
        if not re.search(r"\b" + re.escape(simple) + r"\b", body):
            unused_imports.append((p, fqn))

if unused_imports:
    cur = None
    for p, fqn in sorted(unused_imports):
        rel = os.path.relpath(p, BACK)
        if rel != cur:
            cur = rel
            w("")
            w("  %s" % rel)
        w("      %s" % fqn)
else:
    w("")
    w("  无。")

# 3.3 mapper xml 是否有对应接口 / 反向
w("")
w("-- 3.3 Mapper XML 与接口配对检查 --")
xmls = [p for p in walk(os.path.join(BACK, "src"), {".xml"})]
w("")
w("  Mapper XML 共 %d 个：" % len(xmls))
mapper_iface = set()
for p in java_files:
    if p.endswith("Mapper.java"):
        mapper_iface.add(class_name_of(p))
for p in sorted(xmls):
    w("     %s" % os.path.relpath(p, BACK))
w("")
w("  Mapper 接口共 %d 个：" % len(mapper_iface))
for m in sorted(mapper_iface):
    w("     %s" % m)

# =====================================================================
# 4. 临时 / 备份 / 可疑命名
# =====================================================================
w("")
w("=" * 78)
w("四、临时 / 备份 / 可疑命名文件")
w("=" * 78)
suspect_re = re.compile(r"(^_)|(^\.)|(备份|bak|backup|copy|old|new|temp|tmp|test|demo|未使用|废弃|副本|新建|666)|\s\(\d+\)|\s-\s副本")
suspects = []
for base_dir in (ROOT,):
    for dirpath, dirnames, filenames in os.walk(base_dir):
        dirnames[:] = [d for d in dirnames if d not in ("node_modules", ".git", "dist", "target", ".idea", ".vscode")]
        for fn in filenames:
            if suspect_re.search(fn):
                fp = os.path.join(dirpath, fn)
                suspects.append(fp)

if suspects:
    w("")
    for p in sorted(suspects):
        size = os.path.getsize(p)
        w("  %-70s %8d B" % (os.path.relpath(p, ROOT), size))
else:
    w("")
    w("  无。")

# =====================================================================
# 5. 空文件 / 近乎空文件
# =====================================================================
w("")
w("=" * 78)
w("五、空文件 / 只有注释的文件（<=3 行有效内容）")
w("=" * 78)
near_empty = []
for p in candidates + java_files + xmls:
    t = src_texts.get(p) if p in src_texts else read(p)
    eff = [l.strip() for l in t.splitlines()
           if l.strip() and not l.strip().startswith(("//", "#", "/*", "*", "<!--", "-->", "*/"))]
    if len(eff) <= 3:
        near_empty.append(p)

found = False
if near_empty:
    w("")
    for p in sorted(set(near_empty)):
        w("  %s" % os.path.relpath(p, ROOT))
        found = True
if not found:
    w("")
    w("  无。")

# =====================================================================
# 6. 规模统计
# =====================================================================
w("")
w("=" * 78)
w("六、文件规模总览")
w("=" * 78)

def summary(base, name, exts_filter):
    files = walk(base, exts_filter)
    files.sort(key=lambda p: -os.path.getsize(p))
    total = sum(os.path.getsize(p) for p in files)
    w("")
    w("  [%s] 共 %d 个文件，合计 %.1f KB" % (name, len(files), total / 1024))
    w("  体积 Top 15：")
    for p in files[:15]:
        lines = len(read(p).splitlines())
        w("     %8.1f KB  %5d 行  %s" % (os.path.getsize(p) / 1024, lines, os.path.relpath(p, ROOT)))

summary(os.path.join(FRONT, "src"), "frontend/src", {".vue", ".js", ".css"})
summary(os.path.join(BACK, "src"), "backend/src", {".java"})

# 行数 Top
w("")
w("  行数 Top 10（前端）：")
for p in sorted(walk(os.path.join(FRONT, "src"), {".vue", ".js"}), key=lambda x: -len(read(x).splitlines()))[:10]:
    w("     %5d 行  %s" % (len(read(p).splitlines()), os.path.relpath(p, ROOT)))
w("")
w("  行数 Top 10（后端）：")
for p in sorted(java_files, key=lambda x: -len(read(x).splitlines()))[:10]:
    w("     %5d 行  %s" % (len(read(p).splitlines()), os.path.relpath(p, ROOT)))

# package.json 依赖
w("")
w("=" * 78)
w("七、package.json 依赖使用情况")
w("=" * 78)
pkg = os.path.join(FRONT, "package.json")
if os.path.exists(pkg):
    try:
        data = json.loads(read(pkg))
        deps = list(data.get("dependencies", {}).keys()) + list(data.get("devDependencies", {}).keys())
        big = ""
        for p in all_files_for_scan:
            big += src_texts.get(p, "")
        w("")
        for d in sorted(set(deps)):
            if d.startswith("@"):
                key = d
            else:
                key = d
            used = re.search(r"['\"]" + re.escape(key) + r"(\\|/|['\"])", big) is not None
            if not used:
                w("  [未在源码中出现] %s" % d)
        w("")
        w("  （只做字符串粗筛，未在 import 中出现的不一定真的没用，需人工确认）")
    except Exception as e:
        w("  解析失败: %s" % e)

sys.stdout.reconfigure(encoding="utf-8")
print(out.getvalue())
