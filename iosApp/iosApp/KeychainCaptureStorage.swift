import Foundation
import Security
import ComposeApp

final class KeychainCaptureStorage: CaptureStorage {
    private let service = "org.sysarp.yapehub.capture"

    // Capture history is not secret and must be readable from Xcode/devicectl for support;
    // tokens stay in the Keychain.
    private let fileBackedKeys: Set<String> = ["yapehub.capture.history"]

    func read(key: String) -> String? {
        if fileBackedKeys.contains(key), let text = try? String(contentsOf: fileURL(key), encoding: .utf8) {
            return text
        }
        let stored = readKeychain(key: key)
        if fileBackedKeys.contains(key), let stored {
            write(key: key, value: stored)
        }
        return stored
    }

    func write(key: String, value: String) {
        if fileBackedKeys.contains(key) {
            try? Data(value.utf8).write(to: fileURL(key), options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            return
        }
        writeKeychain(key: key, value: value)
    }

    func delete(key: String) {
        if fileBackedKeys.contains(key) {
            try? FileManager.default.removeItem(at: fileURL(key))
        }
        SecItemDelete(baseQuery(key) as CFDictionary)
    }

    private func fileURL(_ key: String) -> URL {
        let directory = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        return directory.appendingPathComponent("\(key).json")
    }

    private func readKeychain(key: String) -> String? {
        var query = baseQuery(key)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func writeKeychain(key: String, value: String) {
        let data = Data(value.utf8)
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            // Shortcuts automations run while the iPhone is locked.
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ]
        let status = SecItemUpdate(baseQuery(key) as CFDictionary, attributes as CFDictionary)
        if status == errSecItemNotFound {
            SecItemAdd(baseQuery(key).merging(attributes) { $1 } as CFDictionary, nil)
        }
    }

    private func baseQuery(_ key: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
        ]
    }
}

enum CaptureSetup {
    @MainActor static func install() {
        IosCaptureBridge.shared.install(storage: KeychainCaptureStorage())
    }
}
