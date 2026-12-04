package org.sysarp.project.service.capture

object YapeNotificationText {
    private val amount = Regex("""S/\.?\s*\d""")
    private val incomingPayment = Regex("""te\s+(envi[óo]|yape[óo])|te\s+yapearon|recibiste""", RegexOption.IGNORE_CASE)

    fun isIncomingPayment(title: String, body: String): Boolean {
        val text = "$title $body"
        return amount.containsMatchIn(text) && incomingPayment.containsMatchIn(text)
    }
}
