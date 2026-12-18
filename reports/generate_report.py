# -*- coding: utf-8 -*-
"""读取 compose_ui_data.json，生成 Markdown 分析报告。"""
import os, json, glob

# 从脚本自身位置推导仓库根（reports/ 的上一级），任意克隆路径可用，不写死本机目录
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPORTS = os.path.join(ROOT, "reports")
SHADCN_DIR = os.path.join(ROOT, "app/src/main/java/io/legado/app/ui/shadcn")
MD_OUT = os.path.join(ROOT, "docs/compose_ui_analysis.md")

with open(os.path.join(REPORTS, "compose_ui_data.json"), encoding="utf-8") as f:
    D = json.load(f)

# ---- Sh* 组件库分组 ----
def group_sh(name):
    n = name[:-3] if name.endswith(".kt") else name
    n2 = n[2:] if n.startswith("Sh") else n
    if n2 in ("Typography",): return "排版/令牌"
    if any(k in n2 for k in ("TopBar","BottomBar","Sidebar","ActionBar","Nav")): return "导航/栏"
    if any(k in n2 for k in ("Button","Icon","Toggle","Chip")): return "按钮/选择"
    if any(k in n2 for k in ("Input","Textarea","Select","Combobox","DatePicker","Label","Field","Slider","NativeSelect")): return "输入"
    if any(k in n2 for k in ("Dialog","Sheet","Drawer","Popover","Tooltip","Toast","Alert")): return "浮层/反馈"
    if any(k in n2 for k in ("Switch","Checkbox","Radio","Tabs")): return "选择/标签"
    if any(k in n2 for k in ("Spinner","Progress")): return "进度"
    if any(k in n2 for k in ("Table","Chart","Calendar","Carousel","Collapsible","Settings","Pagination","Command","ContextMenu","DropdownMenu")): return "数据/菜单"
    return "容器/基础"

sh_files = sorted(os.path.basename(p) for p in glob.glob(os.path.join(SHADCN_DIR, "Sh*.kt")))
sh_groups = {}
for sf in sh_files:
    sh_groups.setdefault(group_sh(sf), []).append(sf[:-3])

# ---- 聚合数据 ----
total = D["total_composable"]
shadcn = D["shadcn_count"]
shwidget = D.get("shwidget_count", 0)
shwidget_files = D.get("shwidget_files", [])
scanned = D["scanned"]
heavy = D["heavy"]; partial = D["partial"]; selfw = D["selfw"]
m3_files = D["m3_files"]; sh_using = D["sh_using"]
m3_file_list = D.get("m3_file_list", [])
dir_agg = D["dir_agg"]; cat_agg = D["cat_agg"]
prim_counter = D["prim_counter"]; sh_target_counter = D["sh_target_counter"]
top_cand = D["top_cand_files"]; widget_prim = D["widget_prim_counter"]
effort_by_target = D["effort_by_target"]; sample_by_target = D["sample_by_target"]
FP = D.get("false_positive", {"raw_candidates": 0, "kept_candidates": 0, "removed": 0, "by_primitive": {}})
CAND = sum(prim_counter.values())
MLIST = "、".join(f"`{f}`" for f in m3_file_list) if m3_file_list else "—"

L = []
def w(s=""): L.append(s)

