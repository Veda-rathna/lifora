import Foundation
import LiforaKit
import Security
import WidgetKit

/// What the Kotlin side asks Swift for (ios/kit).
final class Parts: LiforaParts {
    /// The key of Google's sign-in: only on this iPhone, never in a backup of another one, and readable once the phone was unlocked after a start.
    private let entry: [CFString: Any] = [kSecClass: kSecClassGenericPassword, kSecAttrService: "com.lifora.app.google", kSecAttrAccount: "refresh"]

    func saveKey(key: String?) {
        SecItemDelete(entry as CFDictionary)
        guard let key else { return }
        var new = entry
        new[kSecValueData] = Data(key.utf8)
        new[kSecAttrAccessible] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(new as CFDictionary, nil)
    }

    func readKey() -> String? {
        var ask = entry
        ask[kSecReturnData] = true
        var found: CFTypeRef?
        guard SecItemCopyMatching(ask as CFDictionary, &found) == errSecSuccess, let data = found as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func widgetsFolder() -> String? { AppGroup.folder?.path }

    func reloadWidgets() { WidgetCenter.shared.reloadAllTimelines() }

    func focusTimer(title: String?, detail: String?, start: Int64, end: Int64, countsUp: Bool, paused: String?, part: Double, colors: [String]) {
        guard #available(iOS 16.2, *) else { return }
        func date(_ ms: Int64) -> Date { Date(timeIntervalSince1970: Double(ms) / 1000) }
        FocusShow.show(title.map { FocusAttributes.ContentState(title: $0, detail: detail, start: date(start), end: date(end), countsUp: countsUp, paused: paused, part: part, colors: colors) })
    }
}
