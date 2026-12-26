/// Every widget there is, with the same words as `WidgetKind` in the shared code. `SwiftWidgetsTest` compares them.
enum WidgetKind: String {
    case inbox = "Inbox"
    case pulls = "Pulls"
    case reviews = "Reviews"
    case issues = "Issues"
    case work = "Work"
    case contributions = "Contributions"
    case streak = "Streak"
    case favorites = "Favorites"
    case releases = "Releases"
    case trending = "Trending"
    case shortcuts = "Shortcuts"
    case repository = "Repository"
    case runs = "Runs"
    case openIssues = "OpenIssues"
    case openPulls = "OpenPulls"

    enum Layout { case list, tiles, contributions, streak, repository }

    struct Facts {
        let title: String
        let icon: String
        let layout: Layout
        let emptyText: String
        let path: String

        init(_ title: String, _ icon: String, _ layout: Layout, _ emptyText: String, _ path: String) {
            self.title = title
            self.icon = icon
            self.layout = layout
            self.emptyText = emptyText
            self.path = path
        }
    }

    var facts: Facts {
        switch self {
        case .inbox: Facts("Notifications", "inbox", .list, "All caught up!", "notifications")
        case .pulls: Facts("Pull requests", "git-pull-request", .list, "You have no open pull requests.", "pulls")
        case .reviews: Facts("Review requests", "eye", .list, "Nobody is waiting for your review.", "pulls/review-requested")
        case .issues: Facts("Assigned issues", "issue-opened", .list, "No open issues are assigned to you.", "issues/assigned")
        case .work: Facts("My work", "home", .tiles, "", "")
        case .contributions: Facts("Contributions", "graph", .contributions, "", "")
        case .streak: Facts("Streak", "flame", .streak, "", "")
        case .favorites: Facts("Favorites", "star", .list, "Add repositories to your favorites on the start page of the app.", "")
        case .releases: Facts("New releases", "tag", .list, "The repositories you starred have no releases.", "")
        case .trending: Facts("Trending", "flame", .list, "Nothing new here.", "trending")
        case .shortcuts: Facts("Shortcuts", "rocket", .tiles, "", "")
        case .repository: Facts("Repository", "repo", .repository, "", "")
        case .runs: Facts("Workflow runs", "play", .list, "No workflows have run yet.", "actions")
        case .openIssues: Facts("Repository issues", "issue-opened", .list, "No issues are open.", "issues")
        case .openPulls: Facts("Repository pull requests", "git-pull-request", .list, "No pull requests are open.", "pulls")
        }
    }
}
