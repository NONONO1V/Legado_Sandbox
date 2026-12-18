# -*- coding: utf-8 -*-
"""
Compose UI 分析脚本：区分「自写 UI」与「Sh* 组件」使用。
仅读取源码，不改写任何业务代码。输出中间数据(JSON/CSV) 与 Markdown 报告。
"""
import os, re, json, csv

# 从脚本自身位置推导仓库根（reports/ 的上一级），任意克隆路径可用，不写死本机目录
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/src/main/java/io/legado/app")
SHADCN = os.path.join(SRC, "ui/shadcn")
SHWIDGET = os.path.join(SRC, "ui/shwidget")
REPORTS = os.path.join(ROOT, "reports")
os.makedirs(REPORTS, exist_ok=True)
MD_OUT = os.path.join(ROOT, "docs/compose_ui_analysis.md")

# ---------- 0. 代码口径清洗 ----------
# 直接对源码做正则会把三类非调用内容误算成迁移候选，历史报告因此虚高：
#   1. 注释/KDoc 里的英文单词（「多行分类 Tab +」「M3 AlertDialog 直用页」）；
#   2. 字符串字面量里的组件名（`DetailRow("Dialog", ...)`）；
#   3. import 行本身（`import io.legado.app.ui.shadcn.ShCard` 会被当成一次 ShCard 调用）。
# 下面两个函数把被剔除内容原地替换为空格，**保持字符位置与换行不变**，行号仍然可用。

def sanitize(text, mask_strings=False):
    """抹掉注释（可选连字符串内容一起抹），返回等长文本。

    处理 `//`、`/* */`（Kotlin 允许嵌套）、`"..."`、`\"\"\"...\"\"\"` 原始串、`'c'` 字符字面量，
    以及 `"${...}"` 模板表达式（内部还能再嵌字符串与花括号），避免状态机错位后整段失配。
    """
    out = list(text)
    n = len(text)
    i = 0
    mode = "code"   # code | str | raw | char | tpl
    depth = 0       # 仅 tpl 使用：花括号深度
    stk = []        # 上层上下文栈 [(mode, depth), ...]

    def blank(a, b):
        for k in range(max(a, 0), min(b, n)):
            if out[k] != "\n":
                out[k] = " "

    while i < n:
        ch = text[i]

        if mode in ("code", "tpl"):
            if ch == "/" and i + 1 < n and text[i + 1] == "/":
                j = text.find("\n", i)
                j = n if j < 0 else j
                blank(i, j)
                i = j
                continue
            if ch == "/" and i + 1 < n and text[i + 1] == "*":
                d = 1
                j = i + 2
                blank(i, i + 2)
                while j < n and d > 0:
                    if text.startswith("/*", j):
                        d += 1
                        blank(j, j + 2)
                        j += 2
                    elif text.startswith("*/", j):
                        d -= 1
                        blank(j, j + 2)
                        j += 2
                    else:
                        if text[j] != "\n":
                            out[j] = " "
                        j += 1
                i = j
                continue
            if ch == '"':
                stk.append((mode, depth))
                depth = 0
                if text.startswith('"""', i):
                    mode = "raw"
                    i += 3
                else:
                    mode = "str"
                    i += 1
                continue
            if ch == "'":
                stk.append((mode, depth))
                mode = "char"
                depth = 0
                i += 1
                continue
            if mode == "tpl":
                if ch == "{":
                    depth += 1
                elif ch == "}":
                    if depth == 0:
                        mode, depth = stk.pop()
                    else:
                        depth -= 1
            i += 1
            continue

        if mode == "str":
            if ch == "\\":
                if mask_strings:
                    blank(i, i + 2)
                i += 2
                continue
            if ch == '"' or ch == "\n":   # 换行说明引号未闭合，及时回退避免整文件失配
                mode, depth = stk.pop()
                i += 1
                continue
            if ch == "$" and i + 1 < n and text[i + 1] == "{":
                stk.append(("str", 0))
                mode = "tpl"
                depth = 0
                i += 2
                continue
            if mask_strings and ch != "\n":
                out[i] = " "
            i += 1
            continue

        if mode == "raw":
            if ch == '"':
                q = 1
                while i + q < n and text[i + q] == '"':
                    q += 1
                if q >= 3:                # 收尾三引号；多出的引号属内容
                    if mask_strings:
                        blank(i, i + q - 3)
                    i += q
                    mode, depth = stk.pop()
                else:                     # 原始串内的 1~2 个连续引号是内容
                    if mask_strings:
                        blank(i, i + q)
                    i += q
                continue
            if ch == "$" and i + 1 < n and text[i + 1] == "{":
                stk.append(("raw", 0))
                mode = "tpl"
                depth = 0
                i += 2
                continue
            if mask_strings and ch != "\n":
                out[i] = " "
            i += 1
            continue

        # char
        if ch == "\\":
            if mask_strings:
                blank(i, i + 2)
            i += 2
            continue
        if ch == "'" or ch == "\n":
            mode, depth = stk.pop()
            i += 1
            continue
        if mask_strings:
            out[i] = " "
        i += 1

    return "".join(out)


