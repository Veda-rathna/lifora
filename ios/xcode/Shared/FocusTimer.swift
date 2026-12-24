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
    }
}

/// What a button of the timer does in the app; the app sets it at its start.
enum FocusPress {
    @MainActor static var run: ((_ end: Bool) -> Void)?
}

/// Pause or go on, and end. The iPhone runs it inside Lifora, which it starts for that without showing it.
@available(iOS 17.0, *)
struct FocusButtonIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Focus timer"
    static var isDiscoverable = false

    @Parameter(title: "End") var end: Bool

    init() { end = false }
    init(end: Bool) { self.end = end }

    func perform() async throws -> some IntentResult {
        let end = end
        await MainActor.run { FocusPress.run?(end) }
        // the change goes to the Dynamic Island a moment later, and Lifora may be put to sleep as soon as this returns
        try? await Task.sleep(nanoseconds: 700_000_000)
        return .result()
    }
}
