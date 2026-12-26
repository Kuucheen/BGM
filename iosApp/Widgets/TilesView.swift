import SwiftUI
import WidgetKit

/// As many tiles as fit, all of the same size.
struct TilesView: View {
    @Environment(\.widgetFamily) private var family
    let tiles: [WidgetTile]

    var body: some View {
        let columns = family == .systemSmall ? 2 : 3
        VStack(spacing: 6) {
            ForEach(0 ..< 2, id: \.self) { row in
                HStack(spacing: 6) {
                    ForEach(Array(tiles.dropFirst(row * columns).prefix(columns)), id: \.title) { TileView(tile: $0) }
                }
            }
        }
    }
}

struct TileView: View {
    @Environment(\.widgetTheme) private var theme
    @Environment(\.widgetFamily) private var family
    let tile: WidgetTile

    var body: some View {
        if family != .systemSmall, let url = appLink(tile.url) { Link(destination: url) { content } } else { content }
    }

    private var content: some View {
        VStack(spacing: 2) {
            HStack(spacing: 5) {
                Octicon(name: tile.icon, tone: tile.tone, size: 14)
                if let value = tile.value { Text(value).font(.system(size: 16, weight: .bold)).foregroundStyle(theme.tone("Default")) }
            }
            // The icons say enough where there is no room for words.
            if family != .systemSmall { Text(tile.title).font(.system(size: 11)).foregroundStyle(theme.tone("Muted")) }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.7)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(theme.tile, in: RoundedRectangle(cornerRadius: 8))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([tile.value, tile.title].compactMap { $0 }.joined(separator: " "))
    }
}

/// The numbers of a repository, and what happened last in it if there is room for that.
struct RepositoryView: View {
    @Environment(\.widgetTheme) private var theme
    @Environment(\.widgetFamily) private var family
    let content: WidgetContent
    let now: Date

    var body: some View {
        if family == .systemSmall {
            TilesView(tiles: content.tiles ?? [])
        } else {
            VStack(alignment: .leading, spacing: 8) {
                if family == .systemLarge, let description = content.description {
                    Text(description).font(.system(size: 13)).foregroundStyle(theme.tone("Muted")).lineLimit(4)
                }
                HStack(spacing: 6) {
                    ForEach(content.tiles ?? [], id: \.title) { TileView(tile: $0) }
                }
                .frame(maxHeight: 64)
                ForEach(Array((content.rows ?? []).prefix(family == .systemLarge ? 2 : 1).enumerated()), id: \.offset) { _, row in
                    RowView(row: row, now: now)
                }
                if family == .systemLarge { Spacer(minLength: 0) }
            }
        }
    }
}
