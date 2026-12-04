package org.sysarp.project.service

import org.sysarp.project.service.capture.IosCaptureBridge

/**
 * On iOS there is no notification listener: capture works through a Shortcuts
 * automation, so it counts as enabled once the automation has delivered a notification.
 */
actual object PermissionChecker {

    actual fun isNotificationServiceEnabled(): Boolean = IosCaptureBridge.hasCaptured()

    actual fun isAccessibilityServiceEnabled(): Boolean = IosCaptureBridge.hasCaptured()
}
