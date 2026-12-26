import Shared
import SwiftUI

@main
struct BetterGitHubApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    var body: some Scene {
        WindowGroup {
            Screen(app: delegate.app)
                .ignoresSafeArea()
                .onOpenURL { delegate.app.open(url: $0.absoluteString) }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    let app = IosApp(
        version: AppDelegate.info("CFBundleShortVersionString"),
        oauthClientId: AppDelegate.info("OAuthClientId"),
        systemWidgets: WidgetKitWidgets()
    )

    func application(_: UIApplication, didFinishLaunchingWithOptions _: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        #if DEBUG
            // For trying out the app without a token, see AGENTS.md.
            let environment = ProcessInfo.processInfo.environment
            if let proxy = environment["BGM_PROXY"] { app.signInThroughProxy(address: proxy) }
            if let url = environment["BGM_URL"] { app.open(url: url) }
        #endif
        return true
    }

    private static func info(_ key: String) -> String {
        Bundle.main.object(forInfoDictionaryKey: key) as? String ?? ""
    }
}

/// Everything on the screen is drawn by the shared code.
private struct Screen: UIViewControllerRepresentable {
    let app: IosApp

    func makeUIViewController(context _: Context) -> UIViewController { app.createScreen() }

    func updateUIViewController(_: UIViewController, context _: Context) {}
}
