# Reeden 样式预设与本地 CSS 能力对照

> 数据来源：Reeden 2.0.0（build 808）安装目录 `D:/reeden/data/app.so`，Dart AOT 快照的字符串表。
> 用途：给 `TitleCssParser` / `HighlightRuleCss` 补属性时提供真实语法样本与验收清单，不作代码依赖。

## 0. 口径修正：71 条，不是 127 条

上一轮给出的「127 条内置预设」是 `grep` 长行计数，把三类东西混在了一起：

- `assets/web/index.html` 的传书页样式（`#app`、`iframe` 之类）；
- EPUB 内容的**归一化重置表**（58 条，几乎每条带 `!important`，用于压平书内自带样式）；
- 真正的**样式预设库**。

按「含 `{xxxColor}` 占位符 + 至少两条声明」精确过滤并去重后，预设库是 **71 条**。这 71 条才是「一条样式串完整描述一个装饰」的样本，第 2 节起全部基于它们。

## 1. 分档口径

标题侧按 `TitleCssParser` 现有能力判定，`display: block` 对块级标题是空操作、不计入缺项：

| 档位           | 条数 | 判据                                                                                          |
| -------------- | ---- | --------------------------------------------------------------------------------------------- |
| A 原样可用     | 37   | 所有属性都已支持，无需改代码                                                                  |
| B 低成本补     | 22   | 只差 1–2 个属性，且这些属性在 Canvas 上都有直译（`shadowLayer`、字距、行距倍数、下划线复用）  |
| C 需内联盒     | 9    | 依赖 `display: inline` / `inline-block` + `width` / `float` / `white-space`，即盒子的实际排布 |
| D 需素材或渐变 | 3    | 依赖 `url(builtin:…)` 内置图或 `linear-gradient`                                              |

关键点：**A 档的 37 条不缺属性，缺落点。** 它们是给引用块、对话气泡、脚注、诗句用的段落级装饰，而本地只有标题三行有盒子（`TitleBoxStyle`）。把 `TitleBoxStyle` 从「标题专用」放开成「任意段落可带盒子」，这 37 条才能真的用起来——这是路径 0 的实际收益，比补属性更大。

## 2. 逐条清单

### A 原样可用（37 条）

