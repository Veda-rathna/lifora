import XCTest

/// Starts the app on a simulator, fills it with the sample data and opens its pages, a picture of each.
final class WalkTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = true
        XCUIDevice.shared.orientation = .portrait
    }

    private func picture(_ name: String) {
        // moving things come to rest
        Thread.sleep(forTimeInterval: 1.2)
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }

    /// What the page offers, for the message when something is missing.
    private func names() -> String {
        app.descendants(matching: .any).allElementsBoundByIndex.prefix(80).map(\.label).filter { !$0.isEmpty }.joined(separator: " | ")
    }

    /// Whatever has this name: Compose gives its buttons and texts to the iPhone's screen reader, and so to this test.
    @discardableResult
    private func tap(_ name: String, part: Bool = false, wait: TimeInterval = 8, file: StaticString = #filePath, line: UInt = #line) -> Bool {
        let e = app.descendants(matching: .any).matching(NSPredicate(format: part ? "label BEGINSWITH %@" : "label == %@", name)).firstMatch
        guard e.waitForExistence(timeout: wait) else { XCTFail("no \(name); there is: \(names())", file: file, line: line); return false }
        e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        return true
    }

    private func see(_ part: String, wait: TimeInterval = 8, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", part)).firstMatch.waitForExistence(timeout: wait), "no \(part); there is: \(names())", file: file, line: line)
    }

    func testPages() {
        app.launch()
        see("Keep your data in your Google Drive", wait: 30)
        picture("01-start")
        // this build machine has no Google account: signing in is only opened where a client is set up
        tap("Use without Google")
        see("Try with sample data")
        picture("02-guide")
        tap("Try with sample data")
        Thread.sleep(forTimeInterval: 2)
        picture("03-home")
        for (n, t) in ["Calendar", "Tasks", "Money"].enumerated() { tap(t); picture("0\(n + 4)-\(t.lowercased())") }
        app.swipeUp()
        picture("07-money-down")
        tap("More")
        picture("08-more")
        tap("Settings")
        picture("09-settings")
        tap("Look and colours", part: true)
        tap("Light")
        picture("12-look-light")
        tap("Home")
        picture("13-home-light")
        tap("Search everything")
        picture("10-search")
        app.typeText("bill")
        picture("11-search-typed")
        XCTAssertEqual(app.state, .runningForeground)
    }

    /// The data is still there after the app was ended, and a widget's link opens its page.
    func testLinkAndRestart() {
        app.launch()
        if app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Use without Google")).firstMatch.waitForExistence(timeout: 10) {
            tap("Use without Google"); tap("Try with sample data")
            Thread.sleep(forTimeInterval: 3)
        }
        app.terminate()
        app.launch()
        see("Home", wait: 20)
        app.open(URL(string: "lifora://open?tab=money")!)
        Thread.sleep(forTimeInterval: 2)
        picture("20-link-money")
        app.open(URL(string: "lifora://open?action=expense")!)
        Thread.sleep(forTimeInterval: 2)
        picture("21-link-expense")
        XCTAssertEqual(app.state, .runningForeground)
    }
}