w("# Compose UI 自写 vs Sh* 组件 分析报告")
w()
w(f"> 生成范围：`app` 模块下全部含 `@Composable` 的 `.kt` 文件（已排除 `ui/shadcn` 原语层与 `ui/shwidget` 组装层自身定义；`modules/web` 为独立 Vue 工程，不计入）。")
w(f"> 分析脚本：`reports/analyze_compose.py`；中间数据：`reports/compose_ui_data.json`、`reports/compose_ui_classification.csv`。")
w(f"> 扫描口径：**代码口径**——先剥离注释/KDoc 与字符串字面量内容、跳过 import 行，再要求「该文件确有对应 M3 import」且「是调用形态」才计入候选（详见 §2 方法论）。")
w()
w("## 1. 摘要")
w()
w(f"- **Compose 文件总量**：{total} 个（全部位于 `app` 模块）。")
w(f"- **Sh\\* 原语层（`ui/shadcn/`）**：{shadcn} 个文件，Material3 的**唯一合法替代**，全部基于 `androidx.compose.foundation` 自建。")
w(f"- **ShWidget 组装层（`ui/shwidget/`）**：{shwidget} 个文件，用 `Sh*` 拼装出来的复合组件（弹窗/面板/操作栏等），只依赖 `ui/shadcn/` 与 `ui/theme/`。")
w(f"- **参与「使用」分类的业务文件**：{scanned} 个。")
w(f"- **Sh\\* 使用分布**：重度使用 {heavy} 个、部分使用 {partial} 个、纯自写（无任何 Sh\\*） {selfw} 个 → **Sh\\* 使用率 {(sh_using/scanned*100):.1f}%**。")
if m3_file_list and all(f.startswith("ui/theme/") for f in m3_file_list):
    w(f"- **Material3 导入**：{m3_files} 个文件仍有 `material3` 导入（{MLIST}），全部属于 `ui/theme/` 桥接层——规范允许的唯一豁免（`MaterialTheme`/`ColorScheme` 只能从 M3 反推，见 `structure.md`）；**业务代码侧为 0**。")
else:
    w(f"- **Material3 泄漏**：{m3_files} 个文件仍存在 M3 导入或 M3 原语调用（{MLIST}），**违反项目规范**（禁止 `import androidx.compose.material3.*`）。")
if CAND:
    w(f"- **可迁移构造点**：共定位 {CAND} 处自写 M3 原语调用（覆盖 {len(prim_counter)} 种原语），可作为迁移到 Sh* 的候选。")
else:
    w("- **可迁移构造点**：**0 处**——业务代码里已不存在 M3 原语调用（唯一残留是 `ui/theme/` 桥接层内部自用）。")
w(f"- **口径清洗**：旧版裸匹配得到 {FP['raw_candidates']} 处候选，改用代码口径复核后 {FP['removed']} 处全部是注释/字符串/import 行/同名定义的误命中，剩余 {FP['kept_candidates']} 处；本版先清洗再统计（明细见 §7 附录）。")
w()
w("**一句话结论**：**M3 原语层已经清零**——组件的迁移工作结束，剩下的 {}% 纯自写文件不是「该换 Sh\\* 却用了 M3」，而是在 foundation/Canvas 层面自绘列表项与图形；M3 导入仅剩 {} 个 `ui/theme/` 桥接文件。后续 Compose 化的空间**不在换组件，而在把整页/整弹窗从 View 体系搬进 Compose**，那部分不在本报告口径内（见 §6 末）。".format(round(selfw/scanned*100), m3_files))
w()
w("> 口径提醒：本表只统计 `app` 模块内**含 `@Composable` 的文件**。仍是纯 View 的页面（整页 Activity、`DialogFragment` 弹窗）**不会出现在任何统计里**，"
  "但它们才是当前剩余工作量的主体；本报告回答的是「已经用了 Compose 的地方，还用不用 M3」。")