def blank_imports(text):
    """把 import 整行抹成空串（保留行数与换行），避免 import 路径里的类名被计成调用。"""
    return "\n".join("" if ln.lstrip().startswith("import ") else ln for ln in text.split("\n"))


# ---------- 1. 收集所有含 @Composable 的 .kt 文件 ----------
files = []  # (abs_path, rel_path, text)
for dp, _, fns in os.walk(SRC):
    for fn in fns:
        if not fn.endswith(".kt"):
            continue
        p = os.path.join(dp, fn)
        try:
            with open(p, encoding="utf-8", errors="ignore") as f:
                txt = f.read()
        except Exception:
            continue
        if "@Composable" in txt:
            rel = os.path.relpath(p, SRC).replace(os.sep, "/")
            files.append((p, rel, txt))

# ---------- 2. 正则准备 ----------
SH_CALL_RE = re.compile(r'\bSh[A-Z][A-Za-z0-9]*\b')
SH_IMPORT_RE = re.compile(r'^import\s+io\.legado\.app\.ui\.shadcn', re.M)
SHWIDGET_IMPORT_RE = re.compile(r'^import\s+io\.legado\.app\.ui\.shwidget', re.M)
M3_IMPORT_RE = re.compile(r'^import\s+androidx\.compose\.material3', re.M)
M3_THEME_RE = re.compile(r'MaterialTheme')

