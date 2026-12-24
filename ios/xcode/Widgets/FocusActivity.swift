import ActivityKit
import SwiftUI
import WidgetKit

/// The running focus timer in the Dynamic Island, and on the lock screen of every iPhone. The iPhone counts by itself. It looks like the small window of the computer app.
@available(iOS 16.2, *)
struct FocusActivity: Widget {
    private static let open = place("tab=track&focus=timer")

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusAttributes.self) { a in
            VStack(alignment: .leading, spacing: 6) {
                HStack { Name(state: a.state); Spacer(minLength: 8); Until(state: a.state, over: a.isStale) }
                Panel(state: a.state, over: a.isStale)
            }
            .padding(.horizontal, 20).padding(.vertical, 16)
            .activityBackgroundTint(Look.bg)
            .activitySystemActionForegroundColor(Look.ink)
            .widgetURL(Self.open)
        } dynamicIsland: { a in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Name(state: a.state).padding(.leading, 6).padding(.top, 4) }
                DynamicIslandExpandedRegion(.trailing) { Until(state: a.state, over: a.isStale).padding(.trailing, 6).padding(.top, 4) }
                DynamicIslandExpandedRegion(.bottom) { Panel(state: a.state, over: a.isStale).padding(.horizontal, 6).padding(.bottom, 4) }
            } compactLeading: {
                Dial(state: a.state, over: a.isStale).padding(.leading, 2)
            } compactTrailing: {
                // a counting text asks for all the width there is, which would stretch the island across the screen
                Clock(state: a.state, over: a.isStale, size: 15).foregroundColor(a.state.color).multilineTextAlignment(.trailing).frame(width: a.state.long ? 60 : 46, alignment: .trailing)
            } minimal: {
                Dial(state: a.state, over: a.isStale)
            }
            .widgetURL(Self.open)
            .keylineTint(a.state.color)
        }
    }
}

@available(iOS 16.2, *)
private extension FocusAttributes.ContentState {
    /// An hour or more needs room for "1:24:59".
    var long: Bool { countsUp || end.timeIntervalSince(start) >= 3600 }
    /// Never empty: a range that ends before it starts would crash.
    var span: ClosedRange<Date> { start...max(end, start.addingTimeInterval(1)) }
    var color: Color { tint.map { Color(hex: $0) } ?? Look.ink }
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
        .font(.system(size: size, weight: .semibold, design: .rounded)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
    }
}

/// The task it is for, or "Focus"; that it is paused stands beside it.
@available(iOS 16.2, *)
private struct Name: View {
    var state: FocusAttributes.ContentState
    var body: some View { Text(state.detail ?? state.title.replacingOccurrences(of: " paused", with: "")).font(.system(size: 15, weight: .semibold)).foregroundColor(Look.ink).lineLimit(1) }
}

@available(iOS 16.2, *)
private struct Until: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        Group {
            if state.paused != nil { Text("Paused") } else if over { Text("Open Lifora") } else if !state.countsUp { Text("until \(state.end, style: .time)") }
        }
        .font(.system(size: 13)).foregroundColor(Look.muted).lineLimit(1).minimumScaleFactor(0.8)
    }
}

/// The time, the buttons, and a bar that fills up while the time runs.
@available(iOS 16.2, *)
private struct Panel: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 12) {
                Clock(state: state, over: over, size: 44).foregroundColor(state.paused == nil ? Look.ink : Look.muted).frame(maxWidth: .infinity, alignment: .leading)
                Buttons(state: state, over: over)
            }
            Group {
                if state.paused != nil { ProgressView(value: state.part ?? 0) } else if over { ProgressView(value: 1.0) } else if !state.countsUp {
                    ProgressView(timerInterval: state.span, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() })
                }
            }
            .progressViewStyle(.linear).tint(state.color).scaleEffect(x: 1, y: 1.5)
        }
    }
}

/// The small sign of the timer: a ring that fills up, with what it is doing inside.
@available(iOS 16.2, *)
private struct Dial: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        ZStack {
            if state.paused != nil || over || state.countsUp {
                Circle().stroke(state.color.opacity(0.35), lineWidth: 2.5).padding(1.25)
            } else {
                ProgressView(timerInterval: state.span, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() }).progressViewStyle(.circular).tint(state.color)
            }
            Image(systemName: state.paused != nil ? "pause.fill" : over ? "checkmark" : "timer").font(.system(size: 10, weight: .bold)).foregroundColor(state.color)
        }
        .frame(width: 24, height: 24)
    }
}

/// Buttons work from iOS 17 on; before that a tap opens Lifora.
@available(iOS 16.2, *)
private struct Buttons: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var body: some View {
        if #available(iOS 17.0, *), !over {
            HStack(spacing: 10) {
                Button(intent: FocusButtonIntent(end: true)) {
                    Image(systemName: "stop.fill").font(.system(size: 15, weight: .semibold)).foregroundColor(Look.ink).frame(width: 44, height: 44).background(Circle().fill(Look.line))
                }.buttonStyle(.plain).accessibilityLabel("End and save")
                Button(intent: FocusButtonIntent(end: false)) {
                    Image(systemName: state.paused == nil ? "pause.fill" : "play.fill").font(.system(size: 20, weight: .semibold)).foregroundColor(Color(hex: "#111113")).frame(width: 50, height: 50).background(Circle().fill(state.color))
                }.buttonStyle(.plain).accessibilityLabel(state.paused == nil ? "Pause" : "Resume")
            }
        }
    }
}
