import Foundation

/// The files the app writes for its widgets, see `WidgetStore` in the shared code.
enum WidgetFolder {
    /// Null if the app was signed without the right to share a folder with its widgets.
    static let url: URL? = groups.lazy
        .compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }
        .first?.appendingPathComponent("widgets", isDirectory: true)

    static func read<Content: Decodable>(_ name: String, as _: Content.Type) -> Content? {
        guard let url, let data = try? Data(contentsOf: url.appendingPathComponent("\(name).json")) else { return nil }
        return try? JSONDecoder().decode(Content.self, from: data)
    }

    /// AltStore and SideStore can only register groups with other names, and write those into the Info.plist.
    private static var groups: [String] {
        let renamed = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String] ?? []
        return renamed + ["group.io.github.kuucheen.bettergithub"]
    }
}