# 自写/ M3 原语 -> 建议 Sh* 映射（取自 docs/project-rules/compose/m3-to-shadcn-mapping.md）
PRIMITIVES = [
    ("Card", r'(?<![A-Za-z.])Card(?![A-Za-z])', "ShCard", "medium"),
    ("Surface", r'(?<![A-Za-z.])Surface(?![A-Za-z])', "ShCard", "medium"),
    ("ListItem", r'(?<![A-Za-z.])ListItem(?![A-Za-z])', "ShItem", "medium"),
    ("HorizontalDivider", r'(?<![A-Za-z.])HorizontalDivider(?![A-Za-z])', "ShSeparator", "simple"),
    ("Divider", r'(?<![A-Za-z.])Divider(?![A-Za-z])', "ShSeparator", "simple"),
    ("Button", r'(?<![A-Za-z.])Button(?![A-Za-z])', "ShButton", "medium"),
    ("TextButton", r'(?<![A-Za-z.])TextButton(?![A-Za-z])', "ShButton(Ghost)", "medium"),
    ("OutlinedButton", r'(?<![A-Za-z.])OutlinedButton(?![A-Za-z])', "ShButton(Outline)", "medium"),
    ("FilledTonalButton", r'(?<![A-Za-z.])FilledTonalButton(?![A-Za-z])', "ShButton(Secondary)", "medium"),
    ("IconButton", r'(?<![A-Za-z.])IconButton(?![A-Za-z])', "ShIconButton", "simple"),
    ("Icon", r'(?<![A-Za-z.])Icon(?![A-Za-z])', "ShIcon", "simple"),
    ("Switch", r'(?<![A-Za-z.])Switch(?![A-Za-z])', "ShSwitch", "simple"),
    ("Checkbox", r'(?<![A-Za-z.])Checkbox(?![A-Za-z])', "ShCheckbox", "simple"),
    ("RadioButton", r'(?<![A-Za-z.])RadioButton(?![A-Za-z])', "ShRadioGroupItem", "simple"),
    ("FilterChip", r'(?<![A-Za-z.])FilterChip(?![A-Za-z])', "ShChip", "medium"),
    ("AssistChip", r'(?<![A-Za-z.])AssistChip(?![A-Za-z])', "ShChip", "medium"),
    ("TabRow", r'(?<![A-Za-z.])TabRow(?![A-Za-z])', "ShTabs", "medium"),
    ("ScrollableTabRow", r'(?<![A-Za-z.])ScrollableTabRow(?![A-Za-z])', "ShTabs", "medium"),
    ("SecondaryTabRow", r'(?<![A-Za-z.])SecondaryTabRow(?![A-Za-z])', "ShTabs", "medium"),
    ("Tab", r'(?<![A-Za-z.])Tab(?![A-Za-z])', "ShTabs", "medium"),
    ("CircularProgressIndicator", r'(?<![A-Za-z.])CircularProgressIndicator(?![A-Za-z])', "ShSpinner", "simple"),
    ("LinearProgressIndicator", r'(?<![A-Za-z.])LinearProgressIndicator(?![A-Za-z])', "ShProgress", "simple"),
    ("Badge", r'(?<![A-Za-z.])Badge(?![A-Za-z])', "ShBadge/ShCountBadge", "simple"),
    ("BadgedBox", r'(?<![A-Za-z.])BadgedBox(?![A-Za-z])', "ShBadge/ShCountBadge", "simple"),
    ("AlertDialog", r'(?<![A-Za-z.])AlertDialog(?![A-Za-z])', "ShDialog", "complex"),
    ("BasicAlertDialog", r'(?<![A-Za-z.])BasicAlertDialog(?![A-Za-z])', "ShDialog", "complex"),
    ("ModalBottomSheet", r'(?<![A-Za-z.])ModalBottomSheet(?![A-Za-z])', "ShSheet", "complex"),
    ("DropdownMenu", r'(?<![A-Za-z.])DropdownMenu(?![A-Za-z])', "ShDropdownMenu", "medium"),
    ("DropdownMenuItem", r'(?<![A-Za-z.])DropdownMenuItem(?![A-Za-z])', "ShDropdownMenu", "medium"),
    ("ExposedDropdownMenuBox", r'(?<![A-Za-z.])ExposedDropdownMenuBox(?![A-Za-z])', "ShSelect", "medium"),
    ("TextField", r'(?<![A-Za-z.])TextField(?![A-Za-z])', "ShInput", "complex"),
    ("OutlinedTextField", r'(?<![A-Za-z.])OutlinedTextField(?![A-Za-z])', "ShInput", "complex"),
    ("TopAppBar", r'(?<![A-Za-z.])TopAppBar(?![A-Za-z])', "ShTopBar", "medium"),
    ("SmallTopAppBar", r'(?<![A-Za-z.])SmallTopAppBar(?![A-Za-z])', "ShTopBar", "medium"),
    ("CenterAlignedTopAppBar", r'(?<![A-Za-z.])CenterAlignedTopAppBar(?![A-Za-z])', "ShTopBar", "medium"),
    ("BottomAppBar", r'(?<![A-Za-z.])BottomAppBar(?![A-Za-z])', "ShActionBar", "medium"),
    ("NavigationBar", r'(?<![A-Za-z.])NavigationBar(?![A-Za-z])', "ShBottomBar", "medium"),
    ("Scaffold", r'(?<![A-Za-z.])Scaffold(?![A-Za-z])', "AppScaffold/Column(去M3)", "medium"),
    ("Snackbar", r'(?<![A-Za-z.])Snackbar(?![A-Za-z])', "ShToast", "medium"),
    ("SnackbarHost", r'(?<![A-Za-z.])SnackbarHost(?![A-Za-z])', "ShToast", "medium"),
    ("Slider", r'(?<![A-Za-z.])Slider(?![A-Za-z])', "ShSlider", "complex"),
]
PRIM_RES = [(n, re.compile(p), t, e) for (n, p, t, e) in PRIMITIVES]

