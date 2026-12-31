# Compose UI 规范 — 总纲

> 本目录 10 个文件中，前 8 个均为原 `UI-ARCHITECTURE.md`（2026-08-19）拆分产物，章节编号沿用原编号，跨文件引用按「文件名 §编号」格式书写；[material3.md](./material3.md) 是 2026-12-15 新增的现行 M3 规范，取代已删除的旧 M3 → Sh* 对照文档。各文件共用的通用约定收在这里，避免多处重复维护。

## 通用约定

- **生效范围**：`io.legado.app` 包及以下所有代码。
- **组件体系（2026-12-15 起）**：新代码直用 Material 3（`androidx.compose.material3`），配色取 `MaterialTheme.colorScheme`——由主题配色的 M3 角色色经官方色板生成（编辑配色页选一个主题色 seed 自动衍生日 / 夜整套角色色，可逐项微调），不取系统 Material You 动态色。规范见 [material3.md](./material3.md)。`ui/shadcn/` 的 Sh* 只服务未迁移的存量页与无 M3 等价的功能组件；不要再以「M3 禁用」约束新代码。
- _*分层（存量 Sh* 体系）\**：未迁移页面仍按 **Sh\* 原语（`ui/shadcn/`）→ ShWidget 组装（`ui/shwidget/`）→ 业务实现** 三层组织，判定标准与命名规则见 [structure.md](./structure.md) §1.1；新 M3 页面直接消费 M3 原语，不必经过 Sh_ 层。
- **执行方式**：`migration-review.md` §14.1 标 [机器] 的条目，其 CI/lint 强制机制（`tools/lint-rules/` 独立模块）**尚未建立**，现阶段统一按 [人工] 处理——Code Review 人工对照，不达标 PR 打回；机器强制落地前，不要假设违规会被构建拦截。
- **老代码策略**：分阶段迁移，过渡期豁免方式见 `migration-review.md` §13。

## 文件清单

| 文件                                             | 原章节       | 主题                                                                             |
| ------------------------------------------------ | ------------ | -------------------------------------------------------------------------------- |
| [structure.md](./structure.md)                   | §1/2/3/11/12 | 目录结构、命名、API 契约、组件拆分                                               |
| [state-events.md](./state-events.md)             | §4/5/6       | 状态管理、事件、错误处理                                                         |
| [theme-styles.md](./theme-styles.md)             | §7           | 颜色、dimens、图片、字体、字符串、动画、点击反馈、数量角标、面板容器色           |
| [performance.md](./performance.md)               | §8           | Recomposition 防范、列表性能                                                     |
| [navigation-preview.md](./navigation-preview.md) | §9/10        | 导航约定、Preview 规范                                                           |
| [accessibility.md](./accessibility.md)           | §15          | 无障碍                                                                           |
| [testing.md](./testing.md)                       | §16          | Compose / ViewModel 测试                                                         |
| [migration-review.md](./migration-review.md)     | §13/14/17    | 迁移三阶段、Review Checklist、违规示例                                           |
| [material3.md](./material3.md)                   | 补充         | Material 3 主题、组件、弹窗、滚动、迁移清单与常见坑（2026-12-15 新增，现行口径） |
