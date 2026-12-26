import SwiftUI
import WidgetKit

/// The colors of a widget. Where the system tints widgets it only keeps their opacity, so every surface has to be translucent there.
struct WidgetTheme {
    let palette: WidgetPalette?
    let isTinted: Bool

    init(setup: WidgetSetup?, scheme: ColorScheme, mode: WidgetRenderingMode) {
        palette = scheme == .dark ? setup?.dark : setup?.light
        isTinted = mode != .fullColor
    }

    var background: Color { palette.map { Color(argb: $0.background) } ?? Color(.systemBackground) }

    var tile: Color {
        if isTinted { return .primary.opacity(0.12) }
        return palette.map { Color(argb: $0.tile) } ?? Color(.secondarySystemBackground)
    }

    func tone(_ name: String) -> Color {
        let isMuted = name == "Muted"
        if isTinted { return .primary.opacity(isMuted ? 0.7 : 1) }
        return palette?.tones[name].map(Color.init(argb:)) ?? (isMuted ? .secondary : .primary)
    }

    /// From 0 for no contributions to 4 for the most.
    func contributions(_ level: Int) -> Color {
        if isTinted { return .primary.opacity(0.12 + 0.22 * Double(level)) }
        guard let colors = palette?.contributions, colors.indices.contains(level) else { return .clear }
        return Color(argb: colors[level])
    }
}

extension EnvironmentValues {
    @Entry var widgetTheme = WidgetTheme(setup: nil, scheme: .light, mode: .fullColor)
}

/// An Octicon, in one of the colors by meaning.
struct Octicon: View {
    @Environment(\.widgetTheme) private var theme
    let name: String
    var tone = "Muted"
    var size: CGFloat = 16

    var body: some View {
        Image(name).resizable().scaledToFit().frame(width: size, height: size).foregroundStyle(theme.tone(tone)).widgetAccentable()
            .accessibilityHidden(true)
    }
}
