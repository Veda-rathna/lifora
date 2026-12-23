import SwiftUI
import WidgetKit

/// Lifora's colours (ui/theme/Theme.kt).
enum Look {
    static let bg = Color(hex: "#1c1c1f")
    static let ink = Color(hex: "#f2f2f3")
    static let muted = Color(hex: "#a1a1a8")
    static let line = Color.white.opacity(0.13)
    static let ok = Color(hex: "#5fcf97")
    static let bad = Color(hex: "#ff6b6f")
}

extension Color {
    init(hex: String) {
        let n = UInt32(hex.dropFirst(), radix: 16) ?? 0x7f7f7f
        self.init(red: Double(n >> 16 & 255) / 255, green: Double(n >> 8 & 255) / 255, blue: Double(n & 255) / 255)
    }
}

/// Opens Lifora where [link] says ("tab=tasks").
func place(_ link: String?) -> URL { URL(string: "lifora://open?" + (link ?? "tab=home")) ?? URL(string: "lifora://open?tab=home")! }

extension View {
    /// The ground of a widget. iOS 17 wants to draw it itself, so it can leave it out on the lock screen.
    @ViewBuilder func ground() -> some View {
        if #available(iOS 17, *) { containerBackground(Look.bg, for: .widget) } else { padding().frame(maxWidth: .infinity, maxHeight: .infinity).background(Look.bg) }
    }
}

struct Head: View {
    var title: String
    var sub: String
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(.system(size: 15, weight: .semibold)).foregroundColor(Look.ink)
            Spacer(minLength: 6)
            Text(sub).font(.system(size: 12)).foregroundColor(Look.muted)
        }.lineLimit(1)
    }
}

/// A round tick, filled when done, with a number for a habit of several times a day.
struct Tick: View {
    var row: Snapshot.Row
    var body: some View {
        let c = row.color.map { Color(hex: $0) } ?? Look.muted
        ZStack {
            if row.done == true {
                Circle().fill(row.color == nil ? Look.ink : c)
                Image(systemName: "checkmark").font(.system(size: 9, weight: .bold)).foregroundColor(Look.bg)
            } else {
                Circle().strokeBorder(c, lineWidth: 1.5)
                if let n = row.count { Text(n).font(.system(size: 10, weight: .semibold)).foregroundColor(Look.ink) }
            }
        }.frame(width: 18, height: 18)
    }
}

private let icons = [
    "subscription": "repeat", "income": "banknote", "budget": "chart.pie", "maintenance": "wrench.adjustable", "warranty": "checkmark.shield", "renewal": "doc.text",
    "waiting": "hourglass", "person": "person", "backup": "externaldrive",
]

struct RowView: View {
    var row: Snapshot.Row
    var body: some View {
        if row.kind == "head" {
            Text(row.title).font(.system(size: 12, weight: .semibold)).foregroundColor(Look.muted).frame(maxWidth: .infinity, alignment: .leading)
        } else {
            Link(destination: place(row.link)) {
                HStack(spacing: 8) {
                    if row.kind == "event" { RoundedRectangle(cornerRadius: 1.5).fill(Color(hex: row.color ?? "#a1a1a8")).frame(width: 3, height: 26) }
                    else if let i = row.icon { Image(systemName: icons[i] ?? "circle").font(.system(size: 13)).foregroundColor(Look.muted).frame(width: 18) }
                    else { Tick(row: row) }
                    VStack(alignment: .leading, spacing: 1) {
                        Text(row.title).font(.system(size: 14, weight: .medium)).foregroundColor(row.done == true ? Look.muted : Look.ink).strikethrough(row.done == true && row.kind == "line")
                        if let m = row.meta { Text(m).font(.system(size: 11.5)).foregroundColor(row.bad == true ? Look.bad : Look.muted) }
                    }
                    Spacer(minLength: 4)
                    if let w = row.week { HStack(spacing: 3) { ForEach(w.indices, id: \.self) { Circle().fill(w[$0] ? Color(hex: row.color ?? "#f2f2f3") : Look.line).frame(width: 6, height: 6) } } }
                    if let a = row.amount { Text(a).font(.system(size: 13, weight: .medium)).foregroundColor(row.income == true ? Look.ok : Look.ink).privacySensitive() }
                }.lineLimit(1)
            }.accessibilityElement(children: .combine)
        }
    }
}

/// A list with its heading: as many rows as fit.
struct ListView: View {
    var list: Snapshot.List
    @Environment(\.widgetFamily) private var family
    var body: some View {
        let most = family == .systemLarge ? 8 : 3
        VStack(alignment: .leading, spacing: 7) {
            Head(title: list.title, sub: list.sub)
            if list.rows.isEmpty {
                Spacer()
                Text(list.empty).font(.system(size: 13)).foregroundColor(Look.muted).frame(maxWidth: .infinity)
                Spacer()
            } else {
                ForEach(Array(list.rows.prefix(most).enumerated()), id: \.offset) { RowView(row: $0.element) }
                Spacer(minLength: 0)
            }
        }
    }
}

struct Ring: View {
    var part: Double
    var width: CGFloat = 7
    var body: some View {
        ZStack {
            Circle().stroke(Look.line, lineWidth: width)
            Circle().trim(from: 0, to: min(max(part, 0), 1)).stroke(Look.ink, style: StrokeStyle(lineWidth: width, lineCap: .round)).rotationEffect(.degrees(-90))
        }.padding(width / 2)
    }
}

/// Before Lifora was opened, or a week after it was last.
struct OpenFirst: View {
    @Environment(\.widgetFamily) private var family
    var body: some View {
        Text(family == .accessoryCircular ? "Open" : "Open Lifora to fill this in").font(.system(size: 13)).multilineTextAlignment(.center).foregroundColor(Look.muted)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
