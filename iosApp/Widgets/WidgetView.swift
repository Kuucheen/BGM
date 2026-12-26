import SwiftUI
import WidgetKit

/// A whole widget of any kind and size.
struct WidgetView: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.widgetRenderingMode) private var mode
    @Environment(\.widgetFamily) private var family
    let entry: WidgetEntry

    var body: some View {
        let theme = WidgetTheme(setup: entry.setup, scheme: scheme, mode: mode)
        Group {
            switch family {
            case .accessoryCircular, .accessoryRectangular, .accessoryInline: LockScreenView(entry: entry)
            default: HomeScreenView(entry: entry)
            }
        }
        .environment(\.widgetTheme, theme)
        .containerBackground(theme.background, for: .widget)
        .widgetURL(entry.url)
    }
}

private struct HomeScreenView: View {
    @Environment(\.widgetTheme) private var theme
    @Environment(\.widgetFamily) private var family
    let entry: WidgetEntry

    var body: some View {
        let facts = entry.kind.facts
        if let problem = entry.missing {
            MessageView(icon: facts.icon, text: problem)
        } else if let content = entry.content {
            if let problem = content.problem {
                MessageView(icon: "alert", text: problem)
            } else if facts.layout == .list, family == .systemSmall, let count = content.count {
                CountView(facts: facts, count: count, detail: entry.repository ?? facts.title)
            } else {
                VStack(alignment: .leading, spacing: 8) {
                    HeaderView(entry: entry, count: content.count)
                    ContentView(entry: entry, content: content)
                }
            }
        }
    }
}

extension WidgetEntry {
    /// What the user has to do before there can be any content.
    var missing: String? {
        if setup == nil { return "Open BGM once to use its widgets." }
        if setup?.accountId == nil { return "Sign in to BGM to use this widget." }
        if [.repository, .runs, .openIssues, .openPulls].contains(kind), repository == nil {
            return "Touch and hold to edit this widget and choose a repository."
        }
        return content == nil ? "Open BGM once to load this widget." : nil
    }
}

private struct ContentView: View {
    let entry: WidgetEntry
    let content: WidgetContent

    var body: some View {
        switch entry.kind.facts.layout {
        case .list:
            let rows = content.rows ?? []
            if rows.isEmpty {
                MessageView(icon: content.count == nil ? entry.kind.facts.icon : "check-circle", text: entry.kind.facts.emptyText)
            } else {
                RowsView(rows: rows, now: entry.date)
            }
        case .tiles: TilesView(tiles: content.tiles ?? [])
        case .contributions: if let contributions = content.contributions { ContributionsView(contributions: contributions) }
        case .streak: if let contributions = content.contributions { StreakView(contributions: contributions) }
        case .repository: RepositoryView(content: content, now: entry.date)
        }
    }
}

private struct HeaderView: View {
    @Environment(\.widgetTheme) private var theme
    let entry: WidgetEntry
    let count: String?

    var body: some View {
        HStack(spacing: 6) {
            Octicon(name: entry.kind.facts.icon, size: 14)
            // With the icon, the name of the repository says enough.
            Text(entry.repository ?? entry.kind.facts.title).font(.system(size: 13, weight: .semibold))
                .foregroundStyle(theme.tone("Default"))
                .lineLimit(1)
            Spacer(minLength: 0)
            if let count {
                Text(count).font(.system(size: 11, weight: .medium)).foregroundStyle(theme.tone("Muted"))
                    .padding(.horizontal, 7)
                    .padding(.vertical, 1)
                    .background(theme.tile, in: Capsule())
            }
        }
    }
}

struct MessageView: View {
    @Environment(\.widgetTheme) private var theme
    let icon: String
    let text: String

    var body: some View {
        VStack(spacing: 6) {
            Octicon(name: icon, size: 20)
            Text(text).font(.system(size: 12)).foregroundStyle(theme.tone("Muted")).multilineTextAlignment(.center).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct CountView: View {
    @Environment(\.widgetTheme) private var theme
    let facts: WidgetKind.Facts
    let count: String
    let detail: String

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Octicon(name: facts.icon, tone: count == "0" ? "Muted" : "Accent", size: 24)
            Spacer()
            Text(count).font(.system(size: 40, weight: .bold)).foregroundStyle(theme.tone("Default")).minimumScaleFactor(0.5).lineLimit(1)
            Text(detail).font(.system(size: 13)).foregroundStyle(theme.tone("Muted")).lineLimit(2)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}
