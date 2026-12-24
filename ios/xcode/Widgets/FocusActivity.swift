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
                HStack { Name(state: a.state, look: a.state.page); Spacer(minLength: 8); Until(state: a.state, over: a.isStale, look: a.state.page) }
                Panel(state: a.state, over: a.isStale, look: a.state.page)
            }
            .padding(.horizontal, 20).padding(.vertical, 16)
            .activityBackgroundTint(a.state.page.bg)
            .activitySystemActionForegroundColor(a.state.page.ink)
            .widgetURL(Self.open)
        } dynamicIsland: { a in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Name(state: a.state, look: a.state.island).padding(.leading, 6).padding(.top, 4) }
                DynamicIslandExpandedRegion(.trailing) { Until(state: a.state, over: a.isStale, look: a.state.island).padding(.trailing, 6).padding(.top, 4) }
                DynamicIslandExpandedRegion(.bottom) { Panel(state: a.state, over: a.isStale, look: a.state.island).padding(.horizontal, 6).padding(.bottom, 4) }
            } compactLeading: {
                Dial(state: a.state, over: a.isStale).padding(.leading, 2)
            } compactTrailing: {
                // a counting text asks for all the width there is, which would stretch the island across the screen
                Clock(state: a.state, over: a.isStale, size: 15).foregroundColor(a.state.island.tint).multilineTextAlignment(.trailing).frame(width: a.state.long ? 60 : 46, alignment: .trailing)
            } minimal: {
                Dial(state: a.state, over: a.isStale)
            }
            .widgetURL(Self.open)
            .keylineTint(a.state.island.tint)
        }
    }
}

@available(iOS 16.2, *)
private extension FocusAttributes.ContentState {
    /// An hour or more needs room for "1:24:59".
    var long: Bool { countsUp || end.timeIntervalSince(start) >= 3600 }
    /// Never empty: a range that ends before it starts would crash.
    var span: ClosedRange<Date> { start...max(end, start.addingTimeInterval(1)) }
    /// In the island, which is always black.
    var island: Shades { Shades(colors, from: 0, bg: .black) }
    /// On the lock screen, light or dark like the app.
    var page: Shades { Shades(colors, from: 5, bg: colors.flatMap { $0.count > 4 ? Color(hex: $0[4]) : nil } ?? Look.bg) }
}

/// The colours of the look picked in Lifora; its own dark ones for a timer that an older Lifora started.
private struct Shades {
    var bg, tint, onTint, ink, muted: Color
    init(_ all: [String]?, from i: Int, bg: Color) {
        self.bg = bg
        guard let all, all.count >= i + 4 else { tint = Look.ink; onTint = Color(hex: "#111113"); ink = Look.ink; muted = Look.muted; return }
        tint = Color(hex: all[i]); onTint = Color(hex: all[i + 1]); ink = Color(hex: all[i + 2]); muted = Color(hex: all[i + 3])
    }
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
    var look: Shades
    var body: some View { Text(state.detail ?? state.title.replacingOccurrences(of: " paused", with: "")).font(.system(size: 15, weight: .semibold)).foregroundColor(look.ink).lineLimit(1) }
}

@available(iOS 16.2, *)
private struct Until: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var look: Shades
    var body: some View {
        Group {
            if state.paused != nil { Text("Paused") } else if over { Text("Open Lifora") } else if !state.countsUp { Text("until \(state.end, style: .time)") }
        }
        .font(.system(size: 13)).foregroundColor(look.muted).lineLimit(1).minimumScaleFactor(0.8)
    }
}

/// The time, the buttons, and a bar that fills up while the time runs.
@available(iOS 16.2, *)
private struct Panel: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var look: Shades
    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 12) {
                Clock(state: state, over: over, size: 44).foregroundColor(state.paused == nil ? look.ink : look.muted).frame(maxWidth: .infinity, alignment: .leading)
                Buttons(state: state, over: over, look: look)
            }
            Group {
                if state.paused != nil { ProgressView(value: state.part ?? 0) } else if over { ProgressView(value: 1.0) } else if !state.countsUp {
                    ProgressView(timerInterval: state.span, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() })
                }
            }
            .progressViewStyle(.linear).tint(look.tint).scaleEffect(x: 1, y: 1.5)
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
                Circle().stroke(state.island.tint.opacity(0.35), lineWidth: 2.5).padding(1.25)
            } else {
                ProgressView(timerInterval: state.span, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() }).progressViewStyle(.circular).tint(state.island.tint)
            }
            Image(systemName: state.paused != nil ? "pause.fill" : over ? "checkmark" : "timer").font(.system(size: 10, weight: .bold)).foregroundColor(state.island.tint)
        }
        .frame(width: 24, height: 24)
    }
}

/// Buttons work from iOS 17 on; before that a tap opens Lifora.
@available(iOS 16.2, *)
private struct Buttons: View {
    var state: FocusAttributes.ContentState
    var over: Bool
    var look: Shades
    var body: some View {
        if #available(iOS 17.0, *), !over {
            HStack(spacing: 10) {
                Button(intent: FocusButtonIntent(end: true)) {
                    Image(systemName: "stop.fill").font(.system(size: 15, weight: .semibold)).foregroundColor(look.ink).frame(width: 44, height: 44).background(Circle().fill(look.ink.opacity(0.13)))
                }.buttonStyle(.plain).accessibilityLabel("End and save")
                Button(intent: FocusButtonIntent(end: false)) {
                    Image(systemName: state.paused == nil ? "pause.fill" : "play.fill").font(.system(size: 20, weight: .semibold)).foregroundColor(look.onTint).frame(width: 50, height: 50).background(Circle().fill(look.tint))
                }.buttonStyle(.plain).accessibilityLabel(state.paused == nil ? "Pause" : "Resume")
            }
        }
    }
}
