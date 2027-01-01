import Foundation

/// The folder the app and its widgets have in common.
///
/// The programs that put an app on an iPhone with a free Apple account (iLoader, Sideloadly, AltStore) give the group a name of their own, because every name can exist
/// only once at Apple. The new name is in the profile they put into the app, so it is read from there.
enum AppGroup {
    static let folder: URL? = names().lazy.compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }.first

    private static func names() -> [String] {
        // a widget lives in Lifora.app/PlugIns/LiforaWidgets.appex and may have no profile of its own
        let here = Bundle.main.bundleURL
        let places = [here, here.deletingLastPathComponent().deletingLastPathComponent()]
        let given = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String] ?? []
        return places.flatMap { groups(profile: $0.appendingPathComponent("embedded.mobileprovision")) } + given + [Bundle.main.object(forInfoDictionaryKey: "LiforaGroup") as? String ?? "group.com.lifora.app"]
    }

    /// A profile is a signed envelope around a property list.
    static func groups(profile: URL) -> [String] {
        guard let data = try? Data(contentsOf: profile), let from = data.range(of: Data("<?xml".utf8)), let to = data.range(of: Data("</plist>".utf8), in: from.lowerBound..<data.endIndex),
              let list = try? PropertyListSerialization.propertyList(from: data[from.lowerBound..<to.upperBound], format: nil) as? [String: Any],
              let allowed = list["Entitlements"] as? [String: Any] else { return [] }
        return allowed["com.apple.security.application-groups"] as? [String] ?? []
    }
}
