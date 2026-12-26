import SwiftUI
import WidgetKit

/// As many rows as fit.
struct RowsView: View {
    private static let rowHeight: CGFloat = 34
    let rows: [WidgetRow]
    let now: Date

    var body: some View {
        GeometryReader { space in
            VStack(spacing: 0) {
                ForEach(Array(rows.prefix(max(1, Int(space.size.height / Self.rowHeight))).enumerated()), id: \.offset) { _, row in
                    RowView(row: row, now: now).frame(height: Self.rowHeight)
                }
            }
        }
    }
}

struct RowView: View {
    @Environment(\.widgetTheme) private var theme
    @Environment(\.widgetFamily) private var family
    let row: WidgetRow
    let now: Date

    var body: some View {
        // Small widgets only have one link, for all of it.
        if family != .systemSmall, let url = appLink(row.url) { Link(destination: url) { content } } else { content }
    }

    private var content: some View {
        HStack(spacing: 8) {
            Octicon(name: row.icon, tone: row.tone, size: 14)
            VStack(alignment: .leading, spacing: 1) {
                Text(row.title).font(.system(size: 13)).foregroundStyle(theme.tone("Default"))
                details.font(.system(size: 11))
            }
            .lineLimit(1)
            Spacer(minLength: 0)
            if family != .systemSmall, let time = row.time {
                Text(shortRelativeTime(time, now: now)).font(.system(size: 11)).foregroundStyle(theme.tone("Muted"))
            }
        }
        .contentShape(Rectangle())
    }

    private var details: Text {
        let detail = Text(row.detail).foregroundStyle(theme.tone("Muted"))
        guard let status = row.status else { return detail }
        let start = Text(status).foregroundStyle(theme.tone(row.statusTone ?? "Muted"))
        return row.detail.isEmpty ? start : start + Text(" · ").foregroundStyle(theme.tone("Muted")) + detail
    }
}

/// `5m`, `3h`, `2d`, `4w`, `7mo` or `2y`, as everywhere in the app.
func shortRelativeTime(_ time: Int, now: Date) -> String {
    let minutes = max(0, Int(now.timeIntervalSince1970) - time) / 60
    let days = minutes / 1440
    switch true {
    case minutes < 1: return "now"
    case minutes < 60: return "\(minutes)m"
    case days < 1: return "\(minutes / 60)h"
    case days < 7: return "\(days)d"
    case days < 30: return "\(days / 7)w"
    case days < 365: return "\(days / 30)mo"
    default: return "\(days / 365)y"
    }
}