# 调用形态：`Name(` / `Name<...>(` / `Name {`——把枚举常量（`Switch,`）、类型声明（`Snackbar?`）
# 这类非调用命中排掉；同时排掉同名 composable 的**定义**行（`fun Badge(`）。
CALL_RES = {n: re.compile(r'(?<![\w.])' + n + r'\s*[\(<{]') for (n, _, _, _) in PRIMITIVES}
FUN_DEF_RES = {n: re.compile(r'\bfun\s+' + n + r'\b') for (n, _, _, _) in PRIMITIVES}

# M3 组件名导入。编译期事实：Compose 代码要调用某个 M3 组件，必然 `import androidx.compose.material3.X`；
# 没有这条 import 而出现同名调用，说明它来自别的同名定义（`ui/shwidget/ModalBottomSheet` 包装、
# 本文件 `private fun Badge`、View 侧的 Material Snackbar 等），不是 M3 泄漏。
M3_NAME_RE = re.compile(r'^import\s+androidx\.compose\.material3(?:\.\w+)*\.(\w+)\s*$', re.M)
M3_WILDCARD_RE = re.compile(r'^import\s+androidx\.compose\.material3(?:\.\w+)*\.\*\s*$', re.M)

# 中性 foundation 构件（仅作"自写密度"指示，非迁移目标）
NEUTRAL = ["Column", "Row", "Box", "Text", "LazyColumn", "LazyRow", "BasicTextField"]
NEUTRAL_RES = {n: re.compile(r'(?<![A-Za-z.])' + n + r'(?![A-Za-z])') for n in NEUTRAL}

# ---------- 3. 逐文件分析 ----------
records = []
candidates = []          # 构造级迁移候选
prim_counter = {}        # M3 原语出现次数（全量）
sh_target_counter = {}   # 建议 Sh* 聚合出现次数
shadcn_files = []
shwidget_files = []
raw_cand_total = [0]     # 旧口径（未清洗注释/字符串）候选数，仅用于对照
fp_by_prim = {}          # 各原语被剔除的假阳性数

