package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

object AppToast {
    data class ToastData(val id: Long, val message: String, val durationMillis: Long)

    private val nextId = AtomicLong(0)
    private val hostStack = ArrayList<Any>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val _activeHost = MutableStateFlow<Any?>(null)
    internal val activeHost: StateFlow<Any?> = _activeHost.asStateFlow()
    private val _current = MutableStateFlow<ToastData?>(null)
    val current: StateFlow<ToastData?> = _current.asStateFlow()

    internal fun attachHost(token: Any) {
        synchronized(hostStack) {
            hostStack.remove(token)
            hostStack.add(token)
            _activeHost.value = hostStack.lastOrNull()
        }
    }

    internal fun detachHost(token: Any) {
        synchronized(hostStack) {
            hostStack.remove(token)
            val top = hostStack.lastOrNull()
            _activeHost.value = top
            if (top == null) {
                _current.value = null
            }
        }
    }

    internal fun dismiss(id: Long) {
        if (_current.value?.id == id) {
            _current.value = null
        }
    }

    internal fun showIfHosted(message: CharSequence?, durationMillis: Long = 2200L): Boolean {
        val text = message?.toString()?.trim().orEmpty()
        if (text.isEmpty() || _activeHost.value == null) return false
        _current.value = ToastData(nextId.incrementAndGet(), text, durationMillis)
        return true
    }

    @JvmStatic
    @JvmOverloads
    fun show(context: Context, message: CharSequence?, duration: Int = Toast.LENGTH_SHORT) {
        val text = message?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        val durationMs = if (duration == Toast.LENGTH_LONG) 3500L else 2200L
        if (showIfHosted(text, durationMs)) return
        val appContext = context.applicationContext ?: context
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { Toast.makeText(appContext, text, duration).show() }
        } else {
            mainHandler.post {
                runCatching { Toast.makeText(appContext, text, duration).show() }
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun show(context: Context, @StringRes resId: Int, duration: Int = Toast.LENGTH_SHORT) {
        runCatching { show(context, context.getString(resId), duration) }
    }
}

@Composable
fun AppToastHost(modifier: Modifier = Modifier) {
    val hostToken = remember { Any() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, hostToken) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            AppToast.attachHost(hostToken)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> AppToast.attachHost(hostToken)
                Lifecycle.Event.ON_STOP -> AppToast.detachHost(hostToken)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            AppToast.detachHost(hostToken)
        }
    }
    val activeHost by AppToast.activeHost.collectAsState()
    val isTopHost = activeHost === hostToken
    val current by AppToast.current.collectAsState()
    var shown by remember { mutableStateOf<AppToast.ToastData?>(null) }
    LaunchedEffect(isTopHost, current?.id) {
        val data = if (isTopHost) current else null
        if (data == null) return@LaunchedEffect
        shown = data
        delay(data.durationMillis)
        AppToast.dismiss(data.id)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 72.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = isTopHost && current != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
            exit = fadeOut(tween(150))
        ) {
            shown?.let {
                UnifiedToastCapsule(message = it.message)
            }
        }
    }
}

@Composable
internal fun UnifiedToastCapsule(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isNightMode = ExtendedTheme.colors.isNightMode
    val containerColor = if (isNightMode) Color(0xFF2B2F3B) else Color(0xFF222630)
    val borderColor = Color.White.copy(alpha = if (isNightMode) 0.12f else 0.08f)
    val actionColor = lerp(ExtendedTheme.colors.accent, Color.White, 0.35f)
    val actionText = actionLabel
    val actionCallback = onAction
    val hasAction = !actionText.isNullOrBlank() && actionCallback != null

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(0.5.dp, borderColor),
        elevation = if (isNightMode) 0.dp else 6.dp,
        modifier = modifier.widthIn(max = 320.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(
                start = 18.dp,
                end = if (hasAction) 12.dp else 18.dp,
                top = 10.dp,
                bottom = 10.dp
            )
        ) {
            Text(
                text = message,
                color = Color.White,
                style = MaterialTheme.typography.body2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = if (hasAction) Modifier.weight(1f, fill = false) else Modifier
            )
            if (!actionText.isNullOrBlank() && actionCallback != null) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )
                Text(
                    text = actionText,
                    color = actionColor,
                    style = MaterialTheme.typography.body2,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = actionCallback)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
