import WidgetKit

/// What a widget shows at a certain time.
struct WidgetEntry: TimelineEntry {
    let date: Date
    let kind: WidgetKind
    /// `owner/name`. Only widgets about a repository have one, and only after the user has chosen it.
    var repository: String?
    /// Null until the app has been started once.
    var setup: WidgetSetup?
    /// Null until the app has loaded something for this widget.
    var content: WidgetContent?

    static func stored(_ kind: WidgetKind, repository: String? = nil) -> WidgetEntry {
        let suffix = repository.map { "-" + $0.lowercased().replacingOccurrences(of: "/", with: ",") } ?? ""
        let name = kind.rawValue + suffix
        return WidgetEntry(
            date: .now,
            kind: kind,
            repository: repository,
            setup: WidgetFolder.read("setup", as: WidgetSetup.self),
            content: WidgetFolder.read(name, as: WidgetContent.self)
        )
    }

    /// Only the app loads something new, and tells the widgets. This keeps times such as "5m" correct until then.
    var timeline: Timeline<WidgetEntry> { Timeline(entries: [self], policy: .after(date.addingTimeInterval(15 * 60))) }

    /// The page behind the title.
    var url: URL? {
        guard let setup else { return nil }
        return appLink([setup.webUrl, repository, kind.facts.path].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: "/"))
    }
}

/// Links that start with this instead of `https` open in the app.
func appLink(_ url: String) -> URL? {
    guard let rest = url.range(of: "://") else { return nil }
    return URL(string: "bettergithub" + url[rest.lowerBound...])
}

struct AccountProvider: TimelineProvider {
    let kind: WidgetKind

    func placeholder(in _: Context) -> WidgetEntry { .stored(kind) }

    func getSnapshot(in _: Context, completion: @escaping (WidgetEntry) -> Void) { completion(.stored(kind)) }

    func getTimeline(in _: Context, completion: @escaping (Timeline<WidgetEntry>) -> Void) { completion(WidgetEntry.stored(kind).timeline) }
}

struct RepositoryProvider: AppIntentTimelineProvider {
    let kind: WidgetKind

    func placeholder(in _: Context) -> WidgetEntry { .stored(kind) }

    func snapshot(for intent: ChooseRepository, in _: Context) async -> WidgetEntry { .stored(kind, repository: intent.repository?.id) }

    func timeline(for intent: ChooseRepository, in _: Context) async -> Timeline<WidgetEntry> {
        WidgetEntry.stored(kind, repository: intent.repository?.id).timeline
    }
}
