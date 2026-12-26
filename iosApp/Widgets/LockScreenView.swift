import SwiftUI
import WidgetKit

/// One number, and what comes first in the list if there is room for it.
struct LockScreenView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WidgetEntry

    var body: some View {
        switch family {
        case .accessoryInline:
            Label { Text("\(number) \(words)") } icon: { Image(entry.kind.facts.icon) }
        case .accessoryRectangular:
            HStack {
                VStack(alignment: .leading) {
                    Text("\(number) \(words)").font(.headline).widgetAccentable()
                    if let detail { Text(detail).font(.caption).lineLimit(2) }
                }
                Spacer(minLength: 0)
            }
        default:
            ZStack {
                AccessoryWidgetBackground()
                VStack(spacing: 1) {
                    Octicon(name: entry.kind.facts.icon, tone: "Default", size: 16)
                    Text(number).font(.system(size: 18, weight: .semibold)).minimumScaleFactor(0.5).lineLimit(1)
                }
                .padding(6)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("\(number) \(words)")
        }
    }

    private var streak: WidgetContributions? { entry.kind == .streak ? entry.content?.contributions : nil }

    private var number: String { entry.content?.count ?? streak?.streak.formatted() ?? "–" }

    private var words: String { streak == nil ? entry.kind.facts.title.lowercased() : "days in a row" }

    private var detail: String? {
        if let missing = entry.missing ?? entry.content?.problem { return missing }
        if let streak { return streak.today > 0 ? "\(streak.today.formatted()) today" : "Nothing yet today" }
        return entry.content?.rows?.first?.title ?? entry.kind.facts.emptyText
    }
}