```css
/* [01] */ .title { background-color: {textColor}; color: {backgroundColor}; border-radius: 0.2em 0 0 0.2em; padding: 0 0.3em; font-size: 0.9em; } .name { background-color: {primaryColor|a:0.12}; border-radius: 0 0.2em 0.2em 0; padding: 0 0.3em; font-weight: 600; }

/* [02] */ text-align: right; color: {textColor}; font-size: 0.68em; font-weight: 600; margin-top: 0.2em;

/* [11] */ display: block; border-left: 4px solid {primaryColor}; padding-left: 12px; font-weight: 600; text-align: left; margin-top: 4px; margin-bottom: 4px;

/* [12] */ text-align: center; color: {primaryColor}; font-size: 0.76em; font-weight: 600; margin-bottom: 0.2em;

/* [13] */ background-color: {primaryColor|a:0.12}; color: {primaryColor}; border-radius: 0.35em; padding: 0.05em 0.3em;

/* [15] */ display: block; padding: 0.8em 0.9em; margin: 0.8em 0 1.8em; border: 1px solid {textColor}; border-left: 5px solid {primaryColor}; border-radius: 6px;

/* [16] */ display: block; padding: 0.7em 0.8em; margin: 0.8em 0 1.9em; border-right: 4px solid {primaryColor}; border-bottom: 1px solid {primaryColor};

/* [18] */ text-align: left; color: {textColor}; font-size: 1.2em; font-weight: 850; padding-left: 0.2em;

/* [19] */ text-align: right; color: {primaryColor}; font-size: 0.66em; font-weight: 750; margin-bottom: 0.2em;

/* [23] */ display: block; padding: 0 0 0.9em; margin: 1em 0 1.8em; border-bottom: 1px solid {textColor};

/* [24] */ background-color: {textColor}; color: {backgroundColor}; border-radius: 0.25em; padding: 0.05em 0.4em; font-size: 0.9em; font-weight: 600;

/* [25] */ display: block; padding: 0.8em 0.3em; margin: 0.7em 0 1.6em; border-top: 1px solid {textColor}; border-bottom: 1px solid {textColor};

/* [26] */ text-align: center; color: {textColor}; font-size: 1.18em; font-weight: 850;

/* [27] */ border: 1.5px dashed {mutedColor}; border-radius: 0.2em; padding: 0.1em 0.3em;

/* [28] */ display: block; padding: 0.35em 0.2em 0.55em; margin: 0.8em 0 1.8em; border-bottom: 2px solid {primaryColor};

/* [30] */ .who { color: {primaryColor}; font-weight: 700; } .q1, .q2 { color: {mutedColor}; } .say { color: {accentColor}; }

/* [32] */ display: block; background-color: {primaryColor|a:0.05}; border-radius: 0.3em;

/* [33] */ color: {roleColor}; font-weight: 600;

/* [34] */ text-align: left; color: {primaryColor}; font-size: 0.72em; font-weight: 700; margin-bottom: 0.2em;

/* [37] */ text-align: left; color: {textColor}; font-size: 1.12em; font-weight: 850; padding-left: 0.2em;

/* [38] */ text-align: center; color: {primaryColor}; font-size: 0.7em; font-weight: 600; margin-bottom: 0.2em;

/* [40] */ .floor { color: {primaryColor}; font-weight: 700; }

/* [41] */ text-align: center; color: {textColor}; font-size: 1.08em; font-weight: 700;

/* [43] */ text-align: right; color: {primaryColor}; font-size: 1.24em; font-weight: 900;

/* [45] */ border: 1.5px solid {primaryColor}; color: {primaryColor}; border-radius: 999px; padding: 0.1em 0.45em;

/* [46] */ color: {roleColor}; border-bottom: 1.5px dashed {roleColor};

/* [47] */ color: {mutedColor}; font-style: italic;

/* [49] */ display: block; padding: 0.45em 0.8em; margin: 0.7em 0 1.6em; border-left: 4px solid {primaryColor};

/* [50] */ text-align: left; color: {primaryColor}; font-size: 0.68em; font-weight: 750; margin-bottom: 0.2em;

/* [54] */ text-align: left; color: {textColor}; font-size: 1.16em; font-weight: 800;

/* [59] */ text-align: center; color: {textColor}; font-size: 1.16em; font-weight: 700;

/* [60] */ .who { font-size: 0.75em; color: {mutedColor}; margin-right: 0.4em; }

/* [61] */ display: block; background-color: #172033; padding: 0.9em 1em; margin: 0.7em 0 1.7em; border-left: 4px solid {primaryColor};

/* [65] */ text-align: left; color: {textColor}; font-size: 1.15em; font-weight: 850;

/* [66] */ text-align: center; color: {textColor}; font-size: 1.24em; font-weight: 750;

/* [67] */ text-align: left; color: {primaryColor}; font-size: 0.72em; font-weight: 800; margin-bottom: 0.2em;

/* [69] */ .note { color: {mutedColor}; font-size: 0.85em; }
```

### B 低成本补（22 条）

