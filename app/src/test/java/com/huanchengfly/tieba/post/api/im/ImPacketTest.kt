package com.huanchengfly.tieba.post.api.im

import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

/** The expected packets were made with another implementation of the protocol. */
class ImPacketTest {
    private val cipher = ImCipher(ByteArray(32) { (224 + it).toByte() })
    private val body = "你好，贴吧".toByteArray()

    @Test
    fun `encrypts packets`() {
        assertEquals(
            "88000315136553f101c440b1e538364861f4c9489ff933e218",
            ImPacket(202003, 1700000001, body).encode(cipher).hex()
        )
    }

    @Test
    fun `leaves packets without a cipher readable`() {
        val packet = ImPacket(1001, 1, byteArrayOf(1, 2)).encode(null)
        assertEquals("08000003e9000000010102", packet.hex())
        assertArrayEquals(byteArrayOf(1, 2), ImPacket.decode(packet, cipher).body)
    }

    @Test
    fun `reads compressed and encrypted packets`() {
        val packet = ImPacket.decode(
            ("c8000315136553f101206f6d02646b690fdc02bba9b8d3146cdd20a66de688c82f7d8d86e70908e3c9" +
                    "0cba6ebca93b7631493620409564514a").decodeHex(),
            cipher
        )
        assertEquals(202003, packet.command)
        assertEquals(1700000001, packet.requestId)
        assertArrayEquals(body, packet.body)
    }

    @Test
    fun `reports broken packets`() {
        assertThrows(IOException::class.java) {
            ImPacket.decode(byteArrayOf(8, 0).toByteString(), cipher)
        }
        assertThrows(IOException::class.java) {
            ImPacket.decode("88000315136553f1010011".decodeHex(), cipher)
        }
    }

    @Test
    fun `seals the secret for the server's 2048 bit key`() {
        assertEquals(256, cipher.sealedSecret().size)
    }
}
