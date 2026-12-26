package io.github.kuucheen.bettergithub.core.markup.web

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.ComponentDialog
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Lets videos and diagrams fill the screen. */
internal class FullscreenClient(private val context: Context) : WebChromeClient() {
    private var dialog: ComponentDialog? = null

    /** Android would show a large grey play button behind the real one. */
    override fun getDefaultVideoPoster(): Bitmap = createBitmap(1, 1)

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        val activity = context.findActivity() ?: return callback.onCustomViewHidden()
        val frame = FrameLayout(activity).apply {
            setBackgroundColor(Color.BLACK)
            addView(view, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        dialog = ComponentDialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            setContentView(frame)
            window?.let { window ->
                window.setLayout(MATCH_PARENT, MATCH_PARENT)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowCompat.getInsetsController(window, frame).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            setOnDismissListener {
                frame.removeView(view)
                dialog = null
                callback.onCustomViewHidden()
            }
            show()
        }
    }

    override fun onHideCustomView() {
        dialog?.dismiss()
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