```css
/* [00] */ color: {mutedColor}; text-shadow: -1px -1px 0 {textColor|a:0.45}, 1px 1px 0 {backgroundColor}; font-weight: 900;    /* 缺：text-shadow */

/* [04] */ display: block; text-indent: 0; border: 1.5px solid {primaryColor|a:0.45}; border-radius: 0.6em; padding: 0 0.9em 0.6em; margin: 1.2em 0 0.4em; color: {textColor|a:0.8}; font-size: 0.92em;    /* 缺：text-indent */

/* [07] */ display: block; text-align: center; border-top: 1px solid {textColor}; border-bottom: 1px solid {textColor}; padding: 0.2em 0; letter-spacing: 0.3em; margin: 0.5em 1em;    /* 缺：letter-spacing */

/* [08] */ display: block; background-color: {backgroundColor}; border: 1px solid {mutedColor|a:0.4}; border-radius: 0.6em; padding: 0.4em 0.8em; box-shadow: 0 2px 6px rgba(0, 0, 0, 0.06); text-indent: 0;    /* 缺：box-shadow, text-indent */

/* [09] */ .dp { font-size: 0.64em; padding: 0.15em 0.5em; border-radius: 999px; background-color: {textColor|a:0.08}; color: {textColor|a:0.55}; vertical-align: 0.35em; }    /* 缺：vertical-align */

/* [10] */ color: transparent; -webkit-text-stroke: 1px {primaryColor}; letter-spacing: 0.1em;    /* 缺：letter-spacing */

/* [14] */ text-emphasis: filled dot {accentColor}; -webkit-text-emphasis: filled dot {accentColor}; text-emphasis-position: under; -webkit-text-emphasis-position: under;    /* 缺：text-emphasis, text-emphasis-position */

/* [17] */ text-decoration: underline double {primaryColor}; text-underline-offset: 0.15em;    /* 缺：text-decoration, text-underline-offset */

/* [20] */ display: block; background-color: #efe9da; padding: 0.4em 0.6em; font-size: 0.85em; line-height: 1.6; text-indent: 0; border-top: 3px double {textColor};    /* 缺：line-height, text-indent */

/* [21] */ font-size: 1.7em; font-weight: 800; color: {primaryColor}; line-height: 1;    /* 缺：line-height */

/* [29] */ text-decoration: underline overline {accentColor}; text-decoration-thickness: 1.5px;    /* 缺：text-decoration, text-decoration-thickness */

/* [35] */ display: block; text-align: center; text-indent: 0; color: {mutedColor}; font-size: 0.85em; letter-spacing: 0.1em; border-top: 1px dashed {mutedColor|a:0.5}; border-bottom: 1px dashed {mutedColor|a:0.5}; padding: 0.1em 0;    /* 缺：letter-spacing, text-indent */

/* [36] */ font-weight: 700; text-shadow: 0.12em 0.12em 0 {accentColor|a:0.35};    /* 缺：text-shadow */

/* [42] */ color: transparent; text-shadow: 0 0 0.35em {textColor|a:0.85};    /* 缺：text-shadow */

/* [44] */ color: transparent; text-shadow: 0 0 0.35em {textColor|a:0.85}; background-color: {textColor|a:0.04}; border-radius: 0.2em;    /* 缺：text-shadow */

/* [48] */ display: block; text-indent: 0; background-color: {textColor|a:0.05}; border-radius: 0.5em; padding: 0.3em 0.6em; font-size: 0.9em;    /* 缺：text-indent */

/* [51] */ outline: 1.5px solid {primaryColor}; outline-offset: 2px; border-radius: 2px; color: {primaryColor};    /* 缺：outline, outline-offset */

/* [52] */ text-align: left; color: {primaryColor}; font-size: 1.45em; font-weight: 300; line-height: 1; margin-bottom: 0.12em;    /* 缺：line-height */

/* [57] */ color: {primaryColor}; text-shadow: 0 0 4px {primaryColor|a:0.8}, 0 0 10px {primaryColor|a:0.5};    /* 缺：text-shadow */

/* [62] */ display: block; border-left: 3px solid {primaryColor}; background-color: {primaryColor|a:0.06}; padding: 0.2em 0.6em; text-indent: 0; border-radius: 0 0.4em 0.4em 0;    /* 缺：text-indent */

/* [68] */ text-decoration: line-through 2px #e5484d; color: {mutedColor};    /* 缺：text-decoration */

/* [70] */ border-bottom: 2px solid {primaryColor}; box-shadow: inset 0 -0.35em 0 {primaryColor|a:0.15};    /* 缺：box-shadow */
```

补这些属性后 B 档全部转正，逐项落点见第 3 节。

### C 需内联盒（9 条）

