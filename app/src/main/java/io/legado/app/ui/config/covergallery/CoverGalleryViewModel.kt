package io.legado.app.ui.config.covergallery

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.data.entities.CoverGalleryGroupWithImages
import io.legado.app.data.repository.CoverGalleryRepository
import io.legado.app.help.AppWebDav
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 封面图集 ViewModel。
 *
 * 管理封面图集的分组数据流和操作逻辑，包括搜索过滤、
 * 添加/重命名/删除分组、上传图片到 WebDAV、选择日间/夜间封面组等。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CoverGalleryViewModel : ViewModel() {

    private val repository = CoverGalleryRepository()
    private val searchQuery = MutableStateFlow("")
    private val _messageDialog = MutableStateFlow<CoverGalleryMessageDialog?>(null)
    private val uploadingGroupIds = hashSetOf<Long>()

    val groups: StateFlow<List<CoverGalleryGroupWithImages>> = searchQuery
        .flatMapLatest { repository.flowGroupsWithImages(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val messageDialog: StateFlow<CoverGalleryMessageDialog?> = _messageDialog.asStateFlow()

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun addGroup(name: String) {
        val realName = name.trim()
        if (realName.isBlank()) return
        viewModelScope.launch {
            repository.addGroup(realName)
        }
    }

    fun renameGroup(groupId: Long, name: String) {
        val realName = name.trim()
        if (realName.isBlank()) return
        viewModelScope.launch {
            repository.renameGroup(groupId, realName)
        }
    }

    fun deleteGroup(groupId: Long) {
        viewModelScope.launch {
            repository.deleteGroup(groupId)
        }
    }

    fun addImage(context: Context, groupId: Long, uri: Uri) {
        viewModelScope.launch {
            repository.addImage(context.applicationContext, groupId, uri)
        }
    }

    fun addImages(context: Context, groupId: Long, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                repository.addImages(context.applicationContext, groupId, uris)
            }.onSuccess { result ->
                val details = buildList {
                    add(context.getString(R.string.cover_gallery_added_count, result.addedCount))
                    if (result.skippedCount > 0) {
                        add(context.getString(R.string.cover_gallery_skipped_count, result.skippedCount))
                    }
                    if (result.failedCount > 0) {
                        add(context.getString(R.string.cover_gallery_failed_count, result.failedCount))
                    }
                }
                _messageDialog.value = CoverGalleryMessageDialog(
                    title = if (result.failedCount == 0) {
                        context.getString(R.string.cover_gallery_add_done)
                    } else {
                        context.getString(R.string.cover_gallery_add_partial)
                    },
                    message = details.joinToString("，"),
                )
            }.onFailure {
                _messageDialog.value = CoverGalleryMessageDialog(
                    title = context.getString(R.string.cover_gallery_add_failed),
                    message = it.localizedMessage ?: context.getString(R.string.cover_gallery_cannot_add),
                )
            }
        }
    }

    fun exportGroupZip(
        context: Context,
        groupWithImages: CoverGalleryGroupWithImages,
        onZipReady: (File) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                repository.exportGroupZip(context.applicationContext, groupWithImages)
            }.onSuccess {
                onZipReady(it)
            }.onFailure {
                onFailure(it.localizedMessage ?: context.getString(R.string.cover_gallery_export_zip_failed))
            }
        }
    }

    fun uploadGroupZip(
        context: Context,
        groupWithImages: CoverGalleryGroupWithImages,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val groupId = groupWithImages.group.id
            if (!uploadingGroupIds.add(groupId)) {
                onFailure(context.getString(R.string.cover_gallery_uploading))
                return@launch
            }
            var zipFile: File? = null
            try {
                val exportedZip = repository.exportGroupZip(context.applicationContext, groupWithImages)
                zipFile = exportedZip
                AppWebDav.uploadCoverGalleryPackage(
                    "${groupWithImages.group.id}-${groupWithImages.group.name}",
                    exportedZip,
                )
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailure(e.localizedMessage ?: context.getString(R.string.cover_gallery_upload_failed))
            } finally {
                zipFile?.delete()
                uploadingGroupIds.remove(groupId)
            }
        }
    }

    fun importZip(
        context: Context,
        uri: Uri,
        onNoImage: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                repository.importZip(context.applicationContext, uri)
            }.onSuccess {
                _messageDialog.value = CoverGalleryMessageDialog(
                    title = context.getString(R.string.cover_gallery_import_done),
                    message = context.getString(
                        R.string.cover_gallery_import_summary,
                        it.groupName,
                        it.imageCount,
                    ),
                )
            }.onFailure {
                val message =
                    it.localizedMessage ?: context.getString(R.string.cover_gallery_import_zip_failed)
                if (it is CoverGalleryRepository.NoCoverGalleryImageException) {
                    onNoImage(message)
                } else {
                    _messageDialog.value = CoverGalleryMessageDialog(
                        title = context.getString(R.string.cover_gallery_import_failed),
                        message = message,
                    )
                }
            }
        }
    }

    fun dismissMessageDialog() {
        _messageDialog.value = null
    }

    fun deleteImage(imageId: Long) {
        viewModelScope.launch {
            repository.deleteImage(imageId)
        }
    }

    fun setDefaultGroup(groupId: Long) {
        viewModelScope.launch {
            repository.setDefaultGroup(groupId)
        }
    }

    fun unsetDefaultGroup(groupId: Long) {
        viewModelScope.launch {
            repository.unsetDefaultGroup(groupId)
        }
    }

    fun rerandomizeGroup(groupId: Long) {
        viewModelScope.launch {
            repository.rerandomizeGroup(groupId)
        }
    }

    data class CoverGalleryMessageDialog(
        val title: String,
        val message: String,
    )
}
