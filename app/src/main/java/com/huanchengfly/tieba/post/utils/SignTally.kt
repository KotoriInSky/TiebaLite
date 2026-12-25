package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.models.SignDataBean

/** Counts the results of one sign-in run. */
data class SignTally(
    val total: Int,
    val signed: Int = 0,
    val failed: Int = 0,
    val lastError: String? = null,
) {
    enum class Outcome { NOTHING_TO_SIGN, ALL_SIGNED, SOME_FAILED, ALL_FAILED }

    val processed: Int
        get() = signed + failed

    val outcome: Outcome
        get() = when {
            total == 0 -> Outcome.NOTHING_TO_SIGN
            failed == 0 -> Outcome.ALL_SIGNED
            signed == 0 -> Outcome.ALL_FAILED
            else -> Outcome.SOME_FAILED
        }

    fun withSigned(count: Int = 1) = copy(signed = signed + count)

    fun withFailure(message: String) = copy(failed = failed + 1, lastError = message)
}

/** The official client sends at most this many forums in one request. */
private const val OFFICIAL_SIGN_BATCH_SIZE = 50

/** Splits the forums that the official one-tap sign-in accepts into requests. */
fun officialSignBatches(forums: List<SignDataBean>, minLevel: Int): List<List<SignDataBean>> =
    forums.filter { it.level >= minLevel }.chunked(OFFICIAL_SIGN_BATCH_SIZE)
