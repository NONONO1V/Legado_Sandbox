package io.legado.app.help.config

/**
 * 主题图片的「适配」口径（`backgroundImageFit`，壁纸铺法）。
 *
 * 取值与编辑器下拉里的一致：`fill` / `cover` / `9-slice`。
 * 壁纸（[ThemeConfig.getBgImage]）与卡片背景图（卡片）共用这一份定义，
 * 免得两边各写一份字符串再对不上。
 */
object ThemeImageFit {

    /** 拉伸铺满：不保比例，直接 fitXY */
    const val FILL = "fill"

    /** 居中裁剪铺满：等比放大到覆盖，裁掉溢出（centerCrop） */
    const val COVER = "cover"

    /** 九宫格拉伸：四角不缩放，四边与中心拉伸 */
    const val NINE_SLICE = "9-slice"

    /**
     * 九宫格的切边比例：每条边按 1/4 切。
     *
     * 高亮规则里的九宫格是让用户逐条填 `npLeft/npTop/npRight/npBottom` 的——那里的图是
     * 用户自备、大小未知。主题包**没有**切边元数据（`.red` 里的图只是裸位图，连 `.9.png`
     * 的切边块都不保留），所以只能取一个固定比例：1/4 在卡片这类宽扁容器上四角占比
     * 适中，既不会把整张图撑成四块，也不至于四角糊成一条。
     */
    const val NINE_SLICE_INSET = 0.25f

    /** 把主题里的取值归一化，未知值返回 null（由调用方决定默认行为） */
    fun normalize(fit: String?): String? = when (fit?.trim()?.lowercase()) {
        FILL -> FILL
        COVER -> COVER
        NINE_SLICE -> NINE_SLICE
        else -> null
    }

    /**
     * 归一化并给出默认值：未声明 / 认不出的取值一律按 [FILL]（拉伸填充）。
     *
     * 默认拉伸铺满整屏；主题包没声明铺法时按 [FILL] 处理。
     */
    fun resolve(fit: String?): String = normalize(fit) ?: FILL
}
