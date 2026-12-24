import ActivityKit
import Foundation

/// Starts, changes and ends the one Live Activity Lifora has: the running focus timer.
@available(iOS 16.2, *)
enum FocusShow {
    /// Changes happen one after the other, in the order they were asked for.
    @MainActor private static var last: Task<Void, Never>?

    /// While a button of the timer is at work, what is to be shown waits here for it.
    @MainActor private static var held: [FocusAttributes.ContentState?]?

    /// nil takes it away.
    static func show(_ state: FocusAttributes.ContentState?) {
        Task { @MainActor in
            if held != nil { held?.append(state); return }
            let before = last
            last = Task { @MainActor in
                await before?.value
                await change(state)
            }
        }
    }

    /// Does [act] for a button and shows what came of it. Lifora may be asleep behind other apps, where the iPhone only takes a change from the button's own
    /// work, so the change is made here and not in a task of its own.
    @MainActor static func press(_ act: @MainActor () async -> Void) async {
        held = []
        await act()
        // what [show] was just asked is taken up first
        await Task { @MainActor in }.value
        let states = held ?? []
        held = nil
        await last?.value
        NSLog("Focus timer: button done, \(states.count) changes to show")
        if let state = states.last { await change(state) }
        NSLog("Focus timer: changes shown")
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