for (p, rel, txt) in files:
    norm = rel.replace("\\", "/")
    is_shadcn = norm.startswith("ui/shadcn/")
    is_shwidget = norm.startswith("ui/shwidget/")
    if is_shadcn:
        shadcn_files.append(rel)
        continue  # Sh* 库自身仅计入组件集
    if is_shwidget:
        # 组装层：用 Sh* 拼装出来的复合组件，本身是「合规的」，只统计不入分类
        shwidget_files.append(rel)
        continue

    # 代码口径：去注释 + 抹字符串内容 + 跳过 import 行，行号与原文一致
    code_only = blank_imports(sanitize(txt, mask_strings=True))
    no_comments = sanitize(txt, mask_strings=False)   # 仅去注释，用于 import 探测
    code_lines = code_only.split("\n")
    raw_lines = txt.split("\n")

    sh_imports = bool(SH_IMPORT_RE.search(no_comments))
    shwidget_imports = bool(SHWIDGET_IMPORT_RE.search(no_comments))
    sh_calls = SH_CALL_RE.findall(code_only)
    sh_count = len(sh_calls)
    sh_distinct = sorted(set(sh_calls))
    m3_imports = bool(M3_IMPORT_RE.search(no_comments))
    m3_theme = len(M3_THEME_RE.findall(code_only))

    # 原语扫描（带行号）；snippet 仍取原文行，便于人工核对
    m3_imported = set(M3_NAME_RE.findall(no_comments))
    m3_wildcard = bool(M3_WILDCARD_RE.search(no_comments))
    file_prim = {}
    for (pname, rx, sh_target, effort) in PRIM_RES:
        cnt = 0
        call_rx = CALL_RES[pname]
        def_rx = FUN_DEF_RES[pname]
        imported = m3_wildcard or pname in m3_imported
        for i, line in enumerate(code_lines):
            # 只认「已 import 该 M3 组件」且「是调用形态」的行
            if not imported or not call_rx.search(line) or def_rx.search(line):
                continue
            cnt += 1
            snippet = (raw_lines[i] if i < len(raw_lines) else line).strip()
            if len(snippet) > 120:
                snippet = snippet[:117] + "..."
            candidates.append({
                "file": rel, "line": i + 1, "primitive": pname,
                "sh_target": sh_target, "effort": effort, "snippet": snippet,
            })
        # 旧口径（未清洗）对照：量化被剔除的假阳性，供报告标注
        raw_cnt = sum(1 for line in raw_lines if rx.search(line))
        raw_cand_total[0] += raw_cnt
        if raw_cnt > cnt:
            fp_by_prim[pname] = fp_by_prim.get(pname, 0) + (raw_cnt - cnt)
        if cnt:
            file_prim[pname] = cnt
            prim_counter[pname] = prim_counter.get(pname, 0) + cnt
            sh_target_counter[sh_target] = sh_target_counter.get(sh_target, 0) + cnt

    prim_total = sum(file_prim.values())

    # 中性 foundation 计数（同一代码口径）
    neutral = {n: len(rx.findall(code_only)) for n, rx in NEUTRAL_RES.items()}
    neutral_total = sum(neutral.values())

    # 分类：用了 shadcn 原语或 shwidget 组装件都算「采用了 Sh* 体系」
    if sh_count == 0 and not sh_imports and not shwidget_imports:
        klass = "self-written"
    else:
        if sh_count >= 5 or len(sh_distinct) >= 4:
            klass = "sh-heavy"
        else:
            klass = "sh-partial"
    m3_flag = m3_imports or prim_total > 0 or m3_theme > 0

    # 顶层 ui 目录 & 类别
    parts = rel.replace("\\", "/").split("/")
    if len(parts) >= 2 and parts[0] == "ui":
        topdir = "ui/" + parts[1]
    else:
        topdir = parts[0] if parts else "(root)"
    low = rel.lower()
    if "ui/theme/" in low:
        category = "theme"
    elif "ui/widget/" in low:
        category = "app-widget"
    elif re.search(r'(screen|page)\.kt$', low):
        category = "screen"
    else:
        category = "business-local"

    records.append({
        "file": rel, "topdir": topdir, "category": category,
        "class": klass, "m3": m3_flag,
        "sh_imports": sh_imports, "sh_count": sh_count,
        "sh_distinct": sh_distinct, "prim_total": prim_total,
        "file_prim": file_prim, "neutral_total": neutral_total,
    })

# ---------- 4. 聚合 ----------
total_composable = len(files)
shadcn_count = len(shadcn_files)
scanned = len(records)

def count_class(k):
    return sum(1 for r in records if r["class"] == k)
heavy = count_class("sh-heavy")
partial = count_class("sh-partial")
selfw = count_class("self-written")
m3_files = sum(1 for r in records if r["m3"])
sh_using = heavy + partial

# 按顶层目录聚合
dir_agg = {}
for r in records:
    d = r["topdir"]
    a = dir_agg.setdefault(d, {"total": 0, "heavy": 0, "partial": 0, "self": 0, "m3": 0, "sh_count_sum": 0})
    a["total"] += 1
    a["sh_count_sum"] += r["sh_count"]
    if r["class"] == "sh-heavy": a["heavy"] += 1
    elif r["class"] == "sh-partial": a["partial"] += 1
    else: a["self"] += 1
    if r["m3"]: a["m3"] += 1

# 按类别聚合
cat_agg = {}
for r in records:
    c = r["category"]
    a = cat_agg.setdefault(c, {"total": 0, "heavy": 0, "partial": 0, "self": 0, "m3": 0})
    a["total"] += 1
    if r["class"] == "sh-heavy": a["heavy"] += 1
    elif r["class"] == "sh-partial": a["partial"] += 1
    else: a["self"] += 1
    if r["m3"]: a["m3"] += 1

# 迁移候选：按文件聚合候选数（聚焦自写 + 部分）
cand_by_file = {}
for c in candidates:
    cand_by_file.setdefault(c["file"], 0)
    cand_by_file[c["file"]] += 1
top_cand_files = sorted(cand_by_file.items(), key=lambda x: -x[1])[:20]

