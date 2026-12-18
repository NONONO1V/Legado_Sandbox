package io.legado.app.ui.image

/**
 * 图片裁剪页的可画状态。
 *
 * 位图解码、裁剪矩阵与保存动作都留在宿主（要读写 cacheDir / ContentResolver），
 * 这里只放「正在保存」这一个防重入标志。
 */
data class ImageCropUiState(
    val saving: Boolean = false,
)

/** 底栏两个按钮：取消直接结束页，确认触发解码→裁剪→写文件。 */
data class ImageCropActions(
    val onCancel: () -> Unit,
    val onConfirm: () -> Unit,
)
