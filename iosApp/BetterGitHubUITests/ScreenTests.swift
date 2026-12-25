import XCTest

/// Uses the app with real data and takes pictures of it, see screenshots.sh. Taps go to places, not to elements, so that they
/// arrive the way those of a finger do.
final class ScreenTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = false
    }

    /// Without the proxy only an account from an earlier start can be there.
    func testStaysSignedIn() {
        open("https://github.com/cli/cli")
        app.terminate()
        app.launchEnvironment = [:]
        app.launch()
        capture("still-signed-in")
    }

    func testRepository() {
        open("https://github.com/JetBrains/compose-multiplatform")
        capture("repository")
    }

    func testPullRequest() {
        open("https://github.com/cli/cli/pull/1")
        capture("pull-request")
    }

    func testKeyboard() {
        open(nil)
        tap(0.5, 0.117)
        XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 10))
        app.typeText("compose")
        capture("keyboard")
    }

    func testReadme() {
        open("https://github.com/cli/cli/blob/trunk/README.md")
        capture("readme")
        app.swipeUp()
        app.swipeUp()
        capture("readme-scrolled")
        app.swipeDown()
        app.swipeDown()
        app.swipeDown()
        capture("readme-back-at-top")
        tap(0.6, 0.732)
        capture("readme-link")
    }

    func testBackSwipe() {
        open("https://github.com/cli/cli")
        capture("before-back")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5)))
        capture("after-back")
    }

    private func open(_ url: String?) {
        app.launchEnvironment["BGM_PROXY"] = "http://localhost:8787"
        app.launchEnvironment["BGM_URL"] = url
        app.launch()
        sleep(12)
    }

    private func tap(_ x: Double, _ y: Double) {
        app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap()
    }

    private func capture(_ name: String) {
        sleep(4)
        XCTAssertEqual(app.state, .runningForeground, "The app has crashed")
        guard let folder = ProcessInfo.processInfo.environment["SCREENSHOTS"] else { return }
        let file = URL(fileURLWithPath: folder).appendingPathComponent("\(name).png")
        XCTAssertNoThrow(try XCUIScreen.main.screenshot().pngRepresentation.write(to: file))
    }
}