```css
/* [05] */ display: inline-block; color: {primaryColor}; animation: reeden-fade-in 1.2s ease-out 1 forwards;    /* 缺：animation, display */

/* [22] */ float: left; text-indent: 2em; font-size: 2em; line-height: 0.9; font-weight: 700; margin-right: 0.12em; color: {primaryColor};    /* 缺：float, line-height, text-indent */

/* [31] */ display: block; text-indent: 0; width: fit-content; max-width: 78%; background-color: {backgroundColor}; border: 1px solid {mutedColor|a:0.4}; border-radius: 0.25em 0.75em 0.75em 0.75em; padding: 0.15em 0.6em;    /* 缺：max-width, text-indent, width */

/* [39] */ display: inline; text-align: center; color: #FFFFFF; background-color: {primaryColor}; font-size: 0.66em; font-weight: 800; padding: 0.22em 0.7em; border: 1px solid {primaryColor}; border-radius: 999px; margin-bottom: 0.2em;    /* 缺：display */

/* [53] */ display: inline; text-decoration-line: underline; text-decoration-style: solid; text-decoration-color: {roleColor};    /* 缺：display, text-decoration-color, text-decoration-line, text-decoration-style */

/* [55] */ float: left; text-indent: 2em; font-size: 2.2em; line-height: 1; margin-right: 0.2em; padding: 0.1em; border: 2px solid {textColor}; font-weight: 700;    /* 缺：float, line-height, text-indent */

/* [56] */ display: inline; text-decoration-line: underline; text-decoration-style: solid; text-decoration-color: {primaryColor};    /* 缺：display, text-decoration-color, text-decoration-line, text-decoration-style */

/* [58] */ .head { display: inline-block; transform: translateY(-0.6em); margin-right: 100%; white-space: nowrap; padding: 0.1em 0.7em; background-color: {primaryColor}; color: {backgroundColor}; font-size: 0.85em; font-weight: 700; letter-spacing: 0.1em; border-radius: 0.35em; } .colon { display: inline-block; font-size: 0; letter-spacing: 0; }    /* 缺：display, letter-spacing, transform, white-space */

/* [63] */ display: inline-block; border: 1px solid {mutedColor}; border-bottom-width: 3px; border-radius: 0.3em; padding: 0 0.35em; font-size: 0.85em; line-height: 1.5; background-color: {backgroundColor};    /* 缺：display, line-height */
```

共同特征：装饰尺寸由**行内排布**决定，不是固定盒子。`[31]` 的气泡 `max-width: 78%`、`[58]` 的 `transform: translateY(-0.6em) + margin-right: 100%`（把行首标签顶到上一行）都属于这一层。

### D 需素材或渐变（3 条）

```css
/* [03] */ display: block; text-align: center; padding-bottom: 0.7em; background-image: url(builtin:flourish); background-repeat: no-repeat; background-position: center bottom; background-size: 70% 0.6em; color: {primaryColor};    /* 缺：background-image, background-position, background-repeat, background-size */

/* [06] */ display: inline; text-align: left; color: {textColor}; background-image: linear-gradient(180deg, transparent 0%, transparent 53%, #D7A958 53%, #D7A958 100%); font-size: 0.7em; font-weight: 800; padding: 0 0.2em 0.05em;    /* 缺：background-image, display */

/* [64] */ display: block; background-image: repeating-linear-gradient(transparent 0 calc(1lh - 1px), {primaryColor|a:0.25} calc(1lh - 1px) 1lh); padding: 0 0.6em;    /* 缺：background-image */
```

`url(builtin:flourish)`、`repeating-linear-gradient(… calc(1lh - 1px) …)`。后者用 `lh` 单位画横线稿纸，本地没有 `lh` 与重复渐变的组合能力。

## 3. 属性缺口与本地落点

按「71 条里被用到的次数」排序，只列当前未支持的：