# ui/widget 高杠杆统计
widget_cands = [c for c in candidates if c["file"].lower().replace("\\", "/").startswith("ui/widget/")]
widget_prim_counter = {}
for c in widget_cands:
    widget_prim_counter[c["sh_target"]] = widget_prim_counter.get(c["sh_target"], 0) + 1

# Sh* 目标聚合（迁移工作量分布）
effort_by_target = {}
for c in candidates:
    effort_by_target.setdefault(c["sh_target"], {"total": 0, "simple": 0, "medium": 0, "complex": 0})
    effort_by_target[c["sh_target"]]["total"] += 1
    effort_by_target[c["sh_target"]][c["effort"]] += 1

# 样本示例（每个高频 Sh* 目标取前若干 file:line）
sample_by_target = {}
for c in candidates:
    t = c["sh_target"]
    if t not in sample_by_target:
        sample_by_target[t] = []
    if len(sample_by_target[t]) < 6:
        sample_by_target[t].append(f"{c['file']}:{c['line']}")

# ---------- 5. 写出中间数据 ----------
data = {
    "scan_mode": "code-only：注释/KDoc、字符串字面量内容已抹空，import 行已跳过（行号保持原样）",
    "total_composable": total_composable,
    "shadcn_count": shadcn_count,
    "shwidget_count": len(shwidget_files),
    "shwidget_files": sorted(shwidget_files),
    "scanned": scanned,
    "heavy": heavy, "partial": partial, "selfw": selfw, "m3_files": m3_files,
    "m3_file_list": sorted(r["file"] for r in records if r["m3"]),
    "sh_using": sh_using,
    "dir_agg": dir_agg, "cat_agg": cat_agg,
    "prim_counter": prim_counter, "sh_target_counter": sh_target_counter,
    "top_cand_files": top_cand_files,
    "widget_prim_counter": widget_prim_counter,
    "effort_by_target": effort_by_target,
    "sample_by_target": sample_by_target,
    "false_positive": {
        "raw_candidates": raw_cand_total[0],
        "kept_candidates": len(candidates),
        "removed": raw_cand_total[0] - len(candidates),
        "by_primitive": dict(sorted(fp_by_prim.items(), key=lambda x: -x[1])),
    },
    "all_migration_points": candidates,
    "records": records,
}
with open(os.path.join(REPORTS, "compose_ui_data.json"), "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)

# CSV：每文件一行
with open(os.path.join(REPORTS, "compose_ui_classification.csv"), "w", encoding="utf-8-sig", newline="") as f:
    w = csv.writer(f)
    w.writerow(["file", "topdir", "category", "class", "m3_leak", "sh_imports", "sh_count", "sh_distinct", "prim_total", "neutral_total"])
    for r in sorted(records, key=lambda x: (x["topdir"], x["file"])):
        w.writerow([r["file"], r["topdir"], r["category"], r["class"], r["m3"],
                    r["sh_imports"], r["sh_count"], "|".join(r["sh_distinct"]),
                    r["prim_total"], r["neutral_total"]])

print("=== 扫描完成 ===")
print(f"含 @Composable 的 .kt 总数: {total_composable}")
print(f"Sh* 组件库文件数(ui/shadcn): {shadcn_count}")
print(f"组装层文件数(ui/shwidget): {len(shwidget_files)}")
print(f"参与分类的非 Sh* 文件: {scanned}")
print(f"Sh*-重度: {heavy}  Sh*-部分: {partial}  纯自写: {selfw}")
print(f"存在 M3 泄漏的文件: {m3_files}")
print(f"Sh* 使用率: {sh_using/scanned*100:.1f}%")
print(f"迁移候选条目总数: {len(candidates)}")
print(f"自写原语出现总次数: {sum(prim_counter.values())}")
print(f"旧口径候选数(未清洗): {raw_cand_total[0]} | 剔除假阳性: {raw_cand_total[0] - len(candidates)}")
if fp_by_prim:
    print("假阳性 Top:", ", ".join(f"{k}={v}" for k, v in sorted(fp_by_prim.items(), key=lambda x: -x[1])[:8]))
