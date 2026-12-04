package org.sysarp.project.service.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.sysarp.project.service.http.AuthApiClient
import org.sysarp.project.service.http.NotificationApiClient
import org.sysarp.project.utils.EncryptionUtils
import org.sysarp.project.utils.getCurrentTimeMillis
import kotlin.random.Random

class YapeCaptureService(
    private val storage: CaptureStorage,
    private val notificationApi: NotificationApiClient = NotificationApiClient(),
    private val authApi: AuthApiClient = AuthApiClient(),
    private val now: () -> Long = ::getCurrentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _captures = MutableStateFlow(loadCaptures())
    val captures: StateFlow<List<CapturedNotification>> = _captures.asStateFlow()

    val deviceFingerprint: String by lazy {
        storage.read(FINGERPRINT_KEY) ?: randomHex(32).also { storage.write(FINGERPRINT_KEY, it) }
    }

    suspend fun capture(app: String, title: String, body: String): CapturedNotification = mutex.withLock {
        val receivedAt = now()
        val duplicate = _captures.value.firstOrNull {
            it.title == title && it.body == body && receivedAt - it.receivedAt < DUPLICATE_WINDOW_MS
        }
        if (duplicate != null) return@withLock duplicate

        val isPayment = YapeNotificationText.isIncomingPayment(title, body)
        val capture = CapturedNotification(
            id = randomHex(16),
            app = app.ifBlank { "Yape" },
            title = title,
            body = body,
            receivedAt = receivedAt,
            state = if (isPayment) CaptureState.PENDING else CaptureState.IGNORED,
            detail = if (isPayment) null else "No es un pago recibido",
        )
        upsert(capture)
        if (isPayment) send(capture) else capture
    }

    suspend fun retryPending(force: Boolean = false): Int = mutex.withLock {
        val retryable = _captures.value.filter {
            (it.state == CaptureState.PENDING || it.state == CaptureState.FAILED ||
                (force && it.state == CaptureState.IGNORED && YapeNotificationText.isIncomingPayment(it.title, it.body))) &&
                (force || it.attempts < MAX_ATTEMPTS) &&
                now() - it.receivedAt < RETRY_WINDOW_MS
        }
        retryable.count { send(it).state == CaptureState.SENT }
    }

    fun clearHistory() {
        _captures.value = emptyList()
        storage.delete(CAPTURES_KEY)
    }

    private suspend fun send(capture: CapturedNotification): CapturedNotification {
        val session = validSession()
        val adminId = session?.adminId
        var result = when {
            session == null -> fail(capture, "Inicia sesión como administrador en YapeHub")
            adminId == null -> fail(capture, "La sesión guardada no es de administrador")
            else -> post(capture, adminId, session.accessToken)
        }
        if (adminId != null && result.detail?.contains("401") == true) {
            refreshSession(SessionVault.load())?.let { result = post(capture, adminId, it.accessToken) }
        }
        upsert(result)
        return result
    }

    private suspend fun post(capture: CapturedNotification, adminId: Int, accessToken: String): CapturedNotification {
        // The backend rejects notifications older than 30 minutes; a late retry is still a real payment.
        val sentAt = if (now() - capture.receivedAt > RESTAMP_AFTER_MS) now() else capture.receivedAt
        val payload = buildJsonObject {
            put("packageName", "ios.${capture.app.lowercase()}")
            put("title", capture.title)
            put("text", capture.body)
            put("bigText", "")
            put("fullText", capture.body)
            put("timestamp", sentAt)
            put("notificationId", capture.id)
        }.toString()
        val encrypted = EncryptionUtils.encryptWithKey(payload, deviceFingerprint)
        val response = notificationApi.sendYapeNotification(
            adminId = adminId,
            encryptedNotification = encrypted,
            deviceFingerprint = deviceFingerprint,
            timestamp = sentAt,
            accessToken = accessToken,
        )
        val attempted = capture.copy(attempts = capture.attempts + 1)
        return response.fold(
            onSuccess = { attempted.copy(state = CaptureState.SENT, detail = it.message) },
            onFailure = {
                val message = it.message.orEmpty()
                if (message.contains("duplicate", ignoreCase = true)) {
                    attempted.copy(state = CaptureState.SENT, detail = "Ya estaba registrado")
                } else {
                    attempted.copy(state = CaptureState.FAILED, detail = message.ifBlank { "Error de red" })
                }
            },
        )
    }

    private suspend fun validSession(): PersistedSession? {
        val session = SessionVault.load() ?: return null
        if (now() < session.expiresAt - TOKEN_REFRESH_MARGIN_MS) return session
        return refreshSession(session)
    }

    private suspend fun refreshSession(session: PersistedSession?): PersistedSession? {
        val refreshToken = session?.refreshToken ?: return null
        val refreshed = authApi.refreshToken(refreshToken).getOrNull()?.data ?: return null
        SessionVault.saveTokens(refreshed.accessToken, refreshed.refreshToken ?: refreshToken, refreshed.expiresIn)
        return SessionVault.load()
    }

    private fun fail(capture: CapturedNotification, reason: String) =
        capture.copy(state = CaptureState.FAILED, detail = reason)

    private fun upsert(capture: CapturedNotification) {
        val updated = (listOf(capture) + _captures.value.filterNot { it.id == capture.id })
            .sortedByDescending { it.receivedAt }
            .take(MAX_HISTORY)
        _captures.value = updated
        storage.write(CAPTURES_KEY, json.encodeToString(ListSerializer(CapturedNotification.serializer()), updated))
    }

    private fun loadCaptures(): List<CapturedNotification> = storage.read(CAPTURES_KEY)?.let {
        runCatching { json.decodeFromString(ListSerializer(CapturedNotification.serializer()), it) }.getOrNull()
    } ?: emptyList()

    private fun randomHex(length: Int): String =
        (1..length).map { HEX[Random.nextInt(HEX.length)] }.joinToString("")

    private companion object {
        const val CAPTURES_KEY = "yapehub.capture.history"
        const val FINGERPRINT_KEY = "yapehub.capture.fingerprint"
        const val HEX = "0123456789abcdef"
        const val MAX_HISTORY = 100
        const val MAX_ATTEMPTS = 5
        const val DUPLICATE_WINDOW_MS = 2 * 60 * 1000L
        const val RETRY_WINDOW_MS = 24 * 60 * 60 * 1000L
        const val RESTAMP_AFTER_MS = 20 * 60 * 1000L
        const val TOKEN_REFRESH_MARGIN_MS = 60 * 1000L
    }
}

object YapeCapture {
    var service: YapeCaptureService? = null
}
