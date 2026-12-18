# widget/ — 配置管理通用零件（Compose）

配置管理页共享的通用 Composable 组件，采用组合模式而非继承模式实现复用。

## 文件说明

| 文件                      | 用途                                                                                                                                                  |
| ------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ConfigManageScaffold.kt` | Scaffold + TopAppBar 骨架，含返回行为、多选/普通模式 actions 插槽、多选底栏插槽。                                                                     |
| `SegmentedTabRow.kt`      | 泛型胶囊分段 Tab 行（滑动指示器版），视觉态由连续 `progress: Float` 驱动，滑块随 Slider 逐帧跟随滑动，文字/图标激活色过半切换，选中色跟随应用主色调。 |

## 历史沿革（删过什么，为什么）

原先本目录还有 `ConfigManageState.kt` / `DayNightPager.kt` / `ConfigMultiSelectBar.kt`
三件套（通用状态 Holder、日/夜分页管理器、多选底栏）。它们的唯一消费方是原生
主题列表管理页，该页连同 `ThemeCard` / `ThemeEditDialog` 一起随原生主题包移除后，
三件套成为全仓零调用方的孤儿代码（仅剩文档引用），已删除。

**教训**：与具体页面共生的"通用零件"要在页面移除时同步评估，本目录的存活组件
必须有仍在维护的调用方（现状：`ConfigManageScaffold` ← 分享模板管理页等；
`SegmentedTabRow` ← 备份选择对话框）。

## 架构模式

- **组合模式**：管理页用自己的 Screen 函数组装通用零件 + 专属卡片/弹窗，
  无需继承任何基类。
- **事件转发**：一次性事件（Toast、分享、Recreate）由各 ViewModel 通过 `Channel`
  向上抛给 Activity。

## 新增配置管理页时

1. 创建专属 ViewModel（仅数据操作，UI 状态用 `remember`/`rememberSaveable` 就近持有）
2. 创建专属 Card 和 EditDialog
3. 在 Screen 中组装 `ConfigManageScaffold` 骨架 + 专属组件；需要分段 Tab 时用
   `SegmentedTabRow`（泛型组件，不绑定任何页面状态类型）
