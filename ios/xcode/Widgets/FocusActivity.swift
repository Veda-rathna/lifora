import ActivityKit
import SwiftUI
import WidgetKit

/// The running focus timer in the Dynamic Island, and on the lock screen of every iPhone. The iPhone counts by itself.
@available(iOS 16.2, *)
struct FocusActivity: Widget {
    private static let open = place("tab=track&focus=timer")

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusAttributes.self) { a in
            HStack(spacing: 14) {
                TimerRing(state: a.state, over: a.isStale, width: 5).frame(width: 46, height: 46)
                Words(state: a.state, over: a.isStale)
                Spacer(minLength: 8)
                Buttons(state: a.state, over: a.isStale)
            }
            .padding(16)
            .activityBackgroundTint(Look.bg)
            .activitySystemActionForegroundColor(Look.ink)
            .widgetURL(Self.open)
        } dynamicIsland: { a in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { TimerRing(state: a.state, over: a.isStale, width: 5).frame(width: 46, height: 46).padding(.leading, 4) }
                DynamicIslandExpandedRegion(.center) { Words(state: a.state, over: a.isStale).frame(maxWidth: .infinity, alignment: .leading) }
                DynamicIslandExpandedRegion(.trailing) { Buttons(state: a.state, over: a.isStale).padding(.trailing, 4) }
            } compactLeading: {
                TimerRing(state: a.state, over: a.isStale, width: 3).frame(width: 22, height: 22)
            } compactTrailing: {
                // a counting text asks for all the width there is, which would stretch the island across the screen
                Clock(state: a.state, over: a.isStale, size: 14).multilineTextAlignment(.trailing).frame(width: a.state.long ? 56 : 42, alignment: .trailing)
            } minimal: {
                TimerRing(state: a.state, over: a.isStale, width: 3).frame(width: 22, height: 22)
            }
            .widgetURL(Self.open)
            .keylineTint(Look.ink)
        }
    }
}

@available(iOS 16.2, *)
private extension FocusAttributes.ContentState {
    /// An hour or more needs room for "1:24:59".
    var long: Bool { countsUp || end.timeIntervalSince(start) >= 3600 }
    /// Never empty: a range that ends before it starts would crash.
    var span: ClosedRange<Date> { start...max(end, start.addingTimeInterval(1)) }
}

@available(iOS 16.2, *)
private struct Clock: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var size: CGFloat
    var body: some View {
        Group {
            if let p = state.paused { Text(p) } else if over { Text("Done") } else { Text(timerInterval: state.span, countsDown: !state.countsUp) }
        }
        .font(.system(size: size, weight: .semibold)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
        .foregroundColor(state.paused == nil ? Look.ink : Look.muted)
    }
}

@available(iOS 16.2, *)
private struct Words: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Clock(state: state, over: over, size: 24)
            Text(over ? "\(state.title) \u{00B7} open Lifora to go on" : [state.title, state.detail].compactMap { $0 }.joined(separator: " \u{00B7} "))
                .font(.system(size: 13)).foregroundColor(Look.muted).lineLimit(1)
        }
    }
}

/// Fills up while the time runs.
@available(iOS 16.2, *)
private struct TimerRing: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var width: CGFloat
    var body: some View {
        if state.paused != nil {
            ZStack {
                Circle().stroke(Look.line, lineWidth: width).padding(width / 2)
                Image(systemName: "pause.fill").font(.system(size: width * 3)).foregroundColor(Look.muted)
            }
        } else if over || state.countsUp {
            ZStack {
                Circle().stroke(over ? Look.ok : Look.line, lineWidth: width).padding(width / 2)
                Image(systemName: over ? "checkmark" : "timer").font(.system(size: width * 3.4, weight: .semibold)).foregroundColor(Look.ink)
            }
        } else {
            ProgressView(timerInterval: state.span, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() }).progressViewStyle(.circular).tint(Look.ink)
        }
    }
}

/// Buttons work from iOS 17 on; before that a tap opens Lifora.
@available(iOS 16.2, *)
private struct Buttons: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        if #available(iOS 17.0, *), !over {
            HStack(spacing: 8) {
                button(end: false, state.paused == nil ? "pause.fill" : "play.fill", state.paused == nil ? "Pause" : "Resume")
                button(end: true, "stop.fill", "End and save")
            }
        }
    }

    @available(iOS 17.0, *)
    private func button(end: Bool, _ icon: String, _ name: String) -> some View {
        Button(intent: FocusButtonIntent(end: end)) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundColor(Look.ink).frame(width: 40, height: 40).background(Circle().fill(Look.line))
        }.buttonStyle(.plain).accessibilityLabel(name)
    }
}
