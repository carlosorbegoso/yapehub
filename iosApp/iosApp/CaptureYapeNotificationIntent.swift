import AppIntents
import ComposeApp

struct CaptureYapeNotificationIntent: AppIntent {
    static let title: LocalizedStringResource = "Capturar notificación de Yape"
    static let description = IntentDescription(
        "Envía a YapeHub un pago recibido en Yape. Úsala en una automatización de Atajos de tipo Notificación."
    )
    static let openAppWhenRun = false
    static let authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed

    @Parameter(title: "Título")
    var notificationTitle: String?

    @Parameter(title: "Cuerpo")
    var body: String?

    @Parameter(title: "App", default: "Yape")
    var app: String

    static var parameterSummary: some ParameterSummary {
        Summary("Capturar \(\.$notificationTitle) \(\.$body)") {
            \.$app
        }
    }

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> {
        CaptureSetup.install()
        let result = try await IosCaptureBridge.shared.capture(
            app: app,
            title: notificationTitle ?? "",
            body: body ?? ""
        )
        return .result(value: result)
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
