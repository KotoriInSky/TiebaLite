package com.huanchengfly.tieba.post.ui.page.pictureeditor

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.TiebaStickers
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.widgets.compose.preloadPickedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

internal class PictureEditorViewModel : ViewModel() {
    sealed interface Result {
        /** Nothing was changed, or the picture cannot be opened. */
        data object Unchanged : Result

        data class Edited(val uri: String) : Result
    }

    var result by mutableStateOf<Result?>(null)
        private set

    /** The picture without any changes, small enough for the screen */
    var picture by mutableStateOf<Bitmap?>(null)
        private set

    var edit by mutableStateOf(PictureEdit())
        private set

    var selectedStickerId by mutableStateOf<Long?>(null)
        private set

    val selectedSticker: PlacedSticker?
        get() = edit.stickers.find { it.id == selectedStickerId }

    /** The part to keep while it is being chosen */
    var cropDraft by mutableStateOf<PicturePart?>(null)
        private set

    var stickerUrls by mutableStateOf<List<String>>(emptyList())
        private set

    var isStickerListFailed by mutableStateOf(false)
        private set

    /** By their address */
    val stickers = mutableStateMapOf<String, Bitmap>()

    val failedStickers = mutableStateListOf<String>()

    var isSaving by mutableStateOf(false)
        private set

    val isChanged get() = edit != initialEdit

    private var openedUri: String? = null
    private lateinit var source: String
    private var initialEdit = PictureEdit()
    private var lastStickerId = 0L
    private val downloads = Semaphore(6)
    private val loadingStickers = mutableSetOf<String>()

    /** The part that is to be seen: all of it while cropping. */
    val visiblePart get() = if (cropDraft != null) PicturePart.Whole else edit.crop

    fun open(uri: String) {
        if (openedUri != null) return
        openedUri = uri
        viewModelScope.launch {
            val entry = EditedPictures.find(uri)
            source = entry?.source ?: uri
            initialEdit = entry?.edit ?: PictureEdit()
            val opened = runCatchingExceptions {
                withContext(Dispatchers.IO) {
                    decodePicture(App.INSTANCE, Uri.parse(source), PREVIEW_PIXELS, PREVIEW_SIDE)
                        .apply { setHasMipMap(true) }
                }
            }.getOrElse {
                App.INSTANCE.toastShort(R.string.toast_picture_not_opened)
                result = Result.Unchanged
                return@launch
            }
            edit = initialEdit
            lastStickerId = initialEdit.stickers.maxOfOrNull { it.id } ?: 0
            initialEdit.stickers.forEach { loadSticker(it.url) }
            picture = opened
        }
        loadStickers()
    }

    fun loadStickers() {
        isStickerListFailed = false
        viewModelScope.launch {
            if (stickerUrls.isEmpty()) showStickers(TiebaStickers.savedUrls())
            runCatchingExceptions { TiebaStickers.refreshedUrls() }
                .onSuccess { if (it != null) showStickers(it) }
                .onFailure { isStickerListFailed = stickerUrls.isEmpty() }
        }
    }

    private fun showStickers(urls: List<String>) {
        stickerUrls = urls
        urls.forEach(::loadSticker)
    }

    fun loadSticker(url: String) {
        if (url in stickers || !loadingStickers.add(url)) return
        failedStickers -= url
        viewModelScope.launch {
            runCatchingExceptions {
                downloads.withPermit {
                    val file = TiebaStickers.file(url)
                    withContext(Dispatchers.IO) {
                        decodeSticker(file)?.apply { setHasMipMap(true) } ?: run {
                            // Downloaded again next time
                            file.delete()
                            throw IOException("Not a picture")
                        }
                    }
                }
            }
                .onSuccess { stickers[url] = it }
                .onFailure { failedStickers += url }
            loadingStickers -= url
        }
    }

    fun turn() {
        edit = edit.turned()
    }

    fun mirror() {
        edit = edit.mirrored()
    }

    /** Puts a sticker into the middle of what is to be seen, a little beside the one before. */
    fun addSticker(url: String) {
        val picture = picture ?: return
        if (url !in stickers) return
        val part = edit.crop
        val width = (if (edit.isSideways) picture.height else picture.width).toFloat()
        val height = (if (edit.isSideways) picture.width else picture.height).toFloat()
        val shift = (edit.stickers.size % 5) * 0.05f
        val sticker = PlacedSticker(
            id = ++lastStickerId,
            url = url,
            x = part.centerX + shift * part.width,
            y = part.centerY + shift * part.height,
            size = 0.4f * min(part.width * width, part.height * height) / max(width, height)
        )
        edit = edit.withSticker(sticker)
        selectedStickerId = sticker.id
    }

    fun selectSticker(id: Long?) {
        if (id != null && id != selectedStickerId) edit = edit.withStickerOnTop(id)
        selectedStickerId = id
    }

    fun changeSelectedSticker(change: (PlacedSticker) -> PlacedSticker) {
        selectedStickerId?.let { edit = edit.changeSticker(it, change) }
    }

    fun removeSelectedSticker() {
        selectedStickerId?.let { edit = edit.withoutSticker(it) }
        selectedStickerId = null
    }

    fun startCropping() {
        selectedStickerId = null
        cropDraft = edit.crop
    }

    fun changeCrop(part: PicturePart) {
        if (cropDraft != null) cropDraft = part
    }

    fun finishCropping() {
        cropDraft?.let { edit = edit.copy(crop = it) }
        cropDraft = null
    }

    fun cancelCropping() {
        cropDraft = null
    }

    fun save() {
        if (isSaving || picture == null) return
        selectedStickerId = null
        if (!isChanged) {
            result = Result.Unchanged
            return
        }
        // Everything was undone
        if (edit == PictureEdit()) {
            result = Result.Edited(source)
            return
        }
        isSaving = true
        viewModelScope.launch {
            runCatchingExceptions {
                val usedStickers = edit.stickers.map { it.url }.distinct()
                    .associateWith { stickers[it] ?: throw IOException("A sticker is missing") }
                val uri = withContext(Dispatchers.IO) {
                    EditedPictures.save(App.INSTANCE, source, edit, usedStickers)
                }
                preloadPickedImage(App.INSTANCE, uri)
                uri
            }
                .onSuccess { result = Result.Edited(it) }
                .onFailure { App.INSTANCE.toastShort(R.string.toast_picture_not_saved) }
            isSaving = false
        }
    }

    private companion object {
        const val PREVIEW_PIXELS = 6_000_000

        // Every graphics chip can draw this
        const val PREVIEW_SIDE = 4096
    }
}