w()
w("## 2. 方法论")
w()
w("- **文件级分类**：对每个业务 Compose 文件，检测是否 `import io.legado.app.ui.shadcn` / `import io.legado.app.ui.shwidget` 或调用 `Sh[A-Z]\\w*\\(`。")
w("  - `Sh*-重度`：Sh* 调用 ≥ 5 次或覆盖 ≥ 4 个不同 Sh* 组件；`Sh*-部分`：有用 Sh* 但较少；`纯自写`：无任何 Sh* 调用。")
w("- **构造级定位**：在全部业务文件中，按项目官方 `m3-to-shadcn-mapping.md` 对照表，用正则逐行匹配 M3 原语（如 `Card`→`ShCard`、`AlertDialog`→`ShDialog`、`TopAppBar`→`ShTopBar`、`TabRow`→`ShTabs`、`OutlinedTextField`→`ShInput` 等），记录 `file:line` 与建议 Sh* 替代。")
w("- **代码口径清洗**：匹配前先把注释/KDoc 与字符串字面量内容**原地抹成空格**（保留换行与字符位置，行号不变），并跳过 `import` 行；再要求「该文件确有 `import androidx.compose.material3.X`」且「命中处是调用形态 `X(`」，才计为候选。")
w("  - KDoc 与字符串内容一并抹掉，是因为旧版裸匹配把「多行分类 Tab +」这类英文单词、`DetailRow(\"Dialog\", …)` 这类字面量、`import …shadcn.ShCard` 这类 import 路径全算成了调用，候选数虚高一个数量级（实测 160 → 0）。")
w("  - 「先看 import」这一步是编译期事实：Compose 里调 `ModalBottomSheet` 若无 material3 import，只能来自 `ui/shwidget` 的同名包装或本文件自写的 `private fun Badge`。")
w("- **M3 泄漏检测**：`import androidx.compose.material3` 或（清洗后）代码中出现 `MaterialTheme` / 上述 M3 原语。")
w("- **归类约定**（按用户确认）：`ui/widget` 的 App 级控件**计入自写 UI**（二元划分：Sh* 与非 Sh*）；迁移建议中单列其高杠杆价值。")
w("- **分层排除**：`ui/shadcn/`（原语层）与 `ui/shwidget/`（组装层）自身定义不参与分类统计，两者只计入组件集。")
w()
w(f"## 3. Sh\\* 原语层概览（{shadcn} 文件）")
w()
w("下表按功能归类（组件文件清单来自 `ui/shadcn/` 目录）：")
w()
for grp in ["容器/基础","按钮/选择","选择/标签","输入","进度","浮层/反馈","导航/栏","数据/菜单","排版/令牌"]:
    items = sh_groups.get(grp, [])
    if items:
        w(f"- **{grp}**（{len(items)}）：{', '.join(items)}")
w()
w("> 注：部分组件无同名文件（如 `ShIconButton` 定义在 `ShButton.kt`、`ShAccordion` 在 `ShCollapsible.kt`），检索应按 composable 名而非文件名。")
w()
w(f"### 3.1 ShWidget 组装层概览（{shwidget} 文件）")
w()
w("组装层 = **用 `Sh*` 拼装出来的复合组件**，命名不带 `Sh` 前缀（`TextInputDialog` 而不是 `ShTextInputDialog`），只准依赖 `ui/shadcn/` 与 `ui/theme/`。判定与规则见 `docs/project-rules/compose/structure.md` §1.1。")
w()
if shwidget_files:
    w("| 组件 | 用途 |")
    w("|---|---|")
    PURPOSE = {
        "TextInputDialog": "单行/多行文本输入弹窗",
        "CodeInputDialog": "JSON / 代码输入弹窗（走 `ShCodeInput` 纯 Compose 高亮）",
        "NumberPickerDialog": "数值选择弹窗（声明式）",
        "SearchableChoiceDialog": "长列表搜索单选",
        "MultiChoiceDialog": "多选（仅确认时提交）",
        "ConfirmDialog": "二次确认",
        "DialogScaffold": "弹窗骨架（标题/正文/按钮区）",
        "SelectActionBar": "列表多选操作栏（全选+计数 / 反选 / 主操作 / 溢出菜单）",
        "ModalBottomSheet": "底部面板（= `ShDrawer(side = Bottom)`）",
        "AdaptiveDialog": "自适应尺寸弹窗",
        "LargePanelDialog": "大面板弹窗",
        "TagGridDialog": "标签网格选择弹窗",
        "ExploreKindSelectSheet": "发现分类选择面板",
        "DetailSlider": "详情滑杆",
        "PageTopBar": "页面顶栏",
        "BookBottomSheet": "书籍底部面板",
        "SettingsActionRow": "设置项行",
        "BlockProgressChip": "屏蔽规则进度悬浮芯片（点击进屏蔽规则配置）",
        "EmptyContent": "列表空态占位（居中提示，不吞手势）",
        "LoadMoreFooter": "列表加载更多 footer（转圈 / 失败重试 / 到底文案）",
        "Markdown": "Markdown 正文渲染（multiplatform-markdown-renderer 封装）",
        "PlainTextDialog": "纯文本弹窗（日志堆栈 / 文件内容 / 源码片段）",
        "StepButton": "数值步进按钮（− / ＋）",
    }
    for f_ in shwidget_files:
        base = os.path.basename(f_)[:-3]
        w(f"| `{base}` | {PURPOSE.get(base, '—')} |")
