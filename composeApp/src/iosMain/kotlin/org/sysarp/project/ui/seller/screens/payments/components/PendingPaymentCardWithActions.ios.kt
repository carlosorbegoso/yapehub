package org.sysarp.project.ui.seller.screens.payments.components

import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale

actual fun formatTimestamp(timestamp: String): String {
    val parser = NSDateFormatter().apply {
        dateFormat = "yyyy-MM-dd'T'HH:mm:ss.SSSSSS"
        locale = NSLocale.currentLocale
    }
    val date = parser.dateFromString(timestamp) ?: return timestamp
    val formatter = NSDateFormatter().apply {
        dateFormat = "dd/MM/yyyy HH:mm"
        locale = NSLocale.currentLocale
    }
    return formatter.stringFromDate(date)
}
