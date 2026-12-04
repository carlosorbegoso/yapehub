package org.sysarp.project.service.capture

import kotlinx.serialization.json.Json
import org.sysarp.project.utils.getCurrentTimeMillis

/**
 * Keeps the admin session outside the in-memory TokenManager so a background launch
 * (an iOS Shortcuts automation) can send captured payments without the UI running.
 */
object SessionVault {
    private const val SESSION_KEY = "yapehub.capture.session"
    private val json = Json { ignoreUnknownKeys = true }

    var storage: CaptureStorage? = null

    fun load(): PersistedSession? = storage?.read(SESSION_KEY)?.let {
        runCatching { json.decodeFromString(PersistedSession.serializer(), it) }.getOrNull()
    }

    fun saveTokens(accessToken: String, refreshToken: String?, expiresInSeconds: Int) {
        val current = load()
        save(
            PersistedSession(
                accessToken = accessToken,
                refreshToken = refreshToken ?: current?.refreshToken,
                expiresAt = getCurrentTimeMillis() + expiresInSeconds * 1000L,
                adminId = current?.adminId,
            )
        )
    }

    fun rememberAdmin(adminId: Int?) {
        val current = load() ?: return
        save(current.copy(adminId = adminId))
    }

    fun clear() {
        storage?.delete(SESSION_KEY)
    }

    private fun save(session: PersistedSession) {
        storage?.write(SESSION_KEY, json.encodeToString(PersistedSession.serializer(), session))
    }
}
