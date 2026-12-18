# theme/ — 主题模块

本目录是应用主题功能的根目录。

## 配色真源

配色的唯一真源是 `M3ThemeRoles`（`ui/theme/M3ThemeRoles.kt`）的日 / 夜两份角色色：

- Compose 页：`M3ThemeRoles.resolveColorScheme()` 以官方 `lightColorScheme()` / `darkColorScheme()`
  为基线，只覆盖用户显式填写的角色，结果注入 `MaterialTheme.colorScheme`；
- View 页：`ApplicationThemeManager.appColorScheme()` 生成同一份 M3 `ColorScheme`，经 `appThemeColors`
  供 TitleBar、底栏与 `lib/theme` 取色扩展使用；
- 历史 `.red` 字段不再读取或迁移；老主题配置回落到内置 M3 默认角色色。应用不支持 `.red` 主题包的导入导出。

主题导入导出只使用原生 zip：根目录 `application_theme.json` + 壁纸 / 卡片图 / 封面图集资源。

## 目录结构

| 子目录     | 用途                                                                                                                |
| ---------- | ------------------------------------------------------------------------------------------------------------------- |
| `legacy/`  | 主题设置页（`ThemeConfigActivity` + `ThemeConfigScreen`），负责启动器图标、日夜切换、壁纸、字体、圆角等入口。       |
| `palette/` | 应用主题方案列表（M3 预览卡）：应用、新建 / 重命名、原生导入导出、删除。                                            |
| `tokens/`  | 单套方案日 / 夜两份 M3 角色色的编辑器（`ThemeTokensEditActivity` + `ThemeTokensEditScreen` + `ThemeTokenFields`）。 |

## 架构概览

```
theme/
├── legacy/
│   ├── ThemeConfigActivity.kt       # 主题设置页宿主
│   └── ThemeConfigScreen.kt         # 主题设置页本体：偏好 + 弹窗 + 跳转
├── palette/
│   ├── ThemePaletteActivity.kt      # 主题方案列表宿主：应用 / 增删 / 原生导入导出
│   └── ThemePaletteScreen.kt        # M3 列表与 ColorScheme 预览卡
└── tokens/
    ├── ThemeTokensEditActivity.kt   # 配色编辑宿主：取色 / 选图 / 落盘
    ├── ThemeTokensEditScreen.kt     # M3 分组表单
    └── ThemeTokenFields.kt          # M3 角色字段表
```

## 外部依赖

- 应用主题管理器：`io.legado.app.help.config.ApplicationThemeManager`
- 日夜调度与壁纸读取：`io.legado.app.help.config.ThemeConfig`
- M3 角色色：[M3ThemeRoles](../../../ui/theme/M3ThemeRoles.kt)
- View 取色桥：[AppThemeColors](../../../ui/theme/AppThemeColors.kt) / `ApplicationThemeManager.appColorScheme()`