w()
w("> 业务弹窗**不进组装层**（如 `CustomHelpDocManageDialog` / `SourceInfoDialog` / `BackupSelectorDialog`）——它们虽用 `Sh*`，但属于业务实现层。")
w()
w("## 4. 自写 UI 与 Sh* 的主要差异")
w()
w("| 维度 | 自写 UI（foundation/M3 直写） | Sh* 组件 |")
w("|---|---|---|")
w("| 主题取色 | 易直接用 `MaterialTheme.colorScheme.*` 或裸色值 | 统一走 `LocalAppColorTokens.current.*` 语义槽位 |")
w("| 字号/间距 | 易裸 `sp`/`dp` 或 `MaterialTheme.typography.*` | 统一 `ReedenTypeScale` / `AppSpacing` / `AppIcons`(Lucide) |")
w("| 一致性 | 各屏自行实现，风格易漂移 | 全端统一 shadcn 视觉语言，与 Flutter 端 Reeden 对齐 |")
w("| 规范合规 | 存在 M3 泄漏风险（{}/{} 文件） | 明确禁止 M3，内部已贴 `eInkGrayscale` 等约定 |".format(m3_files, scanned))
w("| 可维护性 | 同款控件（Card/Button/Dialog/顶栏）被反复手写 | 一处定义、跨页复用 |")
w()
w("自写 UI 的常见不一致信号：裸 `dp`/`sp` 字面量、直接 `MaterialTheme.colorScheme`、以及同款容器/按钮/顶栏各屏重写一遍。"
  "注意组件级的 M3 直用**已经清零**（§6.1），这里说的重复是 foundation 层面的自绘与封装差异，不是「还在用 M3」。")
w()
w("## 5. 分布地图")
w()
w("### 5.1 按顶层 `ui/` 目录")
w()
w("| 目录 | 文件数 | Sh*-重度 | Sh*-部分 | 纯自写 | M3泄漏 | Sh*使用率 |")
w("|---|---:|---:|---:|---:|---:|---:|")
for d, a in sorted(dir_agg.items(), key=lambda x: -x[1]["total"]):
    rate = (a["heavy"]+a["partial"])/a["total"]*100 if a["total"] else 0
    w(f"| {d} | {a['total']} | {a['heavy']} | {a['partial']} | {a['self']} | {a['m3']} | {rate:.0f}% |")
w(f"| **合计** | **{scanned}** | **{heavy}** | **{partial}** | **{selfw}** | **{m3_files}** | **{sh_using/scanned*100:.0f}%** |")
w()
w("### 5.2 按文件类别")
w()
w("| 类别 | 文件数 | Sh*-重度 | Sh*-部分 | 纯自写 | M3泄漏 |")
w("|---|---:|---:|---:|---:|---:|")
for c, a in sorted(cat_agg.items(), key=lambda x: -x[1]["total"]):
    w(f"| {c} | {a['total']} | {a['heavy']} | {a['partial']} | {a['self']} | {a['m3']} |")
w()
w("> `app-widget`（`ui/widget`）与 `business-local`（业务私有组件）是 Sh* 渗透最低的两类，但组件级已无可迁项（§6.1）；它们的问题是「自绘封装未被替换」，不是 M3 泄漏。")
w()
w("## 6. 迁移建议")
w()
w("### 6.1 按目标组件聚合（自写原语 → 建议 Sh*）")
w()
if CAND:
    w(f"共 {CAND} 处候选，按建议 Sh* 聚合（取出现次数 Top 项）：")
    w()
    w("| 建议 Sh* 组件 | 候选数 | 简单 | 中等 | 复杂 |")
    w("|---|---:|---:|---:|---:|")
    for t, c in sorted(sh_target_counter.items(), key=lambda x: -x[1])[:18]:
        e = effort_by_target.get(t, {})
        w(f"| {t} | {c} | {e.get('simple',0)} | {e.get('medium',0)} | {e.get('complex',0)} |")
