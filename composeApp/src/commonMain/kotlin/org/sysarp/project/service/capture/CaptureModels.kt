package org.sysarp.project.service.capture

import kotlinx.serialization.Serializable

@Serializable
enum class CaptureState { PENDING, SENT, FAILED, IGNORED }

@Serializable
data class CapturedNotification(
    val id: String,
    val app: String,
    val title: String,
    val body: String,
    val receivedAt: Long,
    val state: CaptureState,
    val detail: String? = null,
    val attempts: Int = 0,
)

@Serializable
data class PersistedSession(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAt: Long,
    val adminId: Int?,
)

/**
 * Key-value storage the platform provides for capture data. On iOS it is backed by the
 * Keychain (secrets) and is readable while the device is locked after the first unlock.
 */
interface CaptureStorage {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun delete(key: String)
}
