import LiforaKit
import SwiftUI
import UIKit

/// The app itself is Kotlin (LiforaKit, made from shared/, phone/ and ios/). Swift starts it and gives it what only Swift can reach.
@main
struct LiforaApp: App {
    @UIApplicationDelegateAdaptor(Start.self) private var start

    var body: some Scene {
        WindowGroup {
            Page(phone: start.phone)
                .ignoresSafeArea()
                .onOpenURL { start.phone.open(url: $0.absoluteString) }
        }
    }
}

final class Start: NSObject, UIApplicationDelegate {
    /// Made before the app has finished starting: only then does it hear of the notification that was tapped to open it.
    private(set) lazy var phone = LiforaPhone(parts: Parts())

    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        _ = phone
        OpenPage.run = { [phone = self.phone] url in phone.open(url: url) }
        FocusPress.run = { @MainActor [phone = self.phone] end in
            guard #available(iOS 16.2, *) else { return }
            await FocusShow.press { await withCheckedContinuation { c in phone.focusButton(end: end) { c.resume() } } }
        }
        return true
    }
}

private struct Page: UIViewControllerRepresentable {
    let phone: LiforaPhone
    func makeUIViewController(context: Context) -> UIViewController { phone.page() }
    func updateUIViewController(_ page: UIViewController, context: Context) {}
}
