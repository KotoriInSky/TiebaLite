package com.huanchengfly.tieba.post.utils

import android.content.ClipData
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import com.huanchengfly.tieba.post.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** An app that takes pictures, with the name and icon it has on this device. */
class ShareTarget(
    val component: ComponentName,
    @StringRes val name: Int,
    val icon: Drawable,
)

object ShareUtil {
    private const val MIME_TYPE = "image/jpeg"

    /** Where the apps people share to most take a picture. Anything else is in the system's list. */
    private val KnownTargets = listOf(
        Triple("com.tencent.mm", "com.tencent.mm.ui.tools.ShareImgUI", R.string.share_to_wechat),
        Triple("com.tencent.mm", "com.tencent.mm.ui.tools.ShareToTimeLineUI", R.string.share_to_moments),
        Triple("com.tencent.mobileqq", "com.tencent.mobileqq.activity.JumpActivity", R.string.share_to_qq),
        Triple(
            "com.sina.weibo",
            "com.sina.weibo.composerinde.ComposerDispatchActivity",
            R.string.share_to_weibo
        )
    )

    /** Only what is installed and still accepts pictures there. */
    suspend fun findTargets(context: Context): List<ShareTarget> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val available = packageManager
            .queryIntentActivities(Intent(Intent.ACTION_SEND).setType(MIME_TYPE), 0)
            .filter { it.activityInfo.exported }
        KnownTargets.mapNotNull { (app, activity, name) ->
            available.find {
                it.activityInfo.packageName == app && it.activityInfo.name == activity
            }?.let { ShareTarget(ComponentName(app, activity), name, it.loadIcon(packageManager)) }
        }
    }

    /** Others may read the file only while they handle what was sent to them. */
    suspend fun writeForSharing(context: Context, picture: Bitmap): Uri = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, ".shareTemp")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder")
        val now = System.currentTimeMillis()
        folder.listFiles()
            ?.filter { it.name.startsWith(CARD_PREFIX) && now - it.lastModified() > KEEP_MILLIS }
            ?.forEach { it.delete() }
        val file = File(folder, "$CARD_PREFIX$now.jpg")
        file.outputStream().use { picture.writeTo(it) }
        FileProvider.getUriForFile(context, context.packageName + ".share.FileProvider", file)
    }

    /** @param target null for the list of the system */
    fun sendPicture(context: Context, picture: Uri, target: ShareTarget?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, picture)
            clipData = ClipData.newRawUri(null, picture)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            component = target?.component
        }
        context.startActivity(
            if (target != null) intent
            else Intent.createChooser(intent, context.getString(R.string.title_share))
        )
    }

    /**
     * Before Android 10 this needs the permission to write files.
     *
     * @return the folder it is in
     */
    suspend fun saveToGallery(context: Context, picture: Bitmap): String = withContext(Dispatchers.IO) {
        val name = "$CARD_PREFIX${System.currentTimeMillis()}.jpg"
        val folder = Environment.DIRECTORY_PICTURES + File.separator + FileUtil.FILE_FOLDER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val uri = resolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                ContentValues().apply {
                    put(MediaStore.Images.Media.RELATIVE_PATH, folder)
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
                }
            ) ?: throw IOException("No entry")
            try {
                (resolver.openOutputStream(uri) ?: throw IOException("No file"))
                    .use { picture.writeTo(it) }
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val directory = File(Environment.getExternalStorageDirectory(), folder)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("No folder")
            val file = File(directory, name)
            file.outputStream().use { picture.writeTo(it) }
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(MIME_TYPE), null)
        }
        folder
    }

    private fun Bitmap.writeTo(stream: java.io.OutputStream) {
        if (!compress(Bitmap.CompressFormat.JPEG, 95, stream)) throw IOException("Not written")
    }

    private const val CARD_PREFIX = "tieba_card_"
    private val KEEP_MILLIS = TimeUnit.DAYS.toMillis(1)
}
