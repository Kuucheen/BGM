package io.github.kuucheen.bettergithub.core.ui

import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import io.ktor.client.HttpClient

/** Adds decoders only one platform has, such as animated GIFs on Android. */
internal expect fun ComponentRegistry.Builder.addPlatformComponents()

/** Loads avatars, badges and images in comments. [http] must not add credentials on its own. */
fun createImageLoader(context: PlatformContext, http: HttpClient): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(KtorNetworkFetcherFactory(http))
        add(SvgDecoder.Factory())
        addPlatformComponents()
    }
    .crossfade(true)
    .build()
