# theme/ — 主题模块

本目录是主题设置与主题配色编辑的根目录。

## 配色真源

配色的唯一真源是 `M3ThemeRoles`（`ui/theme/M3ThemeRoles.kt`）的日 / 夜两份角色色，
由 `M3ThemeStore`（`help/config/M3ThemeStore.kt`）单份存储（偏好键 `m3ThemeRoles`，随 `config.xml` 备份恢复）：

- Compose 页：`M3ThemeRoles.resolveColorScheme()` 以官方 `lightColorScheme()` / `darkColorScheme()`
  为基线，只覆盖用户显式填写的角色，结果注入 `MaterialTheme.colorScheme`；
- View 页：`M3ThemeStore.appColorScheme()` 生成同一份 M3 `ColorScheme`，经 `appThemeColors`
  供 TitleBar、底栏与 `lib/theme` 取色扩展使用；
- 全应用只有一份配色，不提供多套主题管理与主题包导入导出；旧版 `applicationThemes.json`
  的当前激活主题会在首次读取时迁移进偏好。

## 目录结构

| 子目录    | 用途                                                                                                                             |
| --------- | -------------------------------------------------------------------------------------------------------------------------------- |
| `legacy/` | 主题设置页（`ThemeConfigActivity` + `ThemeConfigScreen`），负责启动器图标、日夜切换、壁纸、字体等入口，以及「编辑配色」入口。    |
| `tokens/` | 当前主题配色的编辑页（`ThemeTokensEditActivity` + `ThemeTokensEditScreen` + `ThemeTokenFields`）：主题色 seed 与逐项角色色微调。 |

## 架构概览

```
theme/
├── legacy/
│   ├── ThemeConfigActivity.kt       # 主题设置页宿主
│   └── ThemeConfigScreen.kt         # 主题设置页本体：偏好 + 弹窗 + 跳转
└── tokens/
    ├── ThemeTokensEditActivity.kt   # 配色编辑宿主：取色 / 选图 / 落盘
    ├── ThemeTokensEditScreen.kt     # M3 分组表单
    └── ThemeTokenFields.kt          # M3 角色字段表
```

## 外部依赖

- 主题配色存储与取色桥：`io.legado.app.help.config.M3ThemeStore`
- 日夜调度与壁纸读取：`io.legado.app.help.config.ThemeConfig`
- M3 角色色：[M3ThemeRoles](../../../ui/theme/M3ThemeRoles.kt)
- View 取色桥：[AppThemeColors](../../../ui/theme/AppThemeColors.kt) / `M3ThemeStore.appColorScheme()`