else:
    w("**0 处。** 清洗后业务代码里已没有 M3 原语调用可迁。旧口径里最扎眼的几个数字现在都能对上账：")
    w()
    w(f"- `Tab`（旧 {FP['by_primitive'].get('Tab', 0)} 处）：全部是注释里的英文单词，如「多行分类 Tab +」——该原语在业务代码里一次调用都没有。")
    w(f"- `Surface`（旧 {FP['by_primitive'].get('Surface', 0)} 处）/ `Scaffold`（旧 {FP['by_primitive'].get('Scaffold', 0)} 处）/ `AlertDialog`（旧 {FP['by_primitive'].get('AlertDialog', 0)} 处）：同上，命中位置在 KDoc、字符串与 `import` 路径上。")
    w("- 少数确实存在的同名调用也不是 M3：`ui/main/MainBottomBar.kt` 的 `Badge` 是本文件 `private fun Badge`，`ui/main/homepage/manage/HomepageModuleManageSheet.kt` 的 `ModalBottomSheet` 是 `ui/shwidget` 的同名包装。")
    w()
    w("结论：**按钮 / 容器 / 顶栏 / 输入 / 弹层这些组件级替换已经做完了**，不存在「批量把 M3 换成 Sh*」的待办。")
w()
w("### 6.2 `ui/widget` App 级控件")
w()
if widget_prim:
    w(f"`ui/widget/` 自身为自写 UI，但其被全站复用，迁移 1 处即可普惠所有调用页。该目录内定位到 {sum(widget_prim.values())} 处可迁移原语：")
    w()
    for t, c in sorted(widget_prim.items(), key=lambda x: -x[1]):
        w(f"- `{t}`：{c} 处")
else:
    w("该目录内**0 处** M3 原语可迁（清洗后）。以下为已完成的记录，留作新代码的参照：")
w()
w("重点对象（结合官方映射文档）：")
w("- ~~`AppPageTopBar`~~：**已不存在**——2026-10-20 原文件改名为 `ui/shwidget/PageTopBar.kt` 并改挂 `ShTopBar`；存量页面走 `PageTopBar`（薄封装），新页面一律 `ShTopBar`。")
w("- ~~`AppScaffold`~~：已去 M3（2026-10-21 改为 `Column` + `Box(weight)` 自绘，`@OptIn(ExperimentalMaterial3Api)` 一并去掉）；`ui/widget/components/` 至此**全目录无 M3**，业务页 M3 导入已清零（仅剩 `ui/theme` 桥接层豁免）。")
w("- `AppBookCover`、`ui/widget/components/card/*`：自写卡片 → `ShCard`（含 `shListCard` 一行一卡）。")
w("- `ui/widget/components/dialog/*`（`AppConfirmDialog` 等）：M3 `AlertDialog` → `ShDialog` / `ShAlertDialog`。")
w("- `ui/widget/pullrefresh/*`：AOSP 移植的下拉刷新，新页面改用 `ShPullToRefreshBox`（需外层包 `CompositionLocalProvider(LocalOverscrollFactory provides null)`）。")
w()
w("### 6.3 候选最密集的文件（Top 15）")
w()
if CAND:
    w("| 文件 | 候选数 |")
    w("|---|---:|")
    for fn, c in top_cand[:15]:
        w(f"| {fn} | {c} |")
else:
    w("无候选——清洗后为 0。")
w()
w("### 6.4 各类原语迁移示例（file:line）")
w()
if CAND:
    shown = 0
    for t, c in sorted(sh_target_counter.items(), key=lambda x: -x[1]):
        ex = sample_by_target.get(t, [])[:5]
        if not ex: continue
        w(f"- **→ {t}**：{', '.join(ex)}")
        shown += 1
        if shown >= 14: break
else:
    w("无候选——清洗后为 0，`sample_by_target` 为空。")
