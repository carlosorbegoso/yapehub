package org.sysarp.project.service.capture

/**
 * Entry point for the Swift AppIntent that an iOS 27 Shortcuts "Notification" automation
 * runs when Yape posts a notification. Swift supplies a Keychain-backed [CaptureStorage].
 */
object IosCaptureBridge {

    fun install(storage: CaptureStorage) {
        if (YapeCapture.service != null) return
        SessionVault.storage = storage
        YapeCapture.service = YapeCaptureService(storage)
    }

    @Throws(Exception::class)
    suspend fun capture(app: String, title: String, body: String): String {
        val service = requireNotNull(YapeCapture.service) { "YapeHub capture not installed" }
        val capture = service.capture(app, title, body)
        service.retryPending()
        return when (capture.state) {
            CaptureState.SENT -> "Pago enviado a YapeHub"
            CaptureState.IGNORED -> "Notificación ignorada: ${capture.detail}"
            CaptureState.PENDING, CaptureState.FAILED -> "Guardado, se reintentará: ${capture.detail.orEmpty()}"
        }
    }

    @Throws(Exception::class)
    suspend fun retryPending(): Int = YapeCapture.service?.retryPending() ?: 0

    fun hasCaptured(): Boolean = YapeCapture.service?.captures?.value?.isNotEmpty() == true
}
