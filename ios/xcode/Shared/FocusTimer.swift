import ActivityKit
import AppIntents
import Foundation

/// The focus timer as the Dynamic Island and the lock screen get it. The words are made in Kotlin (FocusNotice).
@available(iOS 16.2, *)
struct FocusAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var detail: String?
        var start: Date
        var end: Date
        var countsUp: Bool
        /// the clock where it stands, while paused
        var paused: String?
        /// how full the bar was then, 0...1; nil in a timer that an older Lifora started
        var part: Double?
        /// the look picked in Lifora (FocusIsland.colors)
        var colors: [String]?
    }
}

/// What a button of the timer does in the app; the app sets it at its start. It returns once the Dynamic Island shows the change.
enum FocusPress {
    @MainActor static var run: (@MainActor (_ end: Bool) async -> Void)?
}

/// Pause or go on, and end. The iPhone runs it inside Lifora, which it starts for that without showing it.
@available(iOS 17.0, *)
struct FocusButtonIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Focus timer"
    static var isDiscoverable = false

    @Parameter(title: "End") var end: Bool

    init() { end = false }
    init(end: Bool) { self.end = end }

    @MainActor func perform() async throws -> some IntentResult {
        // Lifora is put to sleep again as soon as this returns, so all of it has to be done by then
        NSLog("Focus timer: button pressed")
        await FocusPress.run?(end)
        return .result()
    }
}
