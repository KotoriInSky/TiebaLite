package com.huanchengfly.tieba.post.ui.page.photoview

import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.github.panpf.sketch.compose.rememberAsyncImageState
import com.github.panpf.sketch.request.LoadState
import com.github.panpf.zoomimage.SketchZoomAsyncImage
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivityWithParcelable
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.scan.decodeQrCode
import com.huanchengfly.tieba.post.ui.utils.SystemUiController
import com.huanchengfly.tieba.post.ui.widgets.compose.AlertDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.download
import com.huanchengfly.tieba.post.utils.toTiebaDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun ViewPhoto(
    imageUri: String,
    modifier: Modifier = Modifier,
    onTap: (offset: Offset) -> Unit = {},
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val state = rememberAsyncImageState()
        val progress by remember {
            derivedStateOf {
                (state.progress?.completedLength?.toFloat() ?: 0f) / (state.progress?.totalLength
                    ?: 1)
            }
        }
        val showProgress by remember {
            derivedStateOf {
                state.loadState is LoadState.Started
            }
        }
        SketchZoomAsyncImage(
            imageUri = imageUri,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            onTap = onTap,
            imageState = state,
        )
        if (showProgress) {
            Box(
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = progress,
                    color = ExtendedTheme.colors.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    color = ExtendedTheme.colors.accent,
                    fontSize = 12.sp
                )
            }
        }
    }
}

class PhotoViewActivity : BaseComposeActivityWithParcelable<PhotoViewData>() {
    private val viewModel: PhotoViewViewModel by viewModels()

