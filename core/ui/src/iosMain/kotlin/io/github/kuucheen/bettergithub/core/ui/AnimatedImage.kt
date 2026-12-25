package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import coil3.Canvas
import coil3.Image
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.AnimationDisposalMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Image as SkiaImage

/** An image that moves for as long as it is drawn. It keeps one frame in memory, because all of them can be hundreds of megabytes. */
internal class AnimatedImage(private val codec: Codec) : Image {
    private val frames = codec.framesInfo
    private val bitmap = Bitmap().apply { allocPixels(codec.imageInfo) }
    private var picture: SkiaImage? = null
    private var pictureFrame = -1
    private var next: Job? = null

    /** Reading it while drawing makes Compose draw again when it changes. */
    private var frame by mutableIntStateOf(0)

    override val width get() = codec.width
    override val height get() = codec.height
    override val size get() = width.toLong() * height * BYTES_PER_PIXEL
    override val shareable get() = false

    override fun draw(canvas: Canvas) {
        val current = frame
        if (current != pictureFrame) decode(current)
        picture?.let { canvas.drawImage(it, 0f, 0f) }
        if (frames.size > 1 && next?.isActive != true) next = scope.launch {
            delay(durationOf(current).milliseconds)
            frame = (current + 1) % frames.size
        }
    }

    private fun decode(index: Int) {
        // Most frames only contain what changed since the one before, which then has to be there already.
        val previous = pictureFrame
        val canContinue = previous in 0..<index && previous >= frames[index].requiredFrame &&
            frames[previous].disposalMethod != AnimationDisposalMode.RESTORE_PREVIOUS
        // A broken frame leaves the last one on the screen.
        runCatching { if (canContinue) codec.readPixels(bitmap, index, previous) else codec.readPixels(bitmap, index) }
        picture?.close()
        picture = SkiaImage.makeFromBitmap(bitmap)
        pictureFrame = index
    }

    /** Browsers don't believe very short times either. */
    private fun durationOf(index: Int) = frames[index].duration.let { if (it <= SHORTEST_MILLIS) DEFAULT_MILLIS else it }

    private companion object {
        const val BYTES_PER_PIXEL = 4
        const val SHORTEST_MILLIS = 10
        const val DEFAULT_MILLIS = 100
        val scope = MainScope()
    }
}
