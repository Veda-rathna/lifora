import SwiftUI
import WidgetKit

/// What the app wrote down for the widgets (ios/src/main/kotlin/com/lifora/app/widget/PhoneWidgets.kt): today and the days after it. The words are all made there.
struct Snapshot: Decodable {
    var days: [Day]

    struct Row: Decodable {
        var kind: String
        var title: String
        var meta: String?
        var amount: String?
        var bad: Bool?
        var income: Bool?
        var done: Bool?
        var color: String?
        var icon: String?
        var count: String?
        var week: [Bool]?
        var link: String?
    }
    struct List: Decodable { var title: String; var sub: String; var empty: String; var rows: [Row] }
    struct Money: Decodable { var spent: String; var income: String; var left: String; var over: Bool; var budgetPct: Int?; var budgetText: String? }
    struct Cell: Decodable { var day: Int; var here: Bool; var today: Bool; var dots: [String]; var link: String }
    struct Month: Decodable { var name: String; var year: String; var weeks: [[Cell]] }
    struct Day: Decodable {
        var date: String
        var done: Int
        var total: Int
        var next: String?
        var nextAt: String?
        var habitsDone: Int
        var habitsTotal: Int
        var today: List
        var habits: List
        var coming: List
        var bills: List
        var money: Money
        var month: Month
    }

    static func load() -> Snapshot? {
        guard let f = AppGroup.folder?.appendingPathComponent("widgets.json"), let d = try? Data(contentsOf: f) else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: d)
    }
}

struct Entry: TimelineEntry {
    var date: Date
    /// nil: nothing written yet, or Lifora was not opened for a week
    var day: Snapshot.Day?
}

/// One entry for each day, from midnight on.
struct Days: TimelineProvider {
    private static let form: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()

    static func entries(_ s: Snapshot?, now: Date) -> [Entry] {
        let today = form.string(from: now)
        let days = (s?.days ?? []).filter { $0.date >= today }
        var out = days.compactMap { d in form.date(from: d.date).map { Entry(date: max($0, now), day: d) } }
        if out.first?.day?.date != today { out.insert(Entry(date: now, day: nil), at: 0) }
        if let last = days.last, let d = form.date(from: last.date), let end = Calendar.current.date(byAdding: .day, value: 1, to: d) { out.append(Entry(date: end, day: nil)) }
        return out
    }

    func placeholder(in context: Context) -> Entry { Entry(date: Date(), day: Snapshot.example) }
    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        let e = Days.entries(Snapshot.load(), now: Date())[0]
        completion(e.day == nil && context.isPreview ? placeholder(in: context) : e)
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        completion(Timeline(entries: Days.entries(Snapshot.load(), now: Date()), policy: .atEnd))
    }
}

extension Snapshot {
    /// For the list the person chooses a widget from, before there is anything to show.
    static let example: Day = {
        let rows = [
            Row(kind: "line", title: "Pay electricity bill", meta: "Today", amount: "\u{20B9}1,240"),
            Row(kind: "line", title: "Call the plumber", meta: "10:30 AM"),
            Row(kind: "line", title: "Buy vegetables", meta: "Today", done: true),
        ]
        let habits = [
            Row(kind: "habit", title: "Walk", meta: "6 day streak", done: true, color: "#5fcf97", week: [true, true, true, true, true, true, true]),
            Row(kind: "habit", title: "Read", meta: "2 day streak", color: "#6aa3f8", week: [true, false, true, false, true, true, false]),
        ]
        let events = [Row(kind: "head", title: "Today"), Row(kind: "event", title: "Call the plumber", meta: "10:30 AM", color: "#6aa3f8"), Row(kind: "event", title: "Dinner with Asha", meta: "8 PM", color: "#e8b350")]
        let bills = [Row(kind: "line", title: "Electricity", meta: "Today", amount: "\u{20B9}1,240", icon: "subscription"), Row(kind: "line", title: "Internet", meta: "Fri", amount: "\u{20B9}799", icon: "subscription")]
        let weeks = (0..<5).map { w in (0..<7).map { d -> Cell in let n = w * 7 + d; return Cell(day: n % 31 + 1, here: n < 31, today: n == 9, dots: n % 4 == 1 ? ["#6aa3f8"] : [], link: "tab=calendar") } }
        return Day(
            date: "", done: 1, total: 3, next: "Call the plumber", nextAt: "10:30 AM", habitsDone: 1, habitsTotal: 2,
            today: List(title: "Today", sub: "2 left", empty: "", rows: rows), habits: List(title: "Habits", sub: "1 of 2 done", empty: "", rows: habits),
            coming: List(title: "Coming up", sub: "2 today", empty: "", rows: events), bills: List(title: "Bills", sub: "\u{20B9}2,039 in 30 days", empty: "", rows: bills),
            money: Money(spent: "\u{20B9}18,400", income: "\u{20B9}45,000", left: "\u{20B9}26,600", over: false, budgetPct: 61, budgetText: "\u{20B9}420 a day left"),
            month: Month(name: "This month", year: "", weeks: weeks)
        )
    }()
}
