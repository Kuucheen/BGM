package io.github.kuucheen.bettergithub.core.markup.render

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.svg.Svg
import coil3.svg.height
import coil3.svg.isSvg
import coil3.svg.width
import io.github.kuucheen.bettergithub.core.markup.html.RepoFile
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import kotlin.math.roundToInt
import okio.Buffer
import okio.use

/**
 * Keeps the size an SVG gives itself, which Coil replaces by the size it is shown in. Badges can't be laid out without it.
 * The image stays a vector, so it is sharp at every size.
 */
internal class NaturalSizeSvgDecoder(private val source: ImageSource) : Decoder {
    override suspend fun decode(): DecodeResult {
        val svg = source.source().use(Svg.Parser.DEFAULT::parse)
        val box = svg.viewBox
        val width = svg.width.takeIf { it > 0 } ?: box?.width ?: DEFAULT_WIDTH
        val height = svg.height.takeIf { it > 0 } ?: box?.let { width * it.height / it.width } ?: DEFAULT_HEIGHT
        if (box == null) svg.viewBox = Svg.ViewBox(0f, 0f, width, height)
        // Not in percent, which on Android means the whole screen.
        svg.width(width.toString())
        svg.height(height.toString())
        return DecodeResult(svg.asImage(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)), isSampled = false)
    }

    object Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val isSvg = result.mimeType == "image/svg+xml" || DecodeUtils.isSvg(result.source.source())
            return if (isSvg) NaturalSizeSvgDecoder(result.source) else null
        }
    }

    private companion object {
        // What browsers use for images without a size.
        const val DEFAULT_WIDTH = 300f
        const val DEFAULT_HEIGHT = 150f
    }
}

/** Goes through the API, which also has the files of private repositories. */
internal suspend fun GitHubClient.loadRepoFile(file: RepoFile): ByteArray =
    getBytes("/repos/${file.repo}/contents/${file.path.replace(" ", "%20")}", "ref" to file.ref)

/** Loads images with [loadRepoFile]. */
internal class RepoFileFetcher(private val file: RepoFile, private val github: GitHubClient, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        return SourceFetchResult(ImageSource(Buffer().write(github.loadRepoFile(file)), options.fileSystem), mimeType = null, DataSource.NETWORK)
    }

    class Factory(private val github: GitHubClient) : Fetcher.Factory<RepoFile> {
        override fun create(data: RepoFile, options: Options, imageLoader: ImageLoader): Fetcher = RepoFileFetcher(data, github, options)
    }
}
