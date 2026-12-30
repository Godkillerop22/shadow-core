package ai.shadowcore.core.automation

/**
 * Classifies automation actions by risk. Anything that could send a message,
 * move money or destroy content requires an explicit on-screen confirmation
 * before it runs. Matching is generic: it looks only at visible labels
 * (English and common Hindi), never at any particular app's identity.
 */
object ActionPolicy {

    enum class Category { SAFE, SEND, PAY, DELETE }

    private val sendWords = listOf(
        "send", "submit", "post", "share", "reply", "forward",
        "भेजें", "भेज", "जमा करें", "पोस्ट करें", "शेयर करें",
    )
    private val payWords = listOf(
        "pay", "payment", "checkout", "place order", "buy now", "purchase",
        "confirm order", "भुगतान", "ऑर्डर करें", "खरीदें",
    )
    private val deleteWords = listOf(
        "delete", "remove", "erase", "discard", "clear", "uninstall",
        "हटाएं", "मिटाएं", "साफ़ करें", "डिलीट",
    )

    fun classify(label: String): Category {
        val normalized = label.trim().lowercase()
        return when {
            deleteWords.any { normalized.contains(it) } -> Category.DELETE
            payWords.any { normalized.contains(it) } -> Category.PAY
            sendWords.any { normalized.contains(it) } -> Category.SEND
            else -> Category.SAFE
        }
    }

    fun requiresConfirmation(category: Category): Boolean = category != Category.SAFE

    fun describe(category: Category): String = when (category) {
        Category.SEND -> "This action may SEND a message or content"
        Category.PAY -> "This action may PAY money or place an order"
        Category.DELETE -> "This action may DELETE content"
        Category.SAFE -> "Safe action"
    }
}
