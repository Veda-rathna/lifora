import SwiftUI
import WidgetKit

@main
struct LiforaWidgets: WidgetBundle {
    var body: some Widget {
        TodayWidget()
        HabitsWidget()
        ComingWidget()
        BillsWidget()
        MoneyWidget()
        MonthWidget()
        AddWidget()
        GlanceWidget()
        if #available(iOS 16.2, *) { FocusActivity() }
        if #available(iOS 18.0, *) {
            AddControl()
            VoiceControl()
            ExpenseControl()
            TaskControl()
            FocusControl()
            TodayControl()
        }
    }
}

/// A widget that shows one day of the snapshot.
private func day<V: View>(_ e: Entry, link: String, @ViewBuilder _ show: (Snapshot.Day) -> V) -> some View {
    Group { if let d = e.day { show(d) } else { OpenFirst() } }.widgetURL(place(link)).ground()
}

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "today", provider: Days()) { e in day(e, link: "tab=home") { TodayView(day: $0) } }
            .configurationDisplayName("Today").description("What is due today and what is late.").supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

private struct TodayView: View {
    var day: Snapshot.Day
    @Environment(\.widgetFamily) private var family
    var body: some View {
        if family == .systemSmall {
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .top) {
                    Text("Today").font(.system(size: 15, weight: .semibold)).foregroundColor(Look.ink)
                    Spacer()
                    if day.total > 0 { Ring(part: Double(day.done) / Double(day.total), width: 5).frame(width: 30, height: 30) }
                }
                Spacer(minLength: 0)
                if let r = day.today.rows.first(where: { $0.done != true }) {
                    Text(r.title).font(.system(size: 14, weight: .medium)).foregroundColor(Look.ink).lineLimit(2)
                    if let m = r.meta { Text(m).font(.system(size: 12)).foregroundColor(r.bad == true ? Look.bad : Look.muted).lineLimit(1) }
                }
                Text(day.today.rows.isEmpty ? day.today.empty : day.today.sub).font(.system(size: 12)).foregroundColor(Look.muted).lineLimit(1)
            }.frame(maxWidth: .infinity, alignment: .leading)
        } else { ListView(list: day.today) }
    }
}

struct HabitsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "habits", provider: Days()) { e in day(e, link: "tab=track") { ListView(list: $0.habits) } }
            .configurationDisplayName("Habits").description("Today's habits and the last seven days.").supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct ComingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "coming", provider: Days()) { e in day(e, link: "tab=calendar") { ListView(list: $0.coming) } }
            .configurationDisplayName("Coming up").description("Your next two weeks.").supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct BillsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "bills", provider: Days()) { e in day(e, link: "tab=money&focus=bills") { ListView(list: $0.bills) } }
            .configurationDisplayName("Bills").description("Bills and renewals of the next 30 days.").supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct MoneyWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "money", provider: Days()) { e in day(e, link: "tab=money") { MoneyView(m: $0.money) } }
            .configurationDisplayName("Money this month").description("Spent, earned and left.").supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct MoneyView: View {
    var m: Snapshot.Money
    @Environment(\.widgetFamily) private var family
    private func number(_ name: String, _ v: String, _ c: Color = Look.ink, big: Bool = false) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(name).font(.system(size: 12)).foregroundColor(Look.muted)
            Text(v).font(.system(size: big ? 24 : 16, weight: .semibold)).foregroundColor(c).minimumScaleFactor(0.6).lineLimit(1).privacySensitive()
        }
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Head(title: "This month", sub: "")
            Spacer(minLength: 0)
            HStack(alignment: .bottom, spacing: 18) {
                number("Spent", m.spent, big: true)
                if family == .systemMedium { number("Earned", m.income, Look.ok); number(m.over ? "Over" : "Left", m.left, m.over ? Look.bad : Look.ink) }
            }
            if let p = m.budgetPct, let t = m.budgetText {
                GeometryReader { g in
                    ZStack(alignment: .leading) { Capsule().fill(Look.line); Capsule().fill(p > 100 ? Look.bad : Look.ink).frame(width: g.size.width * min(Double(p) / 100, 1)) }
                }.frame(height: 5)
                Text(t).font(.system(size: 12)).foregroundColor(Look.muted).lineLimit(1).privacySensitive()
            } else if family == .systemSmall { number(m.over ? "Over" : "Left", m.left, m.over ? Look.bad : Look.ink) }
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct MonthWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "month", provider: Days()) { e in day(e, link: "tab=calendar") { MonthView(month: $0.month) } }
            .configurationDisplayName("Month").description("The month with a dot for every kind of plan.").supportedFamilies([.systemLarge])
    }
}

