package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import kotlin.math.max

private sealed interface Preview {
    data object Loading : Preview
    data class Loaded(val image: ImageBitmap) : Preview
    data object Failed : Preview
}

/**
 * A picture that was just picked. Its place is filled at once, and a small preview follows, which
 * takes far less time than decoding the whole photo.
 */
@Composable
fun PickedImage(
    imageUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    canRetry: Boolean = true,
) {
    val context = LocalContext.current
    var attempt by remember(imageUri) { mutableIntStateOf(0) }
    var preview by remember(imageUri) {
        mutableStateOf<Preview>(
            PickedImagePreviews.getCached(imageUri)?.let { Preview.Loaded(it) } ?: Preview.Loading
        )
    }
    LaunchedEffect(imageUri, attempt) {
        if (preview is Preview.Loaded) return@LaunchedEffect
        preview = Preview.Loading
        preview = try {
            Preview.Loaded(PickedImagePreviews.load(context, imageUri))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Preview.Failed
        }
    }
    Crossfade(
        targetState = preview,
        animationSpec = tween(200),
        label = "PickedImage",
        modifier = modifier.background(ExtendedTheme.colors.chip)
    ) { current ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (current) {
                Preview.Loading -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = ExtendedTheme.colors.primary
                )

                is Preview.Loaded -> Image(
                    bitmap = current.image,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Preview.Failed -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (canRetry) Modifier.clickable { attempt++ } else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = stringResource(id = R.string.desc_image_load_failed),
                        tint = ExtendedTheme.colors.textSecondary
                    )
                }
            }
        }
    }
}

/** Lets [PickedImage] show the picture at once. */
internal suspend fun preloadPickedImage(context: Context, imageUri: String) {
    runCatchingExceptions { PickedImagePreviews.load(context, imageUri) }
}

internal object PickedImagePreviews {
    private const val SIZE = 384

    // Opening the panel again shows the pictures without loading
    private val cache = LruCache<String, ImageBitmap>(18)

    fun getCached(uri: String): ImageBitmap? = cache.get(uri)

    suspend fun load(context: Context, uriString: String): ImageBitmap =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val bitmap = loadFromProvider(context, uri) ?: decode(context, uri)
            bitmap.asImageBitmap().also { cache.put(uriString, it) }
        }

    /** The system usually has a preview ready. */
    private fun loadFromProvider(context: Context, uri: Uri): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.loadThumbnail(uri, Size(SIZE, SIZE), null)
            }.getOrNull()
        } else {
            null
        }

    private fun decode(context: Context, uri: Uri): Bitmap {
        fun <T> read(block: (InputStream) -> T): T =
            (context.contentResolver.openInputStream(uri) ?: throw IOException("No data")).use(block)

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, options) }
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (max(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= SIZE) {
            options.inSampleSize *= 2
        }
        val bitmap = read { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Not a picture")
        val orientation = runCatching {
            read { ExifInterface(it) }.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        return Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
        )
    }
}
