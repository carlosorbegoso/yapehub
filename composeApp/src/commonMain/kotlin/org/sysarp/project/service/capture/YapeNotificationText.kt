package org.sysarp.project.service.capture

object YapeNotificationText {
    private val amount = Regex("""S/\.?\s*\d""")
    private val outgoingPayment = Regex("""yapeaste|enviaste|pagaste|transferiste""", RegexOption.IGNORE_CASE)

    fun isIncomingPayment(title: String, body: String): Boolean {
        val text = "$title $body"
        return amount.containsMatchIn(text) && !outgoingPayment.containsMatchIn(text)
    }
}