private struct MonthView: View {
    var month: Snapshot.Month
    private let names = ["M", "T", "W", "T", "F", "S", "S"]
    var body: some View {
        VStack(spacing: 6) {
            Head(title: month.name, sub: month.year)
            HStack(spacing: 0) { ForEach(names.indices, id: \.self) { Text(names[$0]).font(.system(size: 11)).foregroundColor(Look.muted).frame(maxWidth: .infinity) } }
            ForEach(month.weeks.indices, id: \.self) { w in
                HStack(spacing: 0) {
                    ForEach(month.weeks[w].indices, id: \.self) { d in
                        let c = month.weeks[w][d]
                        Link(destination: place(c.link)) {
                            VStack(spacing: 2) {
                                Text("\(c.day)").font(.system(size: 14, weight: c.today ? .bold : .regular)).foregroundColor(c.today ? Look.bg : c.here ? Look.ink : Look.muted.opacity(0.5))
                                    .frame(width: 26, height: 26).background(Circle().fill(c.today ? Look.ink : .clear))
                                HStack(spacing: 2) { ForEach(c.dots.indices, id: \.self) { Circle().fill(Color(hex: c.dots[$0])).frame(width: 4, height: 4) } }.frame(height: 4)
                            }.frame(maxWidth: .infinity, maxHeight: .infinity)
                        }
                    }
                }
            }
        }
    }
}

struct AddWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "add", provider: Days()) { _ in AddView().ground() }
            .configurationDisplayName("Add").description("Add an expense or a task, or say it.").supportedFamilies([.systemMedium])
    }
}

private struct AddView: View {
    private let buttons = [("mic", "Say it", "action=quick&voice=1"), ("creditcard", "Expense", "action=expense"), ("checkmark.circle", "Task", "action=task"), ("plus", "More", "action=quick")]
    var body: some View {
        HStack(spacing: 10) {
            ForEach(buttons, id: \.1) { b in
                Link(destination: place(b.2)) {
                    VStack(spacing: 7) {
                        Image(systemName: b.0).font(.system(size: 20)).foregroundColor(Look.ink).frame(width: 52, height: 52).background(Circle().fill(Color.white.opacity(0.12)))
                        Text(b.1).font(.system(size: 12)).foregroundColor(Look.muted)
                    }.frame(maxWidth: .infinity)
                }
            }
        }.frame(maxHeight: .infinity)
    }
}

/// The lock screen: a ring of today, or the next thing to do.
struct GlanceWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "glance", provider: Days()) { e in day(e, link: "tab=home") { GlanceView(day: $0) } }
            .configurationDisplayName("Today at a glance").description("For the lock screen.").supportedFamilies([.accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

private struct GlanceView: View {
    var day: Snapshot.Day
    @Environment(\.widgetFamily) private var family
    var body: some View {
        let next = day.today.rows.first { $0.done != true }
        switch family {
        case .accessoryInline: Text(next?.title ?? "All clear for today")
        case .accessoryCircular:
            Gauge(value: Double(day.done), in: 0...Double(max(day.total, 1))) { Text("Today") } currentValueLabel: { Text("\(day.done)/\(day.total)") }.gaugeStyle(.accessoryCircularCapacity)
        default:
            VStack(alignment: .leading) {
                Text("Today").font(.headline)
                Text(next?.title ?? day.today.empty).lineLimit(1)
                Text(next?.meta ?? day.today.sub).foregroundStyle(.secondary).lineLimit(1)
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}
