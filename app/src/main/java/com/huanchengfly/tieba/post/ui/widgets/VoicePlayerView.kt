package com.huanchengfly.tieba.post.ui.widgets

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.ColorFilter
import android.net.Uri
import android.util.AttributeSet
import android.view.MenuItem
import android.view.View
import android.view.View.OnLongClickListener
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.SimpleColorFilter
import com.airbnb.lottie.model.KeyPath
import com.airbnb.lottie.value.LottieValueCallback
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.utils.ColorStateListUtils
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.DisplayUtil
import com.huanchengfly.tieba.post.utils.FileUtil
import com.huanchengfly.tieba.post.utils.PopupUtil

/** Shows a voice message. [VoicePlayback] plays it, because this view goes when it is scrolled away. */
class VoicePlayerView @JvmOverloads constructor(
    context: Context?,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RelativeLayout(context, attrs, defStyleAttr), OnLongClickListener,
    PopupMenu.OnMenuItemClickListener {
    private lateinit var time: TextView
    private lateinit var icon: ImageView
    private lateinit var animationView: LottieAnimationView
    private lateinit var progressBar: ProgressBar

    var url: String? = null
    var onLongClickDownload: (() -> Unit)? = null

    var isMini = false
        set(value) {
            field = value
            reloadView()
        }

    /** Null while this voice is not the one being played */
    var state: VoiceState? = null
        set(value) {
            if (field == value) return
            field = value
            showState()
        }

    init {
        initView()
    }

    private fun reloadView() {
        val layoutParams = animationView.layoutParams
        if (isMini) {
            layoutParams.width = DisplayUtil.dp2px(context, 64f)
            layoutParams.height = DisplayUtil.dp2px(context, 12f)
            setPadding(
                DisplayUtil.dp2px(context, 4f), DisplayUtil.dp2px(
                    context, 2f
                ), DisplayUtil.dp2px(context, 4f), DisplayUtil.dp2px(
                    context, 2f
                )
            )
        } else {
            layoutParams.width = DisplayUtil.dp2px(context, 96f)
            layoutParams.height = DisplayUtil.dp2px(context, 18f)
            setPadding(
                DisplayUtil.dp2px(context, 8f), DisplayUtil.dp2px(
                    context, 4f
                ), DisplayUtil.dp2px(context, 8f), DisplayUtil.dp2px(
                    context, 4f
                )
            )
        }
        animationView.layoutParams = layoutParams
    }

    private fun initView() {
        backgroundTintList = ColorStateList.valueOf(
            ThemeUtils.getColorByAttr(
                context,
                R.attr.colorAccent
            )
        )
        setBackgroundResource(R.drawable.bg_audio)
        setOnLongClickListener(this)
        foreground = ContextCompat.getDrawable(context, R.drawable.fg_ripple_radius_50dp)
        inflate(context, R.layout.layout_audio, this)
        time = findViewById(R.id.audio_text)
        icon = findViewById(R.id.audio_play_icon)
        animationView = findViewById<LottieAnimationView>(R.id.audio_wave_anim).apply {
            val colorRes: Int = R.color.default_color_primary
            val csl = ColorStateListUtils.createColorStateList(context, colorRes)
            val filter = SimpleColorFilter(csl.defaultColor)
            val keyPath = KeyPath("**")
            val callback = LottieValueCallback<ColorFilter>(filter)
            addValueCallback(keyPath, LottieProperty.COLOR_FILTER, callback)
        }
        progressBar = findViewById(R.id.audio_play_progress)
        reloadView()
        showState()
    }

    private fun calculateTime(sec: Int): String {
        val min = sec / 60
        return if (min > 0) {
            min.toString() + "'" + sec % 60 + "''"
        } else {
            "$sec''"
        }
    }

    fun setTime(milliseconds: Int) {
        time.text = calculateTime(milliseconds / 1000)
    }

    private fun showState() {
        val isLoading = state == VoiceState.Loading
        icon.visibility = if (isLoading) GONE else VISIBLE
        progressBar.visibility = if (isLoading) VISIBLE else GONE
        icon.setImageResource(
            if (state == VoiceState.Playing) R.drawable.ic_round_pause_circle_filled_18dp
            else R.drawable.ic_round_play_circle_filled_18dp
        )
        animationView.visibility = if (state == null || isLoading) GONE else VISIBLE
        if (state == VoiceState.Playing) animationView.playAnimation()
        else animationView.pauseAnimation()
    }

    fun downloadAudio() {
        val audioUrl = url ?: return
        val uri = Uri.parse(audioUrl)
        val md5 = uri.getQueryParameter("voice_md5")
        FileUtil.downloadBySystem(
            context,
            FileUtil.FILE_TYPE_AUDIO,
            audioUrl,
            (md5 ?: System.currentTimeMillis().toString()) + ".mp3"
        )
    }

    override fun onLongClick(v: View): Boolean {
        // Not for one that was recorded here
        if (url?.startsWith("http") != true) return false
        if (onLongClickDownload != null) {
            onLongClickDownload?.invoke()
            return true
        }
        val popupMenu = PopupUtil.create(this)
        popupMenu.inflate(R.menu.menu_audio_long_click)
        popupMenu.setOnMenuItemClickListener(this)
        popupMenu.show()
        return true
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        if (item.itemId == R.id.menu_download) {
            downloadAudio()
            return true
        }
        return false
    }
}
