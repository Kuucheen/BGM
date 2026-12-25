package io.github.kuucheen.bettergithub.core.ui

import coil3.ImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.ByteString.Companion.encodeUtf8
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data

/** Plays animated GIFs, of which Coil only shows the first frame on iOS. */
internal class GifDecoder(private val source: ImageSource) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = source.use { it.source().readByteArray() }
        return DecodeResult(AnimatedImage(Codec.makeFromData(Data.makeFromBytes(bytes))), isSampled = false)
    }

    object Factory : Decoder.Factory {
        private val header = "GIF8".encodeUtf8()

        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? =
            if (result.source.source().rangeEquals(0, header)) GifDecoder(result.source) else null
    }
}
