package ai.ritav.agiagent.accessibility

/**
 * Pure command and safety policy shared by the Android Accessibility adapter and JVM tests.
 * It deliberately accepts only short, explicit user commands; no arbitrary scripts or coordinates.
 */
sealed class AndroidAccessibilityCommand {
    data object Inspect : AndroidAccessibilityCommand()
    data object ConfirmPending : AndroidAccessibilityCommand()
    data class Click(val target: String) : AndroidAccessibilityCommand()
    data class TypeText(val value: String, val target: String) : AndroidAccessibilityCommand()
    data class Scroll(val forward: Boolean) : AndroidAccessibilityCommand()
}

object AndroidAccessibilityPolicy {
    private val sensitiveHints = Regex(
        "password|passcode|pin|otp|one.?time.?code|verification.?code|cvv|cvc|credit.?card|card.?number|bank.?account|account.?number|routing.?number|iban|upi|wallet|api.?key|secret|token|social.?security|file|attachment|upload",
        RegexOption.IGNORE_CASE
    )
    private val highImpactHints = Regex(
        "send|submit|delete|remove|pay|payment|purchase|buy|transfer|withdraw|install|uninstall|grant|allow|revoke|subscribe|confirm|authorize|publish|post|share|sign.?out|log.?out|checkout|place.?order|add.?to.?cart|sign.?in|log.?in|accept|agree|સેન્ડ|મોકલ|ડિલીટ|કાઢી|ખરીદ|ચૂકવ|ટ્રાન્સફર|મંજૂર",
        RegexOption.IGNORE_CASE
    )

    fun parseCommand(raw: String): AndroidAccessibilityCommand? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > 2_500) return null
        val lower = text.lowercase()

        if (lower in setOf(
                "inspect current screen",
                "read current screen",
                "what is on my screen",
                "what's on my screen",
                "summarize current screen",
                "inspect my screen",
                "સ્ક્રીન વાંચ",
                "હાલની સ્ક્રીન વાંચ",
                "સ્ક્રીન પર શું છે",
                "હાલની સ્ક્રીન શું છે",
                "screen par shu chhe",
                "aa screen shu chhe",
                "hal ni screen su chhe"
            )
        ) return AndroidAccessibilityCommand.Inspect

        if (lower in setOf(
                "confirm screen action",
                "confirm android action",
                "approve pending screen action",
                "હા, screen action confirm",
                "સ્ક્રીન action મંજૂર"
            )
        ) return AndroidAccessibilityCommand.ConfirmPending

        Regex("""^(?:દબાવો|ટચ કરો)\s+(.+)$""")
            .matchEntire(text)?.groupValues?.getOrNull(1)?.let { rawTarget ->
                val target = cleanTarget(rawTarget)
                if (target.isNotBlank()) return AndroidAccessibilityCommand.Click(target)
            }

        Regex("""(?i)^(?:please\s+)?(?:tap|click|press)\s+(.+)$""")
            .matchEntire(text)?.groupValues?.getOrNull(1)?.let { rawTarget ->
                val target = cleanTarget(rawTarget)
                if (target.isNotBlank()) return AndroidAccessibilityCommand.Click(target)
            }

        Regex("""(?i)^(?:type|enter|fill)\s+["“](.{1,1000})["”]\s+(?:into|in)\s+["“](.{1,180})["”]$""")
            .matchEntire(text)?.let { match ->
                val value = match.groupValues[1]
                val target = cleanTarget(match.groupValues[2])
                if (value.isNotBlank() && target.isNotBlank()) {
                    return AndroidAccessibilityCommand.TypeText(value, target)
                }
            }

        if (lower == "નીચે સ્ક્રોલ કરો") return AndroidAccessibilityCommand.Scroll(forward = true)
        if (lower == "ઉપર સ્ક્રોલ કરો") return AndroidAccessibilityCommand.Scroll(forward = false)

        Regex("""(?i)^scroll\s+(up|down)$""").matchEntire(text)?.let { match ->
            return AndroidAccessibilityCommand.Scroll(match.groupValues[1].equals("down", ignoreCase = true))
        }

        return null
    }

    private fun cleanTarget(value: String): String =
        value.trim().removeSurrounding("\"").removeSurrounding("'").take(180)

    fun isSensitiveNode(isPassword: Boolean, isEditable: Boolean, hints: String): Boolean =
        isPassword || (isEditable && sensitiveHints.containsMatchIn(hints))

    fun requiresExplicitConfirmation(label: String, resourceId: String): Boolean =
        highImpactHints.containsMatchIn("$label $resourceId")

    fun mayAutoExecute(
        appOptIn: Boolean,
        osServiceEnabled: Boolean,
        packageAllowed: Boolean,
        safeActionsAutoApproved: Boolean,
        highImpact: Boolean
    ): Boolean =
        appOptIn && osServiceEnabled && packageAllowed && safeActionsAutoApproved && !highImpact

    fun isBlockedSystemPackage(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return lower == "com.android.settings" ||
            lower.contains("settings") ||
            lower.contains("permissioncontroller") ||
            lower.contains("packageinstaller") ||
            lower.contains("systemui") ||
            lower.contains("setupwizard") ||
            lower.contains("devicepolicy")
    }

    fun isValidAllowedPackage(packageName: String): Boolean =
        packageName.length in 3..180 &&
            packageName.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) &&
            !isBlockedSystemPackage(packageName)
}
