package com.huanchengfly.tieba.post.ui.widgets.compose.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.NoConnectivityException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorCode
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.repository.PostSubmissionError
import com.huanchengfly.tieba.post.ui.widgets.compose.AlertDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import retrofit2.HttpException

sealed interface SubmitFailure {
    /** Network unreachable before the request could be sent (or during media upload). */
    data class NetworkUnavailable(val message: String) : SubmitFailure

    /** Account is not logged in or the login session expired. */
    data class NotLoggedIn(val code: Int, val message: String) : SubmitFailure

    data class UploadFailed(
        val imageNumber: Int,
        val isScoreItem: Boolean = false,
        val code: Int? = null,
        val message: String,
    ) : SubmitFailure

    data class VoiceUploadFailed(
        val code: Int? = null,
        val message: String,
    ) : SubmitFailure

    data class VideoUploadFailed(
        val code: Int? = null,
        val message: String,
    ) : SubmitFailure

    /** The server refused the post or reply. */
    data class Rejected(val code: Int, val message: String) : SubmitFailure

    data object VerificationRequired : SubmitFailure

    /** The post or reply may have been created. */
    data class Unconfirmed(val message: String) : SubmitFailure

    /** Unexpected local error before submission. */
    data class Unknown(val message: String) : SubmitFailure
}

private fun Throwable.findCommonSubmitFailure(): SubmitFailure? {
    val root = cause ?: this
    return when {
        this is TiebaNotLoggedInException ->
            SubmitFailure.NotLoggedIn(getErrorCode(), getErrorMessage())

        root is TiebaNotLoggedInException ->
            SubmitFailure.NotLoggedIn(root.getErrorCode(), root.getErrorMessage())

        this is NoConnectivityException ->
            SubmitFailure.NetworkUnavailable(getErrorMessage())

        root is NoConnectivityException ->
            SubmitFailure.NetworkUnavailable(root.getErrorMessage())

        this is TiebaException && PostSubmissionError.isNotLoggedInCode(code) ->
            SubmitFailure.NotLoggedIn(code, getErrorMessage())

        root is TiebaException && PostSubmissionError.isNotLoggedInCode(root.code) ->
            SubmitFailure.NotLoggedIn(root.code, root.getErrorMessage())

        else -> null
    }
}

fun Throwable.toMediaUploadFailure(
    imageNumber: Int,
    isScoreItem: Boolean = false,
): SubmitFailure {
    findCommonSubmitFailure()?.let { return it }
    val isHttpError = this is HttpException || cause is HttpException
    val code = if (isHttpError) null else getErrorCode().takeIf { it > 0 }
    return SubmitFailure.UploadFailed(
        imageNumber = imageNumber,
        isScoreItem = isScoreItem,
        code = code,
        message = getErrorMessage()
    )
}

fun Throwable.toVoiceUploadFailure(): SubmitFailure {
    findCommonSubmitFailure()?.let { return it }
    val isHttpError = this is HttpException || cause is HttpException
    val code = if (isHttpError) null else getErrorCode().takeIf { it > 0 }
    return SubmitFailure.VoiceUploadFailed(code = code, message = getErrorMessage())
}

fun Throwable.toVideoUploadFailure(): SubmitFailure {
    findCommonSubmitFailure()?.let { return it }
    val isHttpError = this is HttpException || cause is HttpException
    val code = if (isHttpError) null else getErrorCode().takeIf { it > 0 }
    return SubmitFailure.VideoUploadFailed(code = code, message = getErrorMessage())
}

fun Throwable.toPostSubmitFailure(): SubmitFailure = when {
    this is TiebaNotLoggedInException ->
        SubmitFailure.NotLoggedIn(getErrorCode(), getErrorMessage())

    this is NoConnectivityException && !isTimeout ->
        SubmitFailure.NetworkUnavailable(getErrorMessage())

    this is TiebaApiException && PostSubmissionError.isNotLoggedInCode(code) ->
        SubmitFailure.NotLoggedIn(code, getErrorMessage())

    this is TiebaApiException ->
        SubmitFailure.Rejected(code, getErrorMessage())

    PostSubmissionError.isDefiniteFailure(this) ->
        SubmitFailure.Unknown(getErrorMessage())

    else -> SubmitFailure.Unconfirmed(getErrorMessage())
}

