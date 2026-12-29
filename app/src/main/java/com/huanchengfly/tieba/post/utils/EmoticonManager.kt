package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.panpf.sketch.compose.AsyncImage
import com.github.panpf.sketch.fetch.newFileUri
import com.github.panpf.sketch.fetch.newResourceUri
import com.github.panpf.sketch.request.LoadRequest
import com.github.panpf.sketch.request.LoadResult
import com.github.panpf.sketch.request.execute
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.fromJson
import com.huanchengfly.tieba.post.models.EmoticonCache
import com.huanchengfly.tieba.post.pxToDp
import com.huanchengfly.tieba.post.pxToSp
import com.huanchengfly.tieba.post.toJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

@Composable
fun calcLineHeightPx(style: TextStyle): Int {
    val textMeasurer = rememberTextMeasurer()
    val textLayoutResult = textMeasurer.measure(
        AnnotatedString(stringResource(id = R.string.single_chinese_char)),
        style
    )
    return textLayoutResult.size.height
}

data class Emoticon(
    val id: String,
    val name: String
)

object EmoticonManager {
    private lateinit var contextRef: WeakReference<Context>
    private val emoticonIds: MutableList<String> = mutableListOf()
    private val emoticonMapping: MutableMap<String, String> = mutableMapOf()
    private const val MAX_DRAWABLE_CACHE_SIZE = 128
    private val drawableCache: MutableMap<String, Drawable> =
        object : LinkedHashMap<String, Drawable>(MAX_DRAWABLE_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Drawable>?): Boolean {
                return size > MAX_DRAWABLE_CACHE_SIZE
            }
        }
    private const val MAX_INLINE_CONTENT_CACHE_SIZE = 16
    private val inlineContentCache: MutableMap<Pair<Int, Int>, Map<String, InlineTextContent>> =
        object : LinkedHashMap<Pair<Int, Int>, Map<String, InlineTextContent>>(
            MAX_INLINE_CONTENT_CACHE_SIZE,
            0.75f,
            true
        ) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Pair<Int, Int>, Map<String, InlineTextContent>>?
            ): Boolean {
                return size > MAX_INLINE_CONTENT_CACHE_SIZE
            }
        }
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO)

    fun clearDrawableCache() {
        synchronized(drawableCache) { drawableCache.clear() }
        synchronized(inlineContentCache) { inlineContentCache.clear() }
    }

    fun getEmoticonInlineContent(
        sizePx: Float
    ): Map<String, InlineTextContent> {
        val key = sizePx.roundToInt() to emoticonIds.size
        synchronized(inlineContentCache) {
            inlineContentCache[key]?.let { return it }
        }
        val content = emoticonIds.toList().associate { id ->
            "Emoticon#$id" to InlineTextContent(
                placeholder = Placeholder(
                    sizePx.pxToSp().sp,
                    sizePx.pxToSp().sp,
                    PlaceholderVerticalAlign.TextCenter
                ),
                children = {
                    AsyncImage(
                        imageUri = rememberEmoticonUri(id = id),
                        contentDescription = stringResource(
                            id = R.string.emoticon,
                            getEmoticonNameById(id) ?: ""
                        ),
                        modifier = Modifier.size(sizePx.pxToDp().dp)
                    )
                }
            )
        }
        synchronized(inlineContentCache) {
            inlineContentCache[key] = content
        }
        return content
    }

    fun init(context: Context) {
        contextRef = WeakReference(context)
        val emoticonCache = getEmoticonDataCache()
        // The cache only adds what was seen in threads: it may come from an older version
        emoticonIds.addAll((TiebaEmoticons.ids + emoticonCache.ids).distinct())
        emoticonMapping.putAll(emoticonCache.mapping + TiebaEmoticons.idsByName)
        updateCache()
        coroutineScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { fetchEmoticons(context) }
            }
        }
    }

    private fun updateCache() {
        runCatching {
            val emoticonDataCacheFile = File(getEmoticonCacheDir(), "emoticon_data_cache")
            if (emoticonDataCacheFile.exists() || emoticonDataCacheFile.createNewFile()) {
                FileUtil.writeFile(
                    emoticonDataCacheFile,
                    EmoticonCache(emoticonIds, emoticonMapping).toJson(),
                    false
                )
            }
        }
    }

    private fun getContext(): Context {
        return contextRef.get() ?: App.INSTANCE
    }

    private fun getEmoticonDataCache(): EmoticonCache {
        return runCatching {
            File(getEmoticonCacheDir(), "emoticon_data_cache").takeIf { it.exists() }
                ?.fromJson<EmoticonCache>()
        }.getOrNull() ?: EmoticonCache()
    }

    private fun getEmoticonCacheDir(): File {
        return File(getContext().externalCacheDir ?: getContext().cacheDir, "emoticon").apply {
            if (exists() && isFile) {
                delete()
                mkdirs()
            } else if (!exists()) {
                mkdirs()
            }
        }
    }

    private fun getEmoticonFile(id: String): File {
        return File(getEmoticonCacheDir(), "$id.png")
    }

    fun getEmoticonIdByName(name: String): String? {
        return emoticonMapping[name]
    }

    fun getEmoticonNameById(id: String): String? {
        return emoticonMapping.firstNotNullOfOrNull { (name, emoticonId) ->
            if (emoticonId == id) {
                name
            } else {
                null
            }
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun getEmoticonResId(context: Context, id: String): Int {
        return context.resources.getIdentifier(id, "drawable", context.packageName)
    }

    fun getEmoticonDrawable(context: Context, id: String?): Drawable? {
        if (id == null) {
            return null
        }
        synchronized(drawableCache) {
            drawableCache[id]?.let { return it }
        }
        val resId = getEmoticonResId(context, id)
        if (resId != 0) {
            val appContext = context.applicationContext ?: App.INSTANCE
            val drawable = AppCompatResources.getDrawable(appContext, resId) ?: return null
            synchronized(drawableCache) {
                drawableCache[id] = drawable
            }
            return drawable
        }
        val emoticonFile = getEmoticonFile(id)
        if (!emoticonFile.exists()) {
            return null
        }
        val bitmap = emoticonFile.inputStream().use { BitmapFactory.decodeStream(it) } ?: return null
        return BitmapDrawable(getContext().resources, bitmap).also { drawable ->
            synchronized(drawableCache) {
                drawableCache[id] = drawable
            }
        }
    }

    fun getEmoticonUri(context: Context, id: String?): String {
        id ?: return ""
        val resId = getEmoticonResId(context, id)
        if (resId != 0) {
            return newResourceUri(resId)
        }
        val emoticonFile = getEmoticonFile(id)
        if (!emoticonFile.exists()) {
            return TiebaEmoticons.pictureUrl(id)
        }
        return newFileUri(emoticonFile)
    }

    @Composable
    fun rememberEmoticonPainter(id: String): Painter {
        val context = LocalContext.current
        val drawable = remember(id) { getEmoticonDrawable(context, id) }
        return rememberDrawablePainter(drawable = drawable)
    }

    @Composable
    fun rememberEmoticonUri(id: String): String {
        val context = LocalContext.current
        return remember(id) { getEmoticonUri(context, id) }
    }

    private suspend fun fetchEmoticons(context: Context) {
        emoticonIds.toList().forEach {
            val resId = getEmoticonResId(context, it)
            val emoticonFile = getEmoticonFile(it)
            if (resId == 0 && !emoticonFile.exists()) {
                val loadEmoticonResult = LoadRequest(
                    context,
                    TiebaEmoticons.pictureUrl(it)
                ).execute()
                if (loadEmoticonResult is LoadResult.Success) {
                    ImageUtil.bitmapToFile(
                        loadEmoticonResult.bitmap,
                        emoticonFile,
                        Bitmap.CompressFormat.PNG
                    )
                }
            }
        }
    }

    fun registerEmoticon(id: String, name: String) {
        val realId = if (id == "image_emoticon") "image_emoticon1" else id
        var changed = false
        if (!emoticonIds.contains(realId)) {
            emoticonIds.add(realId)
            changed = true
        }
        if (!emoticonMapping.containsKey(name)) {
            emoticonMapping[name] = realId
            changed = true
        }
        if (changed) {
            coroutineScope.launch {
                updateCache()
            }
        }
    }
}