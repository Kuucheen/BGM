package io.github.kuucheen.bettergithub.core.ui

import coil3.ComponentRegistry

internal actual fun ComponentRegistry.Builder.addPlatformComponents() {
    add(GifDecoder.Factory)
}
