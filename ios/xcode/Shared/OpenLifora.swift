import AppIntents
import Foundation

/// What links into this app begin with; the test version has its own.
enum Links {
    static let start = (Bundle.main.object(forInfoDictionaryKey: "LiforaScheme") as? String ?? "lifora") + "://open?"
}

/// What a button of the Control Center opens; the app sets it at its start.
enum OpenPage {
    @MainActor static var run: (@MainActor (_ url: String) -> Void)?
}

/// Opens Lifora on a page or a form. A control takes no links of an app's own ("lifora://"), only this: the iPhone opens Lifora and runs it there,
/// for which it has to be part of the app as well as of the widgets.
@available(iOS 18.0, *)
struct OpenLiforaIntent: AppIntent {
    static var title: LocalizedStringResource = "Open Lifora"
    static var isDiscoverable = false
    static var openAppWhenRun = true

    /// As in the links of the widgets: "action=expense".
    @Parameter(title: "Page") var link: String

    init() { link = "tab=home" }
    init(_ link: String) { self.link = link }

    @MainActor func perform() async throws -> some IntentResult {
        OpenPage.run?(Links.start + link)
        return .result()
    }
}
