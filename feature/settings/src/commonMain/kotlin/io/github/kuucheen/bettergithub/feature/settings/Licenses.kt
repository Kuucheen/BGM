package io.github.kuucheen.bettergithub.feature.settings

/** Something packed into the app whose license text, the resource [file], has to come with it. */
internal class BundledAsset(val name: String, val author: String, val license: String, val file: String)

internal class Library(val name: String, val license: String, val url: String)

internal val bundledAssets = listOf(
    BundledAsset("Mona Sans", "GitHub", "SIL Open Font License 1.1", "MonaSans-OFL.txt"),
    BundledAsset("Octicons", "GitHub", "MIT License", "Octicons-MIT.txt"),
    BundledAsset("github-markdown-css", "Sindre Sorhus", "MIT License", "github-markdown-css-MIT.txt"),
    BundledAsset("MathJax", "The MathJax Consortium", "Apache License 2.0", "MathJax-Apache-2.0.txt"),
)

private const val APACHE = "Apache License 2.0"
private const val MIT = "MIT License"

internal val libraries = listOf(
    Library("Kotlin and kotlinx libraries", APACHE, "https://github.com/JetBrains/kotlin"),
    Library("Compose Multiplatform", APACHE, "https://github.com/JetBrains/compose-multiplatform"),
    Library("AndroidX", APACHE, "https://github.com/androidx/androidx"),
    Library("Ktor", APACHE, "https://github.com/ktorio/ktor"),
    Library("Apollo Kotlin", MIT, "https://github.com/apollographql/apollo-kotlin"),
    Library("Koin", APACHE, "https://github.com/InsertKoinIO/koin"),
    Library("Coil", APACHE, "https://github.com/coil-kt/coil"),
    Library("Okio", APACHE, "https://github.com/square/okio"),
    Library("Ksoup", MIT, "https://github.com/fleeksoft/ksoup"),
    Library("Multiplatform Settings", APACHE, "https://github.com/russhwolf/multiplatform-settings"),
    Library("FileKit", MIT, "https://github.com/vinceglb/FileKit"),
    Library("Primer Primitives", MIT, "https://github.com/primer/primitives"),
)
