package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.api.models.protos.CommonRequest
import com.huanchengfly.tieba.post.api.models.protos.getSticker.GetStickerRequest
import com.huanchengfly.tieba.post.api.models.protos.getSticker.GetStickerRequestData
import com.huanchengfly.tieba.post.api.models.protos.getSticker.GetStickerResponse
import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorRequest
import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorRequestData
import com.huanchengfly.tieba.post.api.models.protos.pbFloor.PbFloorResponse
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageRequest
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageRequestData
import com.huanchengfly.tieba.post.api.models.protos.pbPage.PbPageResponse
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import kotlinx.coroutines.flow.first

/**
 * Asks the server the way someone without an account does, for example to see what others see.
 * Nothing in these requests may tell who the user is: no login, no user ID, and no device IDs
 * either.
 */
object GuestApi {
    suspend fun page(threadId: Long, postId: Long): PbPageResponse =
        RetrofitTiebaApi.GUEST_PROTOBUF_TIEBA_API.pbPageFlow(
            buildProtobufRequestBody(
                guestPageRequest(threadId, postId),
                clientVersion = ClientVersion.TIEBA_V12,
                needSToken = false
            )
        ).first()

    suspend fun floor(threadId: Long, postId: Long, subPostId: Long): PbFloorResponse =
        RetrofitTiebaApi.GUEST_PROTOBUF_TIEBA_API.pbFloorFlow(
            buildProtobufRequestBody(
                guestFloorRequest(threadId, postId, subPostId),
                clientVersion = ClientVersion.TIEBA_V22,
                needSToken = false
            )
        ).first()

    suspend fun stickers(): GetStickerResponse =
        RetrofitTiebaApi.GUEST_PROTOBUF_TIEBA_API.getStickerFlow(
            buildProtobufRequestBody(
                guestStickerRequest(),
                clientVersion = ClientVersion.TIEBA_V12,
                needSToken = false
            )
        ).first()
}

private const val GUEST_SCREEN_WIDTH = 1080
private const val GUEST_SCREEN_HEIGHT = 2000
private const val GUEST_SCREEN_DENSITY = 3.0

private fun guestCommon(clientVersion: ClientVersion) =
    CommonRequest(_client_type = 2, _client_version = clientVersion.version)

/**
 * The page of the thread that has the post. There must be no page number: with one, the server
 * leaves out the post itself and only sends the ones after it.
 */
internal fun guestPageRequest(threadId: Long, postId: Long) = PbPageRequest(
    PbPageRequestData(
        common = guestCommon(ClientVersion.TIEBA_V12),
        kz = threadId,
        pid = postId.takeIf { it != 0L },
        rn = 15,
        with_floor = 1,
        floor_rn = 4,
        q_type = 2,
        scr_w = GUEST_SCREEN_WIDTH,
        scr_h = GUEST_SCREEN_HEIGHT,
        scr_dip = GUEST_SCREEN_DENSITY,
    )
)

internal fun guestFloorRequest(threadId: Long, postId: Long, subPostId: Long) = PbFloorRequest(
    PbFloorRequestData(
        common = guestCommon(ClientVersion.TIEBA_V22),
        kz = threadId,
        pid = postId,
        spid = subPostId.takeIf { it != 0L },
        pn = 1,
        scr_w = GUEST_SCREEN_WIDTH,
        scr_h = GUEST_SCREEN_HEIGHT,
        scr_dip = GUEST_SCREEN_DENSITY,
    )
)

internal fun guestStickerRequest() =
    GetStickerRequest(GetStickerRequestData(common = guestCommon(ClientVersion.TIEBA_V12)))
