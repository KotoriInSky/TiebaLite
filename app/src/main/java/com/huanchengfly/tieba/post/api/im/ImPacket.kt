package com.huanchengfly.tieba.post.api.im

import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import okio.GzipSource
import okio.buffer
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** A packet of the message server: a 9-byte header (flags, command, request ID) and the body. */
internal class ImPacket(val command: Int, val requestId: Int, val body: ByteArray) {
    /** Only the login packet is sent without a [cipher]. */
    fun encode(cipher: ImCipher?): ByteString = Buffer()
        .writeByte(if (cipher != null) FLAG_BASE or FLAG_ENCRYPTED else FLAG_BASE)
        .writeInt(command)
        .writeInt(requestId)
        .write(cipher?.encrypt(body) ?: body)
        .readByteString()

    companion object {
        private const val FLAG_BASE = 0x08
        private const val FLAG_GZIP = 0x40
        private const val FLAG_ENCRYPTED = 0x80
        private const val HEADER_SIZE = 9L

        @Throws(IOException::class)
        fun decode(bytes: ByteString, cipher: ImCipher): ImPacket {
            val buffer = Buffer().write(bytes)
            if (buffer.size < HEADER_SIZE) throw IOException("Incomplete message packet")
            val flags = buffer.readByte().toInt()
            val command = buffer.readInt()
            val requestId = buffer.readInt()
            var body = buffer.readByteArray()
            if (flags and FLAG_ENCRYPTED != 0) {
                body = try {
                    cipher.decrypt(body)
                } catch (e: GeneralSecurityException) {
                    throw IOException("Unreadable message packet", e)
                }
            }
            if (flags and FLAG_GZIP != 0) {
                body = GzipSource(Buffer().write(body)).buffer().use { it.readByteArray() }
            }
            return ImPacket(command, requestId, body)
        }
    }
}

/** The encryption the message server expects, with a key derived from the [secret] of one session. */
internal class ImCipher(private val secret: ByteArray) {
    private val key = SecretKeySpec(deriveKey(secret), "AES")

    fun encrypt(data: ByteArray): ByteArray = run(Cipher.ENCRYPT_MODE, data)

    fun decrypt(data: ByteArray): ByteArray = run(Cipher.DECRYPT_MODE, data)

    /** The secret as only the server can read it. */
    fun sealedSecret(): ByteString {
        val publicKey = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(SERVER_PUBLIC_KEY.decodeBase64()!!.toByteArray()))
        val sealed = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            .apply { init(Cipher.ENCRYPT_MODE, publicKey) }
            .doFinal(secret)
        return Buffer().write(sealed).readByteString()
    }

    private fun run(mode: Int, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/ECB/PKCS5Padding").apply { init(mode, key) }.doFinal(data)

    private companion object {
        const val KEY_SIZE = 32
        const val ITERATIONS = 5
        val SALT = intArrayOf(0xA4, 0x0B, 0xC8, 0x34, 0xD6, 0x95, 0xF3, 0x13)
            .map { it.toByte() }
            .toByteArray()

        const val SERVER_PUBLIC_KEY =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAwQpwBZxXJV/JVRF/uNfyMSdu7YWwRNLM8+2xbniG" +
                    "p2iIQHOikPpTYQjlQgMi1uvq1kZpJ32rHo3hkwjy2l0lFwr3u4Hk2Wk7vnsqYQjAlYlK0TCzjpmiI+Oi" +
                    "POUNVtbWHQiLiVqFtzvpvi4AU7C1iKGvc/4IS45WjHxeScHhnZZ7njS4S1UgNP/GflRIbzgbBhyZ9kEW" +
                    "5/OO5YfG1fy6r4KSlDJw4o/mw5XhftyIpL+5ZBVBC6E1EIiP/dd9AbK62VV1PByfPMHMixpxI3GM2qwc" +
                    "mFsXcCcgvUXJBa9k6zP8dDQ3csCM2QNT+CQAOxthjtp/TFWaD7MzOdsIYb3THwIDAQAB"

        /** PBKDF2 with HMAC-SHA1. `SecretKeyFactory` only takes text, but the secret is raw bytes. */
        fun deriveKey(secret: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(secret, "HmacSHA1")) }
            val derived = Buffer()
            var block = 1
            while (derived.size < KEY_SIZE) {
                var round = mac.doFinal(Buffer().write(SALT).writeInt(block++).readByteArray())
                val result = round.copyOf()
                repeat(ITERATIONS - 1) {
                    round = mac.doFinal(round)
                    for (i in result.indices) result[i] = (result[i].toInt() xor round[i].toInt()).toByte()
                }
                derived.write(result)
            }
            return derived.readByteArray(KEY_SIZE.toLong())
        }
    }
}