@Composable
fun SubmitFailureDialog(
    failure: SubmitFailure?,
    isReply: Boolean = false,
    onDismiss: () -> Unit,
) {
    val dialogState = rememberDialogState()
    // Keeps the text in place while the dialog closes
    var shownFailure by remember { mutableStateOf(failure) }
    LaunchedEffect(failure) {
        if (failure != null) {
            shownFailure = failure
            dialogState.show()
        }
    }
    AlertDialog(
        dialogState = dialogState,
        onDismiss = onDismiss,
        confirmText = stringResource(id = R.string.button_ok),
        title = {
            Text(
                text = stringResource(
                    id = when {
                        shownFailure is SubmitFailure.Unconfirmed && isReply ->
                            R.string.title_reply_unconfirmed

                        shownFailure is SubmitFailure.Unconfirmed ->
                            R.string.title_new_thread_unconfirmed

                        isReply -> R.string.title_reply_failed
                        else -> R.string.title_new_thread_failed
                    }
                )
            )
        }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            shownFailure?.let { current ->
                SubmitFailureIllustration(failure = current)
            }
            Text(
                text = when (val current = shownFailure) {
                    is SubmitFailure.NetworkUnavailable -> stringResource(
                        id = R.string.message_new_thread_network,
                        current.message
                    )

                    is SubmitFailure.NotLoggedIn -> stringResource(
                        id = R.string.message_new_thread_not_logged_in,
                        current.message
                    )

                    is SubmitFailure.UploadFailed -> when {
                        current.isScoreItem && current.code != null -> stringResource(
                            id = R.string.message_new_thread_score_upload_failed_with_code,
                            current.imageNumber,
                            current.message,
                            current.code
                        )

                        current.isScoreItem -> stringResource(
                            id = R.string.message_new_thread_score_upload_failed,
                            current.imageNumber,
                            current.message
                        )

                        current.code != null -> stringResource(
                            id = R.string.message_new_thread_upload_failed_with_code,
                            current.imageNumber,
                            current.message,
                            current.code
                        )

                        else -> stringResource(
                            id = R.string.message_new_thread_upload_failed,
                            current.imageNumber,
                            current.message
                        )
                    }

                    is SubmitFailure.VoiceUploadFailed -> if (current.code != null) {
                        stringResource(
                            id = R.string.message_new_thread_voice_failed_with_code,
                            current.message,
                            current.code
                        )
                    } else {
                        stringResource(
                            id = R.string.message_new_thread_voice_failed,
                            current.message
                        )
                    }

                    is SubmitFailure.VideoUploadFailed -> if (current.code != null) {
                        stringResource(
                            id = R.string.message_new_thread_video_failed_with_code,
                            current.message,
                            current.code
                        )
                    } else {
                        stringResource(
                            id = R.string.message_new_thread_video_failed,
                            current.message
                        )
                    }

                    is SubmitFailure.Rejected -> stringResource(
                        id = R.string.message_new_thread_rejected,
                        current.message,
                        current.code
                    )

                    is SubmitFailure.VerificationRequired ->
                        stringResource(id = R.string.message_new_thread_verification)

                    is SubmitFailure.Unconfirmed -> stringResource(
                        id = if (isReply) R.string.message_reply_unconfirmed
                        else R.string.message_new_thread_unconfirmed,
                        current.message
                    ).trim()

                    is SubmitFailure.Unknown -> stringResource(
                        id = R.string.message_new_thread_unknown,
                        current.message
                    )

                    null -> ""
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SubmitFailureIllustration(failure: SubmitFailure) {
    val lottieRes = when (failure) {
        is SubmitFailure.NetworkUnavailable -> R.raw.lottie_no_internet
        is SubmitFailure.NotLoggedIn -> R.raw.lottie_astronaut
        is SubmitFailure.Rejected -> R.raw.lottie_error
        is SubmitFailure.Unknown -> R.raw.lottie_bug_hunting
        is SubmitFailure.UploadFailed,
        is SubmitFailure.VoiceUploadFailed,
        is SubmitFailure.VideoUploadFailed -> R.raw.lottie_upload_failed

        is SubmitFailure.VerificationRequired -> R.raw.lottie_verification
        is SubmitFailure.Unconfirmed -> R.raw.lottie_unconfirmed
    }

    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(lottieRes))
    val isWide = lottieRes == R.raw.lottie_astronaut
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = if (isWide) {
            Modifier
                .fillMaxWidth()
                .widthIn(max = 240.dp)
                .aspectRatio(2.2f)
        } else {
            Modifier.height(140.dp)
        }
    )
}
