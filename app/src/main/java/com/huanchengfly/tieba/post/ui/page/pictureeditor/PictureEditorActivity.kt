package com.huanchengfly.tieba.post.ui.page.pictureeditor

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.huanchengfly.tieba.post.activities.BaseActivity
import com.huanchengfly.tieba.post.ui.common.theme.compose.TiebaLiteTheme
import com.huanchengfly.tieba.post.ui.utils.rememberSystemUiController
import com.huanchengfly.tieba.post.ui.widgets.compose.AppToastHost

/** The addresses of the picture before and after. */
class EditedPicture(val original: String, val edited: String)

/** Opens the editor with the address of a picture. The result is null if nothing was changed. */
object EditPictureContract : ActivityResultContract<String, EditedPicture?>() {
    internal const val EXTRA_ORIGINAL = "original"
    internal const val EXTRA_EDITED = "edited"

    override fun createIntent(context: Context, input: String): Intent =
        Intent(context, PictureEditorActivity::class.java).putExtra(EXTRA_ORIGINAL, input)

    override fun parseResult(resultCode: Int, intent: Intent?): EditedPicture? {
        if (resultCode != Activity.RESULT_OK) return null
        return EditedPicture(
            original = intent?.getStringExtra(EXTRA_ORIGINAL) ?: return null,
            edited = intent.getStringExtra(EXTRA_EDITED) ?: return null
        )
    }
}

class PictureEditorActivity : BaseActivity() {
    override val isNeedImmersionBar: Boolean = false
    override val isNeedFixBg: Boolean = false
    override val isNeedSetTheme: Boolean = false

    private val viewModel: PictureEditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val original = intent.getStringExtra(EditPictureContract.EXTRA_ORIGINAL)
        if (original == null) {
            finish()
            return
        }
        viewModel.open(original)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TiebaLiteTheme {
                val systemUiController = rememberSystemUiController()
                SideEffect {
                    // The editor is dark in every theme
                    systemUiController.setStatusBarColor(Color.Transparent, darkIcons = false)
                    systemUiController.setNavigationBarColor(
                        Color.Transparent,
                        darkIcons = false,
                        navigationBarContrastEnforced = false
                    )
                }
                val result = viewModel.result
                LaunchedEffect(result) {
                    if (result is PictureEditorViewModel.Result.Edited) {
                        setResult(
                            RESULT_OK,
                            Intent()
                                .putExtra(EditPictureContract.EXTRA_ORIGINAL, original)
                                .putExtra(EditPictureContract.EXTRA_EDITED, result.uri)
                        )
                    }
                    if (result != null) finish()
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    PictureEditorPage(viewModel = viewModel, onClose = { finish() })
                    AppToastHost()
                }
            }
        }
    }
}
