# Compose UI → Sh* 迁移任务清单

> 由 `reports/analyze_compose.py` 全量扫描生成，配合 `docs/compose_ui_analysis.md` 使用。
> 数据源：`reports/compose_ui_data.json`（`all_migration_points`，共 **0** 个迁移点）。
> 本清单**仅列出待迁移位置**，不修改任何 `.kt` 业务代码。

## 交付文件

| 文件                            | 说明                                | 行数 |
| ------------------------------- | ----------------------------------- | ---- |
| `migration_tasks_full.csv`      | 主清单，每行一个 `文件:行号` 迁移点 | 0    |
| `migration_tasks_by_file.csv`   | 文件级汇总（含 ≥1 个迁移点的文件）  | 0    |
| `migration_tasks_by_target.csv` | 目标 Sh* 组件级汇总（0 类）         | 0    |

## 列含义（full CSV）

- **序号**：全局序号（按优先级→目录→文件→行号排序）。
- **优先级 / 类别**：`P1=app-widget`（迁移一次普惠全站）、`P2=screen`、`P3=business-local`、`P4=theme`。
- **目录 / 文件 / 行号**：待迁移代码位置。
- **当前M3原语**：当前自写的 Material3 / foundation 原语。
- **建议Sh*组件**：项目 `ui/shadcn/` 中的对应组件（映射见 `docs/project-rules/compose/m3-to-shadcn-mapping.md`）。
- **工作量**：`simple / medium / complex`（沿用原分析口径）。
- **代码片段**：命中行原文（截断 120 字），便于快速定位。

## 优先级分布

- P1 app-widget：**0** 点 — 最高杠杆，建议优先。
- P2 screen：**0** 点。
- P3 business-local：**0** 点。
- P4 theme：**0** 点 — 多为 `MaterialTheme` 颜色/排版引用，迁移方式不同于构件替换（改走 `LocalAppColorTokens` / `ReedenTypeScale`），单列置后。

## 排除项（已随文件删除消失，不再是待办）

- ~~`ui/widget/components/AppPageTopBar.kt`~~：**该文件已不存在**。2026-10-20 原文件重命名为 `ui/shwidget/PageTopBar.kt`（属组装层，本就不参与业务文件扫描），2026-10-21 内部改挂 `ShTopBar` 完成去 M3。
  - 原先它基于 M3 `TopAppBar` 且仅为承载**滚动收起（scrollBehavior）**，而文档规定「滚动收起功能不做」（`docs/project-rules/compose/README.md:8`、`docs/architecture/Compose重写方案.md:12`、`theme-styles.md:156/177`），故其 7 个迁移点在生成时就已剔除，不计入通用清单。
  - 现在这 7 个点已随文件删除**彻底消失**，无需再跟踪。
- **约束**：存量页面走 `ui/shwidget/PageTopBar`（`ShTopBar` 薄封装）；新页面一律直接用 `ShTopBar`，**严禁复刻 scrollBehavior**。
- 代码口径清洗后 `all_migration_points` 为 **0** 个候选（注释 / 字符串 / import 假阳性已剔除），本清单对应 **0** 行；清单为空即表示业务代码侧已无待替换的 M3 原语。

## 分批推进建议

1. **先吃 P1**：`ui/widget/` 的 App 级控件（~~AppScaffold~~ 已于 2026-10-21 去 M3 / AppBookCover 等）内部重挂 Sh*，一次迁移普惠全站调用页。
2. **再按文件密度**：`migration_tasks_by_file.csv` 已按优先级排序，单文件候选最多的（如 `ui/upload/DirectLinkUploadScreen.kt`、`ui/book/source/check/CheckSourceScreen.kt`）可整屏一次性改造。
3. **参照样板**：项目已落地 5 个去 M3 页（见分析报告 §7），迁移时对齐其写法。
4. **每改一处**对照 `m3-to-shadcn-mapping.md` 的 Checklist：颜色→`LocalAppColorTokens`、字号→`ReedenTypeScale`、间距→`AppSpacing`、图标→Lucide。

## 注意

- 优先级为脚本机械标注（基于文件类别），团队可按实际风险自行调整顺序。
- `theme` 类（P4）大部分是 `MaterialTheme.colorScheme.*` 引用，不属于"构件替换"而是"主题令牌替换"，请勿机械套用 Sh* 组件。
- 如需更新数据：先重跑 `analyze_compose.py`，再跑本脚本。
