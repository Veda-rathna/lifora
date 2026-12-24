import ActivityKit
import Foundation

/// Starts, changes and ends the one Live Activity Lifora has: the running focus timer.
@available(iOS 16.2, *)
enum FocusShow {
    /// Changes happen one after the other, in the order they were asked for.
    @MainActor private static var last: Task<Void, Never>?

    /// nil takes it away.
    static func show(_ state: FocusAttributes.ContentState?) {
        Task { @MainActor in
            let before = last
            last = Task { @MainActor in
                await before?.value
                await change(state)
            }
        }
    }

    /// Returns when all that was asked for until now is on the screen.
    @MainActor static func settled() async {
        // what [show] was just asked is taken up first
        await Task { @MainActor in }.value
        await last?.value
    }

    @MainActor private static func change(_ state: FocusAttributes.ContentState?) async {
        let open = Activity<FocusAttributes>.activities.filter { $0.activityState == .active || $0.activityState == .stale }
        guard let state else {
            for a in open { await a.end(nil, dismissalPolicy: .immediate) }
            return
        }
        // when its time is up and Lifora sleeps, it says so
        let content = ActivityContent(state: state, staleDate: state.paused == nil ? state.end : nil)
        if let a = open.first { return await a.update(content) }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        _ = try? Activity.request(attributes: FocusAttributes(), content: content)
    }
}
