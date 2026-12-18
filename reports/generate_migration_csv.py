# -*- coding: utf-8 -*-
"""
从 compose_ui_data.json 的 all_migration_points 生成「Compose UI -> Sh* 迁移任务清单」。
输出：
  - migration_tasks_full.csv     逐 file:line 主清单（逐行一个迁移点）
  - migration_tasks_by_file.csv  文件级汇总
  - migration_tasks_by_target.csv 目标组件级汇总
  - migration_tasks_README.md    说明文档
仅读取 analysis 产物，不改任何业务代码。
"""
import json, csv, os

# 从脚本自身位置推导仓库根（reports/ 的上一级），任意克隆路径可用，不写死本机目录
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPORTS = os.path.join(ROOT, "reports")
JSON_PATH = os.path.join(REPORTS, "compose_ui_data.json")

data = json.load(open(JSON_PATH, encoding="utf-8"))
# 过渡壳排除：AppPageTopBar.kt 基于 M3 TopAppBar 仅为承载 scrollBehavior，
# 而文档规定「滚动收起（scrollBehavior）功能不做」（README.md:8 / Compose重写方案.md:12 / theme-styles.md:148,170）。
# 其迁移属特殊个案，不计入通用清单；若未来迁移，禁止复刻 scrollBehavior。
EXCLUDE = {"ui/widget/components/AppPageTopBar.kt"}
points = [p for p in data["all_migration_points"] if p["file"] not in EXCLUDE]
records = data["records"]

# file -> record 索引
rec_by_file = {r["file"]: r for r in records}

# sh_target -> 对应 M3 原语（反查，取自 m3-to-shadcn-mapping.md / analyze_compose.py PRIMITIVES）
SH_TO_M3 = {
    "ShCard": "Card / Surface / ListItem",
    "ShSeparator": "HorizontalDivider / Divider",
    "ShButton": "Button",
    "ShButton(Ghost)": "TextButton",
    "ShButton(Outline)": "OutlinedButton",
    "ShButton(Secondary)": "FilledTonalButton",
    "ShIconButton": "IconButton",
    "ShIcon": "Icon",
    "ShSwitch": "Switch",
    "ShCheckbox": "Checkbox",
    "ShRadioGroupItem": "RadioButton",
    "ShChip": "FilterChip / AssistChip",
    "ShTabs": "TabRow / ScrollableTabRow / SecondaryTabRow / Tab",
    "ShSpinner": "CircularProgressIndicator",
    "ShProgress": "LinearProgressIndicator",
    "ShBadge/ShCountBadge": "Badge / BadgedBox",
    "ShDialog": "AlertDialog / BasicAlertDialog",
    "ShSheet": "ModalBottomSheet",
    "ShDropdownMenu": "DropdownMenu / DropdownMenuItem",
    "ShSelect": "ExposedDropdownMenuBox",
    "ShInput": "TextField / OutlinedTextField",
    "ShTopBar": "TopAppBar / SmallTopAppBar / CenterAlignedTopAppBar",
    "ShActionBar": "BottomAppBar",
    "ShBottomBar": "NavigationBar",
    "AppScaffold/Column(去M3)": "Scaffold (M3)",
    "ShToast": "Snackbar / SnackbarHost",
    "ShSlider": "Slider",
}

# 类别 -> 优先级
PRIORITY = {"app-widget": ("P1", 1), "screen": ("P2", 2),
            "business-local": ("P3", 3), "theme": ("P4", 4)}

# ---------- 主清单 ----------
rows = []
for p in points:
    f = p["file"]
    rec = rec_by_file.get(f, {})
    cat = rec.get("category", "business-local")
    topdir = rec.get("topdir", "/".join(f.split("/")[:2]))
    prio, rank = PRIORITY.get(cat, ("P3", 3))
    rows.append({
        "优先级": prio, "_rank": rank,
        "类别": cat, "目录": topdir,
        "文件": f, "行号": p["line"],
        "当前M3原语": p["primitive"],
        "建议Sh*组件": p["sh_target"],
        "工作量": p["effort"],
        "代码片段": p["snippet"],
    })

rows.sort(key=lambda r: (r["_rank"], r["目录"], r["文件"], r["行号"]))
for i, r in enumerate(rows, 1):
    r["序号"] = i
    del r["_rank"]

FULL_COLS = ["序号", "优先级", "类别", "目录", "文件", "行号",
             "当前M3原语", "建议Sh*组件", "工作量", "代码片段"]
