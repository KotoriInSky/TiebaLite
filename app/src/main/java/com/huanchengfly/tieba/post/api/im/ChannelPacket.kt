package com.huanchengfly.tieba.post.api.im

import com.huanchengfly.tieba.post.api.models.protos.channel.RpcMeta
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.GzipSource
import okio.buffer
import java.io.IOException

/**
 * A packet of Baidu's shared connection: "lcp", the version, the size of everything that follows
 * and of the [meta] alone, the [meta] and the [payload].
 */
internal class ChannelPacket(val meta: RpcMeta, val payload: ByteArray) {
    fun write(sink: BufferedSink) {
        val metaBytes = meta.encode()
        sink.write(MAGIC)
            .writeInt(metaBytes.size + payload.size)
            .writeInt(metaBytes.size)
            .write(metaBytes)
            .write(payload)
            .flush()
    }

    companion object {
        private val MAGIC = byteArrayOf('l'.code.toByte(), 'c'.code.toByte(), 'p'.code.toByte(), 1)
        private const val MAX_SIZE = 1 shl 20
        private const val COMPRESS_TYPE_GZIP = 1

        @Throws(IOException::class)
        fun read(source: BufferedSource): ChannelPacket {
            if (!source.readByteArray(MAGIC.size.toLong()).contentEquals(MAGIC)) {
                throw IOException("Not a packet")
            }
            val size = source.readInt()
            val metaSize = source.readInt()
            if (size !in 0..MAX_SIZE || metaSize !in 0..size) throw IOException("Unexpected size")
            val meta = RpcMeta.ADAPTER.decode(source.readByteArray(metaSize.toLong()))
            var payload = source.readByteArray((size - metaSize).toLong())
            if (meta.compressType == COMPRESS_TYPE_GZIP) {
                payload = GzipSource(Buffer().write(payload)).buffer().use { it.readByteArray() }
            }
            return ChannelPacket(meta, payload)
        }
    }
}
