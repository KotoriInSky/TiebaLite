package com.huanchengfly.tieba.post.ui.page.scan

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size as PixelSize
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.utils.LightStatusBarIcons
import com.huanchengfly.tieba.post.ui.widgets.compose.Button
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.launchUrl
import com.huanchengfly.tieba.post.utils.toTiebaDirection
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The same code is not reported again right after its dialog was closed. */
private const val REPEAT_MILLIS = 3000L

@Destination
@Composable
fun ScanPage(navigator: DestinationsNavigator) {
    val context = LocalContext.current
    val account = LocalAccount.current
    val coroutineScope = rememberCoroutineScope()

    fun isCameraAllowed() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    var isAllowed by remember { mutableStateOf(isCameraAllowed()) }
    var isRefused by remember { mutableStateOf(false) }
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        isAllowed = it
        isRefused = !it
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Opening the camera takes a while, and would hold up the animation between the pages
    var isSettled by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle) {
        lifecycle.withResumed { isSettled = true }
        if (!isAllowed) permissionRequest.launch(Manifest.permission.CAMERA)
    }
    // It can also be allowed in the settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isAllowed = isCameraAllowed() }

    var target by remember { mutableStateOf<ScanTarget?>(null) }
    var lastText by remember { mutableStateOf("") }
    var lastTime by remember { mutableStateOf(0L) }
    var isLeaving by remember { mutableStateOf(false) }

    fun open(link: ScanTarget.Link) {
        val direction = link.url.toUri().toTiebaDirection()
        isLeaving = true
        navigator.navigateUp()
        if (direction != null) navigator.navigate(direction)
        else launchUrl(context, navigator, link.url)
    }

    fun onScan(text: String) {
        if (target != null || isLeaving) return
        val now = SystemClock.elapsedRealtime()
        val isRepeated = text == lastText && now - lastTime < REPEAT_MILLIS
        lastText = text
        lastTime = now
        if (isRepeated) return
        val scanned = ScanTarget.of(text)
        when {
            scanned is ScanTarget.Link && scanned.isBaidu -> open(scanned)
            scanned is ScanTarget.App && scanned.uri.toUri().toTiebaDirection() != null ->
                open(ScanTarget.Link(scanned.uri, "", true))

            scanned is ScanTarget.Login && account == null ->
                context.toastShort(R.string.toast_scan_login_first)

            else -> target = scanned
        }
    }

    val pictureRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) coroutineScope.launch {
            val text = withContext(Dispatchers.Default) {
                runCatching { decodeQrCode(context, uri) }.getOrNull()
            }
            if (text == null) {
                context.toastShort(R.string.toast_scan_nothing)
            } else {
                lastText = ""
                onScan(text)
            }
        }
    }

    LightStatusBarIcons(enabled = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        var isTorchOn by remember { mutableStateOf(false) }
        if (isAllowed) {
            if (isSettled) {
                Camera(
                    isPaused = target != null || isLeaving,
                    isTorchOn = isTorchOn,
                    onStop = { isTorchOn = false },
                    onScan = {
                        // Not any more while the page slides out
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onScan(it)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            ScanFrame(isMoving = target == null, modifier = Modifier.fillMaxSize())
        } else if (isRefused) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.tip_scan_permission),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                ) {
                    Text(text = stringResource(id = R.string.button_scan_permission))
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = { navigator.navigateUp() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(id = R.string.button_back),
                    tint = Color.White
                )
            }
            Text(
                text = stringResource(id = R.string.title_scan),
                color = Color.White,
                style = MaterialTheme.typography.h6,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 40.dp)
        ) {
            val hasTorch = remember {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
            }
            if (isAllowed && hasTorch) {
                ScanButton(
                    icon = if (isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    text = stringResource(id = R.string.button_scan_torch),
                    onClick = { isTorchOn = !isTorchOn }
                )
            }
            ScanButton(
                icon = Icons.Rounded.PhotoLibrary,
                text = stringResource(id = R.string.button_scan_picture),
                onClick = {
                    pictureRequest.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        }
    }

    target?.let { scanned ->
        key(scanned) {
            ScanDialog(
                target = scanned,
                accountName = account?.run { nameShow ?: name }.orEmpty(),
                onDismiss = {
                    lastTime = SystemClock.elapsedRealtime()
                    target = null
                },
                onConfirm = {
                    when (scanned) {
                        is ScanTarget.Login -> {
                            isLeaving = true
                            AccountUtil.prepareLoginCookies(scanned.url)
                            navigator.navigateUp()
                            navigator.navigate(WebViewPageDestination(scanned.url))
                        }

                        is ScanTarget.Link -> open(scanned)
                        is ScanTarget.App -> context.openApp(scanned.uri)
                        is ScanTarget.Text -> TiebaUtil.copyText(context, scanned.text)
                    }
                }
            )
        }
    }
}

private fun Context.openApp(uri: String) {
    try {
        startActivity(
            Intent(Intent.ACTION_VIEW, uri.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        )
    } catch (e: ActivityNotFoundException) {
        toastShort(R.string.toast_scan_no_app)
    } catch (e: SecurityException) {
        toastShort(R.string.toast_scan_no_app)
    }
}

@Composable
private fun ScanDialog(
    target: ScanTarget,
    accountName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val dialogState = rememberDialogState()
    LaunchedEffect(Unit) { dialogState.show() }
    ConfirmDialog(
        dialogState = dialogState,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmText = stringResource(
            id = when (target) {
                is ScanTarget.Login -> R.string.button_scan_login
                is ScanTarget.Text -> R.string.button_scan_copy
                else -> R.string.button_scan_open
            }
        ),
        title = {
            Text(
                text = stringResource(
                    id = when (target) {
                        is ScanTarget.Login -> R.string.title_scan_login
                        is ScanTarget.Link -> R.string.title_scan_link
                        is ScanTarget.App -> R.string.title_scan_app
                        is ScanTarget.Text -> R.string.title_scan_text
                    }
                )
            )
        }
    ) {
        Text(
            text = when (target) {
                is ScanTarget.Login -> stringResource(id = R.string.message_scan_login, accountName)
                is ScanTarget.Link ->
                    stringResource(id = R.string.message_scan_link, target.host, target.url.short())

                is ScanTarget.App -> target.uri.short()
                is ScanTarget.Text -> target.text.short()
            }
        )
    }
}

/** A code can hold several thousand characters. */
private fun String.short() = if (length > 300) take(300) + "…" else this

@Composable
private fun Camera(
    isPaused: Boolean,
    isTorchOn: Boolean,
    onStop: () -> Unit,
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // The page is stopped as soon as it begins to slide out. The camera goes on until it is gone.
    val cameraOwner = LocalActivity.current as? LifecycleOwner ?: lifecycleOwner
    val currentIsPaused by rememberUpdatedState(isPaused)
    val currentOnScan by rememberUpdatedState(onScan)
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            // The default is too coarse for codes with much in them
            imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        PixelSize(1280, 720),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
        }
    }
    DisposableEffect(controller, cameraOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val decoder = CameraQrDecoder()
        controller.setImageAnalysisAnalyzer(executor) { image ->
            val text = image.use { if (currentIsPaused) null else decoder.decode(it) }
            if (text != null) mainExecutor.execute { currentOnScan(text) }
        }
        controller.bindToLifecycle(cameraOwner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
        }
    }
    LaunchedEffect(isTorchOn) { controller.enableTorch(isTorchOn) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onStop() }

    var isStreaming by remember { mutableStateOf(false) }
    val appearance = animateFloatAsState(
        targetValue = if (isStreaming) 1f else 0f,
        animationSpec = tween(200),
        label = "camera"
    )
    AndroidView(
        factory = {
            PreviewView(it).apply {
                previewStreamState.observe(lifecycleOwner) { state ->
                    if (state == PreviewView.StreamState.STREAMING) isStreaming = true
                }
                // The other one does not follow the animation between pages
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = controller
            }
        },
        modifier = modifier.graphicsLayer { alpha = appearance.value }
    )
}

/** Only shows where to hold the code, all of the picture is searched. */
@Composable
private fun ScanFrame(isMoving: Boolean, modifier: Modifier = Modifier) {
    val color = ExtendedTheme.colors.primary
    val transition = rememberInfiniteTransition(label = "scan")
    val position by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "line"
    )
    Canvas(modifier = modifier) {
        val side = minOf(size.minDimension * 0.7f, 320.dp.toPx())
        val topLeft = Offset((size.width - side) / 2, (size.height - side) / 2 - 40.dp.toPx())
        val radius = 24.dp.toPx()
        val frame = Path().apply {
            addRoundRect(RoundRect(Rect(topLeft, Size(side, side)), CornerRadius(radius)))
        }
        clipPath(frame, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.5f)) }
        drawPath(frame, Color.White, style = Stroke(width = 2.dp.toPx()))
        if (isMoving) {
            val y = topLeft.y + radius + (side - 2 * radius) * position
            drawLine(
                color = color,
                start = Offset(topLeft.x + radius, y),
                end = Offset(topLeft.x + side - radius, y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ScanButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f))
        ) {
            Icon(imageVector = icon, contentDescription = text, tint = Color.White)
        }
        Text(text = text, color = Color.White, style = MaterialTheme.typography.caption)
    }
}
