import SwiftUI
import WidgetKit

@main
struct BgmWidgets: WidgetBundle {
    var body: some Widget {
        AccountWidgets().body
        MoreWidgets().body
        RepositoryWidgets().body
    }
}

// Swift only accepts ten widgets at once.

private struct AccountWidgets: WidgetBundle {
    var body: some Widget {
        InboxWidget()
        PullsWidget()
        ReviewsWidget()
        IssuesWidget()
        WorkWidget()
        ContributionsWidget()
        StreakWidget()
    }
}

private struct MoreWidgets: WidgetBundle {
    var body: some Widget {
        FavoritesWidget()
        ReleasesWidget()
        TrendingWidget()
        ShortcutsWidget()
    }
}

private struct RepositoryWidgets: WidgetBundle {
    var body: some Widget {
        RepositoryWidget()
        RunsWidget()
        OpenIssuesWidget()
        OpenPullsWidget()
    }
}

private let everySize: [WidgetFamily] = [.systemSmall, .systemMedium, .systemLarge]
private let lockScreen: [WidgetFamily] = [.accessoryCircular, .accessoryRectangular, .accessoryInline]

/// A widget about the account that is signed in.
private func accountWidget(_ kind: WidgetKind, _ description: String, _ families: [WidgetFamily]) -> some WidgetConfiguration {
    StaticConfiguration(kind: kind.rawValue, provider: AccountProvider(kind: kind)) { WidgetView(entry: $0) }
        .configurationDisplayName(kind.facts.title)
        .description(description)
        .supportedFamilies(families)
}

/// A widget about a repository the user chooses.
private func repositoryWidget(_ kind: WidgetKind, _ description: String, _ families: [WidgetFamily]) -> some WidgetConfiguration {
    AppIntentConfiguration(kind: kind.rawValue, intent: ChooseRepository.self, provider: RepositoryProvider(kind: kind)) {
        WidgetView(entry: $0)
    }
        .configurationDisplayName(kind.facts.title)
        .description(description)
        .supportedFamilies(families)
}

struct InboxWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.inbox, "Your unread notifications.", everySize + lockScreen) }
}

struct PullsWidget: Widget {
    var body: some WidgetConfiguration {
        accountWidget(.pulls, "Your open pull requests, and what keeps them from being merged.", everySize + lockScreen)
    }
}

struct ReviewsWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.reviews, "Pull requests that wait for your review.", everySize + lockScreen) }
}

struct IssuesWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.issues, "Open issues that are assigned to you.", everySize + lockScreen) }
}

struct WorkWidget: Widget {
    var body: some WidgetConfiguration {
        accountWidget(.work, "How much is waiting for you, all in one place.", [.systemSmall, .systemMedium])
    }
}

struct ContributionsWidget: Widget {
    var body: some WidgetConfiguration {
        accountWidget(.contributions, "Your contribution graph of the last year.", [.systemSmall, .systemMedium])
    }
}

struct StreakWidget: Widget {
    var body: some WidgetConfiguration {
        accountWidget(.streak, "How many days in a row you have contributed.", [.systemSmall, .systemMedium] + lockScreen)
    }
}

struct FavoritesWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.favorites, "The repositories you chose as favorites.", everySize) }
}

struct ReleasesWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.releases, "The latest releases of the repositories you starred.", everySize) }
}

struct TrendingWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.trending, "New repositories with the most stars this week.", everySize) }
}

struct ShortcutsWidget: Widget {
    var body: some WidgetConfiguration { accountWidget(.shortcuts, "Opens the pages you use most.", [.systemMedium]) }
}

struct RepositoryWidget: Widget {
    var body: some WidgetConfiguration {
        repositoryWidget(.repository, "Stars, issues, checks and the latest release of one repository.", everySize)
    }
}

struct RunsWidget: Widget {
    var body: some WidgetConfiguration { repositoryWidget(.runs, "The latest workflow runs of one repository.", everySize) }
}

struct OpenIssuesWidget: Widget {
    var body: some WidgetConfiguration { repositoryWidget(.openIssues, "The open issues of one repository.", everySize) }
}

struct OpenPullsWidget: Widget {
    var body: some WidgetConfiguration { repositoryWidget(.openPulls, "The open pull requests of one repository.", everySize) }
}
