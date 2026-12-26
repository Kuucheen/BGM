import SwiftUI
import WidgetKit

/// The green squares. The latest weeks are always there, earlier ones as far as there is room.
struct ContributionsView: View {
    private static let days = 7
    @Environment(\.widgetTheme) private var theme
    let contributions: WidgetContributions

    var body: some View {
        let summary = "\(contributions.total.formatted()) \(contributions.total == 1 ? "contribution" : "contributions") in the last year"
        VStack(alignment: .leading, spacing: 6) {
            Canvas { context, size in
                let distance = size.height / CGFloat(Self.days)
                let weeks = contributions.weeks.suffix(max(1, Int(size.width / distance)))
                let start = (size.width - distance * CGFloat(weeks.count)) / 2
                for (column, week) in weeks.enumerated() {
                    for (row, day) in week.enumerated() {
                        guard let level = day.wholeNumberValue else { continue }
                        let corner = CGPoint(x: start + CGFloat(column) * distance, y: CGFloat(row) * distance)
                        let square = CGRect(origin: corner, size: CGSize(width: distance * 0.8, height: distance * 0.8))
                        context.fill(Path(roundedRect: square, cornerRadius: distance * 0.16), with: .color(theme.contributions(level)))
                    }
                }
            }
            .accessibilityHidden(true)
            Text(summary).font(.system(size: 11)).foregroundStyle(theme.tone("Muted")).lineLimit(1).minimumScaleFactor(0.7)
        }
    }
}

struct StreakView: View {
    @Environment(\.widgetTheme) private var theme
    @Environment(\.widgetFamily) private var family
    let contributions: WidgetContributions

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Octicon(name: "flame", tone: contributions.today > 0 ? "Attention" : "Muted", size: 28)
                    Text(contributions.streak.formatted()).font(.system(size: 36, weight: .bold)).foregroundStyle(theme.tone("Default"))
                }
                Text(contributions.streak == 1 ? "day in a row" : "days in a row").font(.system(size: 13))
                    .foregroundStyle(theme.tone("Default"))
                Text(contributions.today > 0 ? "\(contributions.today.formatted()) today" : "Nothing yet today").font(.system(size: 12))
                    .foregroundStyle(theme.tone("Muted"))
            }
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            if family != .systemSmall {
                fact(contributions.longestStreak, "longest streak")
                fact(contributions.total, "in the last year")
            }
        }
    }

    private func fact(_ value: Int, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value.formatted()).font(.system(size: 18, weight: .bold)).foregroundStyle(theme.tone("Default"))
            Text(label).font(.system(size: 11)).foregroundStyle(theme.tone("Muted"))
        }
        .frame(width: 90)
    }
}
