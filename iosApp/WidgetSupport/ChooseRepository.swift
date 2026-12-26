import AppIntents

/// The settings of widgets about one repository. The app needs them as well, to find out what to load.
@available(iOS 17, *)
struct ChooseRepository: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Choose a repository"
    static let description = IntentDescription("The repository this widget is about.")

    @Parameter(title: "Repository")
    var repository: RepositoryChoice?
}

@available(iOS 17, *)
struct RepositoryChoice: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Repository"
    static let defaultQuery = RepositoryQuery()

    /// `owner/name`
    let id: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(id)") }
}

@available(iOS 17, *)
struct RepositoryQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [RepositoryChoice] { identifiers.map(RepositoryChoice.init) }

    func suggestedEntities() async throws -> [RepositoryChoice] { known.map(RepositoryChoice.init) }

    /// Besides the known ones, every other repository can be chosen by its full name.
    func entities(matching text: String) async throws -> [RepositoryChoice] {
        let name = text.trimmingCharacters(in: .whitespaces)
        let matches = known.filter { $0.localizedCaseInsensitiveContains(name) }
        let isNew = !matches.contains { $0.caseInsensitiveCompare(name) == .orderedSame }
        let isFullName = name.wholeMatch(of: #/[\w.\-]+/[\w.\-]+/#) != nil
        return ((isNew && isFullName ? [name] : []) + matches).map(RepositoryChoice.init)
    }

    private var known: [String] { WidgetFolder.read("setup", as: Suggestions.self)?.repositories ?? [] }

    private struct Suggestions: Decodable {
        let repositories: [String]?
    }
}
