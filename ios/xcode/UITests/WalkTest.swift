import XCTest

/// Starts the app on a simulator, fills it with the sample data and opens its pages, a picture of each.
final class WalkTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = true
        XCUIDevice.shared.orientation = .portrait
        _ = Self.began
    }

    private func picture(_ name: String) {
        // moving things come to rest
        Thread.sleep(forTimeInterval: 1.2)
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }

    /// How long something may take to appear. GitHub's Macs stand still for a while now and then; where all is well, nothing is waited for.
    private static let patience: TimeInterval = 30
    private var patience: TimeInterval { Self.patience }

    /// What the page offers, for the message when something is missing.
    private func names() -> String {
        app.descendants(matching: .any).allElementsBoundByIndex.prefix(80).map(\.label).filter { !$0.isEmpty }.joined(separator: " | ")
    }

    /// Whatever has this name: Compose gives its buttons and texts to the iPhone's screen reader, and so to this test.
    @discardableResult
    private func tap(_ name: String, part: Bool = false, wait: TimeInterval = WalkTest.patience, file: StaticString = #filePath, line: UInt = #line) -> Bool {
        let e = app.descendants(matching: .any).matching(NSPredicate(format: part ? "label BEGINSWITH %@" : "label == %@", name)).firstMatch
        guard e.waitForExistence(timeout: wait) else { XCTFail("no \(name); there is: \(names())", file: file, line: line); return false }
        e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        return true
    }

    /// Scrolls a long list, such as Settings, until the row is clear of the title and of the bar at the bottom. Then presses it.
    private func reach(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let row = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH %@", name)).firstMatch
        guard row.waitForExistence(timeout: patience) else { return XCTFail("no \(name); there is: \(names())", file: file, line: line) }
        for _ in 0..<8 {
            let at = row.frame.midY / app.frame.height
            if at > 0.75 { app.swipeUp(velocity: .slow) } else if at < 0.2 { app.swipeDown(velocity: .slow) } else { break }
            // a press while the list still glides only stops it
            var last = row.frame.midY
            for _ in 0..<10 { Thread.sleep(forTimeInterval: 0.4); let now = row.frame.midY; if now == last { break }; last = now }
        }
        tap(name, part: true, file: file, line: line)
    }

    /// Scrolls a form in a sheet only as far as the button needs, and presses it. A swipe ([reach]) pulls a short form past its end,
    /// and iOS can go on telling where the button was at that moment: the press then lands beside it.
    private func dragTo(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let row = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", name)).firstMatch
        guard row.waitForExistence(timeout: patience) else { return XCTFail("no \(name); there is: \(names())", file: file, line: line) }
        let high = app.frame.height
        let from = app.coordinate(withNormalizedOffset: CGVector(dx: 0.97, dy: 0.7))
        for _ in 0..<8 {
            let more = row.frame.midY - high * 0.78
            print("WALK \(name) at \(row.frame), the screen is \(high) high")
            if more <= 0 { break }
            // the first points only say that it is a drag
            from.press(forDuration: 0.05, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -min(more + 12, high * 0.3))), withVelocity: .slow, thenHoldForDuration: 0.5)
            Thread.sleep(forTimeInterval: 1)
        }
        tap(name, file: file, line: line)
    }

    /// Presses a tab of the bar at the bottom and makes sure that its page opened: a press that does nothing would otherwise only show in the picture.
    private func openTab(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let all = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", name))
        guard all.firstMatch.waitForExistence(timeout: patience) else { return XCTFail("no tab \(name); there is: \(names())", file: file, line: line) }
        let found = all.allElementsBoundByIndex
        let bar = found.max { $0.frame.midY < $1.frame.midY }!
        let at = bar.frame
        bar.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        let open = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@ AND selected == true", name)).firstMatch
        if !open.waitForExistence(timeout: patience) { XCTFail("\(name) did not open; pressed \(at), all of that name: \(found.map(\.frame)); there is: \(names())", file: file, line: line) }
    }

    /// The words above a field, or the button that opened its page, have its name too: the field is the last of them.
    private func write(_ text: String, into name: String, file: StaticString = #filePath, line: UInt = #line) {
        let field = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", name))
        guard field.firstMatch.waitForExistence(timeout: patience) else { return XCTFail("no \(name); there is: \(names())", file: file, line: line) }
        field.element(boundBy: field.count - 1).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        guard app.keyboards.firstMatch.waitForExistence(timeout: 5) else { return XCTFail("no keyboard for \(name)", file: file, line: line) }
        app.typeText(text)
    }

    private func see(_ part: String, wait: TimeInterval = WalkTest.patience, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", part)).firstMatch.waitForExistence(timeout: wait), "no \(part); there is: \(names())", file: file, line: line)
    }

    /// The first press after Lifora's first start sometimes gets lost on GitHub's Mac, which is still busy with the new app: then it is pressed again, as a person
    /// would, and the log says so. Then come the pages of the first start, once on a new phone: the features, those of Money, the look, Social Link, and what was picked.
    private func useWithoutGoogle(file: StaticString = #filePath, line: UInt = #line) {
        let next = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Choose your features")).firstMatch
        for n in 1...3 {
            guard tap("Use without Google", file: file, line: line) else { return }
            // a minute, as in trySample: pressing it again while it goes away ends the test
            if next.waitForExistence(timeout: 60) { return firstPages(file: file, line: line) }
            print("Test note: press \(n) on Use without Google did nothing")
        }
    }

    private func firstPages(file: StaticString = #filePath, line: UInt = #line) {
        let pages = ["Choose your features", "What do you need in Money?", "Make Lifora yours", "Do you use Social Link too?", "Your Lifora is ready"]
        // Lifora goes on at the page where a test before was cut off
        let at = pages.firstIndex { title in app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", title)).firstMatch.exists } ?? 0
        for n in at..<(pages.count - 1) {
            picture("01-setup-\(n + 1)")
            // this press can get lost too on a busy Mac. Here the button stays, so pressing it again is safe as long as the page before is still shown
            let next = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", pages[n + 1])).firstMatch
            for press in 1...3 {
                guard tap("Continue", file: file, line: line) else { return }
                if next.waitForExistence(timeout: 60) { break }
                print("Test note: press \(press) on Continue at \(pages[n]) did nothing")
            }
            see(pages[n + 1], file: file, line: line)
        }
    }

    /// The last page, answered with the sample. On a busy Mac this press can get lost like the first one. Such a Mac can also need half a minute to leave the page, so the
    /// second press waits long enough: pressing a button that goes away at that moment ends the test.
    private func trySample(file: StaticString = #filePath, line: UInt = #line) {
        let button = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Try with sample data")).firstMatch
        for n in 1...3 {
            guard tap("Try with sample data", wait: 30, file: file, line: line) else { return }
            let from = Date()
            while button.exists, Date().timeIntervalSince(from) < 60 { Thread.sleep(forTimeInterval: 0.5) }
            if !button.exists { return }
            print("Test note: press \(n) on Try with sample data did nothing")
        }
        XCTFail("the sample data did not come", file: file, line: line)
    }

    /// Opens Lifora with the sample data in it. Whichever test comes first on a Mac finds an empty phone, so every test can start with this. If the test before ended
    /// during the first start, Lifora opens at the page where that was, and this goes on from there: one slow moment must not make all the tests after it fail.
    private func start() {
        app.launch()
        let home = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Home")).firstMatch
        let empty = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Use without Google")).firstMatch
        let begun = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH %@", "Step ")).firstMatch
        let from = Date()
        while !home.exists, !empty.exists, !begun.exists, Date().timeIntervalSince(from) < 60 { Thread.sleep(forTimeInterval: 0.5) }
        if empty.exists { useWithoutGoogle(); trySample() } else if begun.exists { firstPages(); trySample() }
        // the whole name: "Home, Calendar and Tasks" stands on the first start too
        XCTAssertTrue(home.waitForExistence(timeout: 40), "no Home; there is: \(names())")
    }

    func testPages() {
        app.launch()
        guard app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Use without Google")).firstMatch.waitForExistence(timeout: 40) else { return walk() }
        see("Keep your data in your Google Drive", wait: 30)
        picture("01-start")
        // this build machine has no Google account: signing in is only opened where a client is set up
        useWithoutGoogle()
        see("Try with sample data")
        picture("02-ready")
        trySample()
        walk()
    }

    private func walk() {
        picture("03-home")
        // the name in the bottom bar goes after a moment
        Thread.sleep(forTimeInterval: 2)
        picture("03-home-still")
        for (n, t) in ["Calendar", "Tasks", "Money"].enumerated() { openTab(t); picture("0\(n + 4)-\(t.lowercased())") }
        app.swipeUp()
        picture("07-money-down")
        tap("Bills"); tap("Subscriptions only")
        picture("14-subscriptions")
        tap("More")
        picture("08-more")
        tap("Settings")
        picture("09-settings")
        reach("Lock and hidden")
        see("Lock Lifora")
        picture("15-lock")
        tap("Back")
        reach("Themes and colours")
        see("Gradient")
        picture("12-colours") // the ring round the chosen colour
        app.swipeUp() // dark or light stands under the themes and the colours, where the tab bar may cover it
        tap("Light")
        picture("12-look-light")
        tap("Home")
        picture("13-home-light")
        tap("Search everything")
        picture("10-search")
        // on a phone the keyboard comes when the field is tapped, not before
        write("bill", into: "Search everything")
        picture("11-search-typed")
        XCTAssertEqual(app.state, .runningForeground)
    }

    /// The buttons and forms the app draws itself: a task is written, saved and found.
    func testTask() {
        start()
        app.open(URL(string: "lifora://open?tab=tasks")!)
        Thread.sleep(forTimeInterval: 1)
        tap("New task", part: true)
        picture("30-new-task")
        write("Buy a new lamp", into: "What needs doing?")
        picture("31-new-task-typed")
        tap("Save", part: true)
        // the first thing with a date: Lifora asks once whether it may remind
        let later = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Not now")).firstMatch
        if later.waitForExistence(timeout: 8) { picture("32-get-reminders"); tap("Not now") }
        see("Buy a new lamp")
        picture("32-tasks-after")
        for (n, t) in ["Habits", "Goals", "Focus", "Progress", "Assets", "Renewals"].enumerated() {
            tap("More"); tap(t)
            picture("4\(n)-\(t.lowercased())")
        }
    }

    /// A template of one's own is made, changed and used.
    func testTemplate() {
        start()
        tap("Add")
        tap("Chores", part: true)
        // under the sample people of Social Link, so further down
        dragTo("From template")
        see("Tap one to add it to your tasks")
        picture("50-templates")
        tap("New template")
        write("Monthly shopping", into: "Template name")
        picture("51-new-template")
        tap("Save")
        see("Monthly shopping")
        tap("Edit Monthly shopping")
        see("Edit template")
        picture("52-edit-template")
        tap("Cancel")
        tap("Monthly shopping", part: true)
        see("Added under To sort")
        picture("53-template-used")
    }

    /// When the first test on this Mac began, which is just after Lifora was installed.
    private static let began = Date()

    /// Right after Lifora is installed the iPhone draws all its widgets once, for some minutes on GitHub's Mac, and the Dynamic Island is drawn by the same part of
    /// Lifora. Waits until that is over. The tests before this one use the time (Xcode runs them by name, so the timer's come last).
    private func settle() {
        let left = 300 - Date().timeIntervalSince(Self.began)
        if left > 0 { Thread.sleep(forTimeInterval: left) }
        print("Test note: waited \(Int(max(left, 0))) s for the widgets to settle")
    }

    /// The focus timer over another page, and in the Dynamic Island when Lifora is left.
    func testTimerOutside() {
        start()
        settle()
        app.open(URL(string: "lifora://open?tab=track&focus=timer")!)
        tap("Start session", part: true)
        see("Pause")
        tap("Tasks")
        see("Focus timer")
        picture("60-focus-bar")
        tap("Focus timer", part: true)
        see("End and save")
        picture("60-focus-bar-open")
        tap("Close")
        XCUIDevice.shared.press(.home)
        // GitHub's Mac is slow: the island needs a while to settle
        Thread.sleep(forTimeInterval: 10)
        picture("61-focus-island")
        let home = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        // touched and held, the Dynamic Island opens
        home.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0)).withOffset(CGVector(dx: 0, dy: 32)).press(forDuration: 1.2)
        Thread.sleep(forTimeInterval: 3)
        picture("62-focus-island-open")
        let pause = home.buttons["Pause"].firstMatch
        XCTAssertTrue(pause.waitForExistence(timeout: 5), "no timer in the Dynamic Island: \(home.debugDescription.prefix(3000))")
        if pause.exists { pause.tap() }
        // Lifora has slept for a while by now, and has to change it without being opened. Asked only now and then: asking keeps this Mac busy, and the iPhone
        // stops Lifora's widgets when they take too long to draw
        let pressed = Date()
        NSLog("Focus timer: test pressed Pause")
        while !home.buttons["Resume"].firstMatch.exists, Date().timeIntervalSince(pressed) < 180 { Thread.sleep(forTimeInterval: 5) }
        XCTAssertTrue(home.buttons["Resume"].firstMatch.exists, "the Dynamic Island did not pause")
        NSLog("Focus timer: test sees Resume")
        print("Test note: the Dynamic Island took \(Int(Date().timeIntervalSince(pressed))) s to pause")
        picture("63-focus-island-paused")
        app.activate()
        tap("Focus timer", part: true)
        see("Resume")
        picture("64-focus-back")
        tap("End and save")
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 2)
        picture("65-focus-ended")
    }

    /// Left alone, the running timer has the screen for itself. A touch brings the page back, and so does coming back from the Home Screen.
    func testTimerAlone() {
        start()
        let alone = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "The time is")).firstMatch
        app.open(URL(string: "lifora://open?tab=track&focus=timer")!)
        tap("Start session", part: true)
        see("Pause")
        for n in 1...2 {
            XCTAssertTrue(alone.waitForExistence(timeout: 60), "the timer did not get the screen for itself; there is: \(names())")
            picture("68-focus-alone-\(n)")
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            see("Pause")
            XCTAssertFalse(alone.exists, "a touch did not bring the page back")
        }
        // away for a moment, and away for longer than it waits
        for away in [3.0, 25.0] {
            XCUIDevice.shared.press(.home)
            Thread.sleep(forTimeInterval: away)
            app.activate()
            XCTAssertTrue(app.wait(for: .runningForeground, timeout: 15), "Lifora did not come back after \(away) s")
            Thread.sleep(forTimeInterval: 4)
            XCTAssertEqual(app.state, .runningForeground, "Lifora ended by itself after \(away) s away")
        }
        XCTAssertFalse(alone.exists, "coming back must show the page first")
        see("Pause")
        tap("Stop and save")
    }

    /// The Dynamic Island takes the colours picked in Settings.
    func testTimerXLook() {
        start()
        func colour(_ name: String) { tap("More"); tap("Settings"); reach("Themes and colours"); tap(name) }
        colour("Purple")
        app.open(URL(string: "lifora://open?tab=track&focus=timer")!)
        tap("Start session", part: true)
        see("Pause")
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 10)
        picture("66-focus-look")
        let home = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        home.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0)).withOffset(CGVector(dx: 0, dy: 32)).press(forDuration: 1.2)
        Thread.sleep(forTimeInterval: 3)
        picture("67-focus-look-open")
        XCTAssertTrue(home.buttons["Pause"].firstMatch.waitForExistence(timeout: 10), "no timer in the Dynamic Island")
        app.activate()
        tap("Tasks")
        tap("Focus timer", part: true)
        tap("End and save")
        colour("White")
    }

    /// With "Reduce Motion", which the workflow turns on for this one: pages, tabs and sheets open at once and still work.
    func testLessMotion() {
        XCTAssertTrue(UIAccessibility.isReduceMotionEnabled, "Reduce Motion is not on")
        start()
        for t in ["Calendar", "Tasks", "Money"] { openTab(t) }
        tap("Bills"); tap("Subscriptions only")
        app.swipeUp()
        openTab("Home")
        tap("More"); tap("Habits")
        see("New habit")
        openTab("Home")
        tap("Add"); tap("Chores", part: true); dragTo("From template")
        see("Tap one to add it to your tasks")
        tap("New template")
        see("Template name")
        XCTAssertEqual(app.state, .runningForeground)
    }

    /// A button of Lifora is put into the Control Center, and opens its form from there.
    func testControls() {
        start()
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 3)
        let home = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        func at(_ x: Double, _ y: Double) -> XCUICoordinate { home.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)) }
        func find(_ part: String) -> XCUIElement { home.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] %@", part)).firstMatch }
        func press(_ part: String) {
            let e = find(part)
            guard e.waitForExistence(timeout: 20) else { return XCTFail("no \(part) in the Control Center: \(home.debugDescription.prefix(6000))") }
            e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            Thread.sleep(forTimeInterval: 3)
        }
        at(0.93, 0.005).press(forDuration: 0.1, thenDragTo: at(0.93, 0.6))
        Thread.sleep(forTimeInterval: 4)
        picture("70-control-center")
        at(0.5, 0.9).press(forDuration: 2)
        Thread.sleep(forTimeInterval: 3)
        picture("71-control-center-edit")
        press("Add a Control")
        picture("72-controls")
        let search = home.searchFields.firstMatch
        if search.waitForExistence(timeout: 10) { search.tap(); search.typeText("Lifora") }
        Thread.sleep(forTimeInterval: 4)
        picture("73-controls-of-lifora")
        press("Add expense")
        picture("74-control-added")
        // the first press ends the changing, the second is the button's own
        at(0.5, 0.95).tap()
        Thread.sleep(forTimeInterval: 3)
        press("Add expense")
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 60), "the button did not open Lifora")
        see("Add expense", wait: 30)
        picture("75-opened-by-control")
    }

    /// The data is still there after the app was ended, and a widget's link opens its page.
    func testRestartAndLink() {
        start()
        Thread.sleep(forTimeInterval: 3)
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