full_path = os.path.join(REPORTS, "migration_tasks_full.csv")
with open(full_path, "w", encoding="utf-8-sig", newline="") as f:
    w = csv.DictWriter(f, fieldnames=FULL_COLS)
    w.writeheader()
    for r in rows:
        w.writerow({c: r[c] for c in FULL_COLS})

# ---------- 文件级汇总 ----------
by_file = {}
for p in points:
    f = p["file"]
    e = by_file.setdefault(f, {"count": 0, "targets": {}})
    e["count"] += 1
    e["targets"][p["sh_target"]] = e["targets"].get(p["sh_target"], 0) + 1

file_rows = []
for f, e in by_file.items():
    rec = rec_by_file.get(f, {})
    cat = rec.get("category", "business-local")
    topdir = rec.get("topdir", "/".join(f.split("/")[:2]))
    prio, rank = PRIORITY.get(cat, ("P3", 3))
    top3 = " / ".join(sorted(e["targets"], key=lambda t: -e["targets"][t])[:3])
    file_rows.append({
        "_rank": rank, "文件": f, "目录": topdir, "类别": cat,
        "优先级": prio, "M3原语总数": e["count"],
        "不同Sh*目标数": len(e["targets"]), "优先目标(Top3)": top3,
    })
file_rows.sort(key=lambda r: (r["_rank"], r["文件"]))
for r in file_rows:
    del r["_rank"]

FILE_COLS = ["文件", "目录", "类别", "优先级", "M3原语总数", "不同Sh*目标数", "优先目标(Top3)"]
file_path = os.path.join(REPORTS, "migration_tasks_by_file.csv")
with open(file_path, "w", encoding="utf-8-sig", newline="") as f:
    w = csv.DictWriter(f, fieldnames=FILE_COLS)
    w.writeheader()
    for r in file_rows:
        w.writerow(r)

# ---------- 目标组件级汇总（基于已过滤 points 重算，保证与 full 清单一致） ----------
effort_by_target = {}
for p in points:
    t = p["sh_target"]
    e = effort_by_target.setdefault(t, {"total": 0, "simple": 0, "medium": 0, "complex": 0})
    e["total"] += 1
    e[p["effort"]] += 1
target_files = {}
for p in points:
    target_files.setdefault(p["sh_target"], set()).add(p["file"])

tgt_rows = []
for t, e in effort_by_target.items():
    tgt_rows.append({
        "建议Sh*组件": t,
        "对应M3原语(反查)": SH_TO_M3.get(t, t),
        "总数": e.get("total", 0),
        "simple": e.get("simple", 0),
        "medium": e.get("medium", 0),
        "complex": e.get("complex", 0),
        "涉及文件数": len(target_files.get(t, set())),
    })
tgt_rows.sort(key=lambda r: -r["总数"])

TGT_COLS = ["建议Sh*组件", "对应M3原语(反查)", "总数", "simple", "medium", "complex", "涉及文件数"]
tgt_path = os.path.join(REPORTS, "migration_tasks_by_target.csv")
with open(tgt_path, "w", encoding="utf-8-sig", newline="") as f:
    w = csv.DictWriter(f, fieldnames=TGT_COLS)
    w.writeheader()
    for r in tgt_rows:
        w.writerow(r)

# ---------- README ----------
total = len(points)
n_files = len(by_file)
n_targets = len(effort_by_target)
p1 = sum(1 for r in rows if r["优先级"] == "P1")
p2 = sum(1 for r in rows if r["优先级"] == "P2")
p3 = sum(1 for r in rows if r["优先级"] == "P3")
p4 = sum(1 for r in rows if r["优先级"] == "P4")
raw_total = len(data["all_migration_points"])

