package com.huanchengfly.tieba.post.components.voice

import com.huanchengfly.tieba.post.api.BOUNDARY
import com.huanchengfly.tieba.post.api.models.VoiceUploadBean
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.body.MyMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.body.buildMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.repository.number
import com.huanchengfly.tieba.post.repository.text
import com.huanchengfly.tieba.post.utils.MD5Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.RequestBody.Companion.toRequestBody

/** A voice on the server, ready to be used in a post. */
data class UploadedVoice(val id: String, val durationSeconds: Int)

/** What a voice is for. The server wants to know. */
enum class VoicePurpose(val id: Int) { Post(1), PrivateMessage(2) }

object VoiceUploader {
    suspend fun upload(
        voice: RecordedVoice,
        purpose: VoicePurpose = VoicePurpose.Post,
    ): UploadedVoice {
        val bytes = withContext(Dispatchers.IO) { voice.file.readBytes() }
        val api = RetrofitTiebaApi.OFFICIAL_TIEBA_API
        val parts = voiceParts(bytes)
        parts.forEach { api.uploadVoiceChunkFlow(it.toBody()).first().throwError() }
        val result = api.finishVoiceUploadFlow(parts.first().voiceMd5, purpose.id).first()
        result.throwError()
        return UploadedVoice(
            // The server makes a longer ID out of the hash
            id = (result.info as? JsonObject)?.text("voice_md5") ?: throw UploadVoiceFailedException(),
            durationSeconds = voice.durationMillis / 1000
        )
    }

    private fun VoiceUploadBean.throwError() {
        // Not where the other requests have it, so nobody has looked at it yet
        val error = error as? JsonObject ?: return
        val code = error.number("errno")?.toInt() ?: return
        if (code == 0) return
        throw UploadVoiceFailedException(
            code,
            error.text("usermsg")?.takeIf { it.isNotBlank() }
                ?: error.text("errmsg")?.takeIf { it.isNotBlank() }
                ?: UploadVoiceFailedException.MESSAGE
        )
    }

    private fun VoicePart.toBody(): MyMultipartBody = buildMultipartBody(BOUNDARY) {
        setType(MyMultipartBody.FORM)
        fields.forEach { (name, value) -> addFormDataPart(name, value) }
        addFormDataPart("voice_chunk", "file", bytes.toRequestBody())
    }
}

internal class VoicePart(
    val bytes: ByteArray,
    val voiceMd5: String,
    val fields: Map<String, String>,
)

internal fun voiceParts(voice: ByteArray, partSize: Int = PART_SIZE): List<VoicePart> {
    require(voice.isNotEmpty()) { "录音文件为空，请重新录制" }
    val voiceMd5 = voice.md5()
    val count = (voice.size + partSize - 1) / partSize
    return List(count) { index ->
        val offset = index * partSize
        val bytes = voice.copyOfRange(offset, minOf(offset + partSize, voice.size))
        VoicePart(
            bytes = bytes,
            voiceMd5 = voiceMd5,
            fields = mapOf(
                // Of the whole voice, like in the official app
                "chunk_md5" to voiceMd5,
                "chunk_no" to "${index + 1}",
                "length" to "${bytes.size}",
                "offset" to "$offset",
                "total_length" to "${voice.size}",
                "total_num" to "$count",
                "voice_md5" to voiceMd5
            )
        )
    }
}

private fun ByteArray.md5(): String = MD5Util.toMd5(this).orEmpty().lowercase()

private const val PART_SIZE = 30 * 1024

class UploadVoiceFailedException(
    override val code: Int = -1,
    override val message: String = MESSAGE,
) : TiebaException(message) {
    internal companion object {
        const val MESSAGE = "上传语音失败"
    }
}