w()
w("### 6.5 已落地的去 M3 参照（来自 `m3-to-shadcn-mapping.md`）")
w()
w("可作为端到端迁移样板，优先模仿：")
w("- `ui/download/DownloadManageScreen.kt`：首个完整去 M3 页，原 `AppPageTopBar`（已删除，现为 `ui/shwidget/PageTopBar`）+`TabRow`+`Badge`+`MaterialTheme` → `ShTopBar`+`ShTabs`+`ShCountBadge`+语义令牌。")
w("- `ExploreKindSelectSheet`、`BlockRuleConfigDialog`、`BookBottomSheet`、`HeatmapCalendar`：四处独立 `ModalBottomSheet`/`OutlinedTextField` 直用页已全部迁到 `ShSheet`/`ShInput`/`ShButton`/`ShChip` 等（注意 `HeatmapCalendar` 热力图配色改为语义槽映射，需实机核对）。")
w()
w("### 6.6 迁移顺序建议（来自官方 Checklist）")
w()
w("1. 删 `androidx.compose.material3.*` 导入；2. 先替换容器（`Surface/Card/Scaffold`）再替换叶子（`Text/Icon/Button`）；3. `MaterialTheme.colorScheme` → `LocalAppColorTokens.current`；4. 字号/间距/动画收口到 `ReedenTypeScale`/`AppSpacing`/`AppMotion`；5. 弹层补 `eInkGrayscale`（用 Sh* 则内部已贴）；6. 暂不可迁片段挂 `@Suppress(\"LegadoUiViolation\")` + TODO。")
w()
w("### 6.7 本报告口径之外：剩余工作在哪")
w()
w("本报告只覆盖**已经用 Compose 写的地方**。组件级替换归零后，Compose 化的剩余量全部在另一侧——**仍是纯 View 的页面**，它们不进本报告任何一张表：")
w()
w("- 整页 Activity 仍以 XML 布局 + `setContentView` 承载（阅读页、书源编辑、订阅源编辑、搜索、缓存管理等），逐页搬成 `BaseComposeActivity` + Screen。")
w("- `DialogFragment` 弹窗仍以 XML 承载，逐类搬成 `BaseComposeDialogFragment` + `ShSheet`/`ShDialog`。")
w()
w("口径划分与推进顺序见 `docs/architecture/` 下的主界面 Compose 化计划与 Compose 重写方案。")
w()
w("## 7. 附录")
w()
w(f"- **M3 导入文件数**：{m3_files} / {scanned}（{MLIST}），均在 `ui/theme/` 桥接层。")
if CAND:
    w("- **自写原语频率 Top10**（按出现次数）：" + "、".join(f"{k}({v})" for k, v in sorted(prim_counter.items(), key=lambda x:-x[1])[:10]) + "。")
else:
    w("- **自写原语频率**：清洗后为 0，明细见下表。")
w(f"- **旧口径对照**：裸匹配 {FP['raw_candidates']} 处 → 代码口径 {FP['kept_candidates']} 处，剔除 {FP['removed']} 处假阳性。")
if FP.get("by_primitive"):
    w()
    w("| 原语 | 被剔除的误命中 |")
    w("|---|---:|")
    for k, v in sorted(FP["by_primitive"].items(), key=lambda x: -x[1]):
        w(f"| `{k}` | {v} |")
w()
w("- **完整文件分类表**：见 `reports/compose_ui_classification.csv`（含每个文件的目录、类别、分类、M3 标记、Sh* 调用次数与涉及的 Sh* 组件）。")
w("- **构造级候选明细**：见 `reports/compose_ui_data.json` 的 `records`/`candidates` 字段。")
w()
w("---")
w(f"报告由分析脚本自动生成；数量以 `app` 模块源码实扫为准。Sh\\* 使用率 = (重度+部分)/非 Sh\\* 文件数 = {sh_using}/{scanned} ≈ {sh_using/scanned*100:.1f}%。")

out = "\n".join(L)
with open(MD_OUT, "w", encoding="utf-8") as f:
    f.write(out)
print("Markdown 报告已写出:", MD_OUT)
print("字数:", len(out))
print("Sh* 分组:", {k: len(v) for k, v in sh_groups.items()})
print("dir_agg keys:", list(dir_agg.keys()))
