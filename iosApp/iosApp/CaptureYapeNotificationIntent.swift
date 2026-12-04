import AppIntents
import ComposeApp

struct CaptureYapeNotificationIntent: AppIntent {
    static let title: LocalizedStringResource = "Capturar notificación de Yape"
    static let description = IntentDescription(
        "Envía a YapeHub un pago recibido en Yape. Úsala en una automatización de Atajos de tipo Notificación."
    )
    static let openAppWhenRun = false
    static let authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed

    @Parameter(title: "Notificación", inputConnectionBehavior: .connectToPreviousIntentResult)
    var notification: String?

    @Parameter(title: "Título")
    var notificationTitle: String?

    @Parameter(title: "Cuerpo")
    var body: String?

    @Parameter(title: "App", default: "Yape")
    var app: String

    static var parameterSummary: some ParameterSummary {
        Summary("Capturar \(\.$notification)") {
            \.$notificationTitle
            \.$body
            \.$app
        }
    }

    private static let unresolvedPlaceholders: Set<String> = [
        "", "notification", "notificación", "body", "cuerpo", "title", "título", "shortcut input",
    ]

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> {
        CaptureSetup.install()
        IntentInvocationLog.append(notification: notification, title: notificationTitle, body: body, app: app)
        let title = resolved(notificationTitle)
        let text = [resolved(body), resolved(notification)]
            .filter { !$0.isEmpty }
            .joined(separator: ". ")
        guard !(title.isEmpty && text.isEmpty) else {
            return .result(value: "YapeHub no recibió el texto de la notificación: en Atajos elige la variable Notificación (con el ícono de campana), no texto escrito.")
        }
        let result = try await IosCaptureBridge.shared.capture(app: app, title: title, body: text)
        return .result(value: result)
    }

    private func resolved(_ value: String?) -> String {
        let text = (value ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return Self.unresolvedPlaceholders.contains(text.lowercased()) ? "" : text
    }
}

struct YapeHubShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: CaptureYapeNotificationIntent(),
            phrases: ["Capturar Yape en \(.applicationName)"],
            shortTitle: "Capturar Yape",
            systemImageName: "bell.badge"
        )
    }
}

/// Raw inputs of the last Shortcuts runs, kept so support can see what iOS actually passed.
enum IntentInvocationLog {
    private static let maxEntries = 30

    static func append(notification: String?, title: String?, body: String?, app: String) {
        let url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("yapehub.intent.log.json")
        var entries = (try? JSONSerialization.jsonObject(with: Data(contentsOf: url))) as? [[String: String]] ?? []
        entries.insert([
            "at": ISO8601DateFormatter().string(from: Date()),
            "notification": notification ?? "<nil>",
            "title": title ?? "<nil>",
            "body": body ?? "<nil>",
            "app": app,
        ], at: 0)
        if let data = try? JSONSerialization.data(withJSONObject: Array(entries.prefix(maxEntries))) {
            try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        }
    }
}