    override val dataExtraKey: String = EXTRA_PHOTO_VIEW_DATA

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content(data: PhotoViewData) {
        LazyLoad(loaded = viewModel.initialized) {
            viewModel.send(PhotoViewUiIntent.Init(data))
            viewModel.initialized = true
        }
        val uiState by viewModel.uiState.collectAsState()
        val items by remember { derivedStateOf { uiState.data } }
        val initialIndex by remember { derivedStateOf { uiState.initialIndex } }
        val totalAmount by remember { derivedStateOf { uiState.totalAmount } }
        val hasPrev by remember { derivedStateOf { uiState.hasPrev } }
        val hasNext by remember { derivedStateOf { uiState.hasNext } }
        val loadPicPageData by remember { derivedStateOf { uiState.loadPicPageData } }
        val loaded by remember { derivedStateOf { uiState.data.isNotEmpty() } }
        var isScanningQr by remember { mutableStateOf(false) }
        var scannedQrText by remember { mutableStateOf<String?>(null) }
        val qrDialogState = rememberDialogState()

        Surface(color = Color.Black) {
            if (loaded) {
                val pageCount by remember { derivedStateOf { items.size } }

                val pagerState = rememberPagerState(initialPage = initialIndex) { pageCount }

                LaunchedEffect(initialIndex) {
                    if (pagerState.currentPage != initialIndex) pagerState.scrollToPage(initialIndex)
                }

                LaunchedEffect(pagerState.currentPage) {
                    isScanningQr = false
                }
                LaunchedEffect(isScanningQr) {
                    if (isScanningQr) {
                        kotlinx.coroutines.delay(10_000L)
                        isScanningQr = false
                    }
                }
                LaunchedEffect(pagerState.currentPage, pageCount, loadPicPageData) {
                    loadPicPageData?.let {
                        val item = items[pagerState.currentPage]
                        if (pagerState.currentPage == 0 && hasPrev) {
                            viewModel.send(
                                PhotoViewUiIntent.LoadPrev(
                                    item.picId,
                                    item.overallIndex,
                                    it
                                )
                            )
                        } else if (pagerState.currentPage == pageCount - 1 && hasNext) {
                            viewModel.send(
                                PhotoViewUiIntent.LoadMore(
                                    item.picId,
                                    item.overallIndex,
                                    it
                                )
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        key = { "${items[it].picId}_${items[it].postId}" }
                    ) {
                        val item = items[it]
                        ViewPhoto(
                            imageUri = item.originUrl,
                            modifier = Modifier.fillMaxSize(),
                            onTap = {
                                finish()
                            },
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        ProvideContentColor(color = Color.White) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.0f),
                                                Color.Black.copy(alpha = 0.5f)
                                            )
                                        )
                                    )
                                    .padding(horizontal = 16.dp)
                                    .navigationBarsPadding(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val index = pagerState.currentPage
                                if (totalAmount > 1) {
                                    val picIndex = items[index].overallIndex
                                    Text(
                                        text = "$picIndex / $totalAmount",
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                IconButton(
                                    enabled = !isScanningQr,
                                    onClick = {
                                        if (isScanningQr) return@IconButton
                                        isScanningQr = true
                                        ImageUtil.download(
                                            this@PhotoViewActivity,
                                            items[index].originUrl,
                                            true
                                        ) { uri: Uri ->
                                            lifecycleScope.launch(Dispatchers.IO) {
                                                val qrText = runCatching {
                                                    decodeQrCode(this@PhotoViewActivity, uri)
                                                }.getOrNull()
                                                withContext(Dispatchers.Main) {
                                                    isScanningQr = false
                                                    if (isFinishing || isDestroyed) return@withContext
                                                    if (qrText == null) {
                                                        toastShort(R.string.toast_scan_nothing)
                                                    } else {
                                                        scannedQrText = qrText
                                                        qrDialogState.show()
                                                    }
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = stringResource(id = R.string.title_scan)
                                    )
                                }
                                IconButton(onClick = {
                                    toastShort(R.string.toast_preparing_share_pic)
                                    ImageUtil.download(
                                        this@PhotoViewActivity,
                                        items[index].originUrl,
                                        true
                                    ) { uri: Uri ->
                                        if (isFinishing || isDestroyed) return@download
                                        val chooser = Intent(Intent.ACTION_SEND).apply {
                                            type = Intent.normalizeMimeType("image/jpeg")
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }.let {
                                            Intent.createChooser(
                                                it,
                                                getString(R.string.title_share_pic)
                                            )
                                        }
                                        runCatching {
                                            startActivity(chooser)
                                        }
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(id = R.string.title_share_pic)
                                    )
                                }
                                IconButton(onClick = {
                                    ImageUtil.download(
                                        this@PhotoViewActivity,
                                        items[index].originUrl
                                    )
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = stringResource(id = R.string.desc_download_pic)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            scannedQrText?.let { qrText ->
                val qrUri = remember(qrText) {
                    runCatching { Uri.parse(qrText.trim()) }.getOrNull()
                }
                val isSupportedUri = remember(qrUri) {
                    qrUri?.scheme?.lowercase() in SUPPORTED_QR_SCHEMES
                }
                AlertDialog(
                    dialogState = qrDialogState,
                    onDismiss = { scannedQrText = null },
                    title = {
                        Text(text = stringResource(id = R.string.title_scan_text))
                    },
                    content = {
                        SelectionContainer {
                            Text(text = qrText)
                        }
                    },
                    buttons = {
                        if (isSupportedUri && qrUri != null) {
                            DialogPositiveButton(
                                text = stringResource(id = R.string.button_scan_open),
                                onClick = {
                                    if (qrUri.toTiebaDirection() != null) {
                                        startActivity(
                                            Intent(Intent.ACTION_VIEW, qrUri)
                                                .setPackage(packageName)
                                        )
                                        finish()
                                    } else {
                                        runCatching {
                                            startActivity(Intent(Intent.ACTION_VIEW, qrUri))
                                        }.onFailure {
                                            toastShort(R.string.toast_scan_no_app)
                                        }
                                    }
                                }
                            )
                            DialogNegativeButton(
                                text = stringResource(id = R.string.button_scan_copy),
                                onClick = {
                                    TiebaUtil.copyText(this@PhotoViewActivity, qrText)
                                }
                            )
                        } else {
                            DialogPositiveButton(
                                text = stringResource(id = R.string.button_scan_copy),
                                onClick = {
                                    TiebaUtil.copyText(this@PhotoViewActivity, qrText)
                                }
                            )
                        }
                        DialogNegativeButton(
                            text = stringResource(id = R.string.btn_close)
                        )
                    }
                )
            }
        }
    }

    override fun onCreateContent(systemUiController: SystemUiController) {
        systemUiController.isSystemBarsVisible = false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        return try {
            super.dispatchTouchEvent(ev)
        } catch (e: RuntimeException) {
            e.printStackTrace()
            true
        }
    }

    companion object {
        const val EXTRA_PHOTO_VIEW_DATA = "photo_view_data"
        private val SUPPORTED_QR_SCHEMES = setOf(
            "http",
            "https",
            "tblite",
            "tbfrs",
            "tbpb",
            "tbusercenter",
            "com.baidu.tieba",
            "tiebaclient",
        )
    }
}