| 属性                                                              | 次数 | 现状           | 本地落点                                                                                                                          |
| ----------------------------------------------------------------- | ---- | -------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `text-indent`                                                     | 9    | **全部为 `0`** | 不是任意缩进，是「本段取消首行缩进」。本地缩进是全局 `bodyIndent`，段落级只需一个布尔，成本远低于按长度缩进                       |
| `display`                                                         | 7    | 只认 `none`    | 全是 `inline` / `inline-block`，属 C 档排布问题，不做                                                                             |
| `line-height`                                                     | 6    | 未接           | 标题多行行距倍数，`ChapterProvider` 已有行距参数，按 `fontSize × 倍数` 折算即可                                                   |
| `text-shadow`                                                     | 5    | 未接           | `Paint.setShadowLayer`，整个 `read/` 包内目前一处都没有。`-1px -1px 0` 这类 radius=0 是硬边描边，`0 0 4px` 是发光，同一参数可覆盖 |
| `letter-spacing`                                                  | 4    | 未接           | `Paint.letterSpacing` 是现成通道（正文与高亮都在用），标题侧只是没接线                                                            |
| `text-decoration` 族                                              | 8    | 标题侧未接     | 高亮侧 `CharStyle.underlineMode` 已有实线/虚线/波浪/双线四档，`underline double`、`underline overline` 可直接映射                 |
| `box-shadow`                                                      | 2    | 未接           | `inset 0 -0.35em 0` 恰好等价于现有的 `halfHeightBg`（下半行底纹）；外阴影 `0 2px 6px` 走 `shadowLayer` 画 roundRect               |
| `outline` + `outline-offset`                                      | 2    | 未接           | 与 `border` 同一套环带绘制，`outline-offset` 就是外扩量，`TitleBoxStyle` 已按边填充                                               |
| `float: left`                                                     | 2    | 不做           | 首字下沉，需图文环绕，纯文本单列流里没有落点                                                                                      |
| `vertical-align`                                                  | 1    | 未接           | 上标徽章（`0.35em` / `super`），逐字绘制已有 baseline 参数，加一个偏移字段即可                                                    |
| `-webkit-text-stroke`                                             | 1    | 未接           | 逐字先 `Style.STROKE` 叠绘再加填充；注意该预设同时写了 `color: transparent`，只认颜色不认描边会让文字直接隐形                     |
| `text-emphasis`                                                   | 2    | 不做           | 逐字加点，要新增字形级装饰绘制；只值 1 条预设，暂不划算                                                                           |
| `background-image`                                                | 5    | 标题侧未接     | 高亮侧已支持（含九宫格），标题侧要接就是复用同一套 `BitmapShader`                                                                 |
| `animation` / `white-space` / `transform` / `width` / `max-width` | 6    | 不做           | 落在盒子树里，见第 1 节                                                                                                           |

### 已支持但会静默降级的写法

这批样本里有两处会「看着成功、实际没生效」，值得写明，而不是让它静默：

| 写法                   | 出现在                 | 降级原因                                                                 |
| ---------------------- | ---------------------- | ------------------------------------------------------------------------ |
| `margin` 的左右值      | `[07]`、`[60]`         | 标题框左右被夹在版心内，左右外边距不缩窄行宽；需要左右留白得写 `padding` |
| `border-radius: 999px` | `[09]`、`[39]`、`[45]` | 按 400dp 截断，对徽章高度仍是完整胶囊，视觉无损，可接受                  |

## 4. 与高亮侧的对照

71 条里只有 **14 条**能被 `HighlightRuleCss` 原样解析。这个数字不构成缺陷——它们是段落与标题的样式，而高亮是行内片段样式，定位不同。缺的 `font-size`（33 次）、`text-align`（23 次）、`margin`（约 24 次）在高亮语境下本来就不该支持：字号与行距由全书排版统一控制，改动会破坏折行测量。

真正可以横向复用的是其中**行内装饰型**的十来条：下划线组合（`[17]` `[29]` `[68]`）、行内徽章（`[13]` `[24]` `[45]` `[63]`）、半行底纹（`[70]`）。这些在高亮侧已有对应字段，缺的是少数绘制项。

## 5. 建议动作（按投入产出排序）

1. **放开 `TitleBoxStyle` 的作用域**（标题三行 → 任意段落）。A 档 37 条的落点问题一次性解决，比补十个属性更有用。
2. **补四个属性转正 11 条**：`text-shadow`、`letter-spacing`、`line-height`、`text-decoration` 族复用。四项都有现成通道，只差接线与字段。
3. **段落级「取消首行缩进」布尔**。9 条预设写 `text-indent: 0`，全是为抵消全局首行缩进；一个布尔即可。它与第 2 项叠加再转正 5 条（`[04]` `[20]` `[35]` `[48]` `[62]`），合计 16。
4. **余下 6 条各差一项单项属性**：`box-shadow`（`[08]` `[70]`）、`outline`（`[51]`）、`vertical-align`（`[09]`）、`text-emphasis`（`[14]`）、`-webkit-text-stroke`（`[10]`）。可按需逐项补，不必成批。
5. **明确不做**：首字下沉（`float`）、气泡定宽、渐变与内置素材、`animation`。这 12 条要么依赖盒子树，要么依赖一套素材库。

## 6. 状态提示

本文只做对照，未改动任何代码。上一批高亮 CSS 数据化改动（`legado-nine-slice` 等扩展属性、占位符哨兵、投影与解析的往返修复）仍是**未编译、未提交**状态。
