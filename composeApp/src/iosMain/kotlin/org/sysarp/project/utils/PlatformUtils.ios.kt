package org.sysarp.project.utils

import kotlin.time.Clock

/**
 * Implementación iOS para utilidades de plataforma
 */

actual fun getCurrentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

actual annotation class Volatile

actual fun <T> synchronized(lock: Any, block: () -> T): T {
    return block()
}