readme = f"""# Compose UI → Sh* 迁移任务清单

> 由 `reports/analyze_compose.py` 全量扫描生成，配合 `docs/compose_ui_analysis.md` 使用。
> 数据源：`reports/compose_ui_data.json`（`all_migration_points`，共 **{total}** 个迁移点）。
> 本清单**仅列出待迁移位置**，不修改任何 `.kt` 业务代码。

## 交付文件
| 文件 | 说明 | 行数 |
|------|------|------|
| `migration_tasks_full.csv` | 主清单，每行一个 `文件:行号` 迁移点 | {total} |
| `migration_tasks_by_file.csv` | 文件级汇总（含 ≥1 个迁移点的文件） | {n_files} |
| `migration_tasks_by_target.csv` | 目标 Sh* 组件级汇总（{n_targets} 类） | {n_targets} |

## 列含义（full CSV）
- **序号**：全局序号（按优先级→目录→文件→行号排序）。
- **优先级 / 类别**：`P1=app-widget`（迁移一次普惠全站）、`P2=screen`、`P3=business-local`、`P4=theme`。
- **目录 / 文件 / 行号**：待迁移代码位置。
- **当前M3原语**：当前自写的 Material3 / foundation 原语。
- **建议Sh*组件**：项目 `ui/shadcn/` 中的对应组件（映射见 `docs/project-rules/compose/m3-to-shadcn-mapping.md`）。
- **工作量**：`simple / medium / complex`（沿用原分析口径）。
- **代码片段**：命中行原文（截断 120 字），便于快速定位。

## 优先级分布
- P1 app-widget：**{p1}** 点 — 最高杠杆，建议优先。
- P2 screen：**{p2}** 点。
- P3 business-local：**{p3}** 点。
- P4 theme：**{p4}** 点 — 多为 `MaterialTheme` 颜色/排版引用，迁移方式不同于构件替换（改走 `LocalAppColorTokens` / `ReedenTypeScale`），单列置后。

## 排除项（已随文件删除消失，不再是待办）
- ~~`ui/widget/components/AppPageTopBar.kt`~~：**该文件已不存在**。2026-10-20 原文件重命名为 `ui/shwidget/PageTopBar.kt`（属组装层，本就不参与业务文件扫描），2026-10-21 内部改挂 `ShTopBar` 完成去 M3。
  - 原先它基于 M3 `TopAppBar` 且仅为承载**滚动收起（scrollBehavior）**，而文档规定「滚动收起功能不做」（`docs/project-rules/compose/README.md:8`、`docs/architecture/Compose重写方案.md:12`、`theme-styles.md:156/177`），故其 7 个迁移点在生成时就已剔除，不计入通用清单。
  - 现在这 7 个点已随文件删除**彻底消失**，无需再跟踪。
- **约束**：存量页面走 `ui/shwidget/PageTopBar`（`ShTopBar` 薄封装）；新页面一律直接用 `ShTopBar`，**严禁复刻 scrollBehavior**。
- 代码口径清洗后 `all_migration_points` 为 **{raw_total}** 个候选（注释 / 字符串 / import 假阳性已剔除），本清单对应 **{total}** 行；清单为空即表示业务代码侧已无待替换的 M3 原语。

## 分批推进建议
1. **先吃 P1**：`ui/widget/` 的 App 级控件（~~AppScaffold~~ 已于 2026-10-21 去 M3 / AppBookCover 等）内部重挂 Sh*，一次迁移普惠全站调用页。
2. **再按文件密度**：`migration_tasks_by_file.csv` 已按优先级排序，单文件候选最多的（如 `ui/upload/DirectLinkUploadScreen.kt`、`ui/book/source/check/CheckSourceScreen.kt`）可整屏一次性改造。
3. **参照样板**：项目已落地 5 个去 M3 页（见分析报告 §7），迁移时对齐其写法。
4. **每改一处**对照 `m3-to-shadcn-mapping.md` 的 Checklist：颜色→`LocalAppColorTokens`、字号→`ReedenTypeScale`、间距→`AppSpacing`、图标→Lucide。

## 注意
- 优先级为脚本机械标注（基于文件类别），团队可按实际风险自行调整顺序。
- `theme` 类（P4）大部分是 `MaterialTheme.colorScheme.*` 引用，不属于"构件替换"而是"主题令牌替换"，请勿机械套用 Sh* 组件。
- 如需更新数据：先重跑 `analyze_compose.py`，再跑本脚本。
"""

readme_path = os.path.join(REPORTS, "migration_tasks_README.md")
with open(readme_path, "w", encoding="utf-8") as f:
    f.write(readme)

print("=== 迁移任务清单生成完成 ===")
print(f"full CSV 行数 (应={total}): {len(rows)}")
print(f"by_file CSV 文件数: {n_files}")
print(f"by_target CSV 行数: {n_targets}  合计总数(应={total}): {sum(r['总数'] for r in tgt_rows)}")
print(f"优先级分布 P1={p1} P2={p2} P3={p3} P4={p4}")
print("输出:", full_path, file_path, tgt_path, readme_path)
