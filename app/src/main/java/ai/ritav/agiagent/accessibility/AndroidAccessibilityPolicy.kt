package ai.ritav.agiagent.accessibility

import java.util.Locale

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
        """\b(password|passcode|pin|otp|one\s*time\s*code|verification\s*code|cvv|cvc|credit\s*card|card\s*number|bank\s*(transfer\s*)?account|account\s*number|routing\s*number|iban|upi|wallet|api\s*key|secret|token|social\s*security|file|attachment|upload)\b""",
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
                if (!target.isNullOrBlank()) return AndroidAccessibilityCommand.Click(target)
            }

        Regex("""(?i)^(?:please\s+)?(?:tap|click|press)\s+(.+)$""")
            .matchEntire(text)?.groupValues?.getOrNull(1)?.let { rawTarget ->
                val target = cleanTarget(rawTarget)
                if (!target.isNullOrBlank()) return AndroidAccessibilityCommand.Click(target)
            }

        Regex("""(?i)^(?:type|enter|fill)\s+["“](.{1,1000})["”]\s+(?:into|in)\s+["“](.{1,180})["”]$""")
            .matchEntire(text)?.let { match ->
                val value = match.groupValues[1]
                val target = cleanTarget(match.groupValues[2])
                if (value.isNotBlank() && !target.isNullOrBlank()) {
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

    private val multiActionTargetPattern = Regex(
        """(?i)\b(?:then|after\s+that|followed\s+by)\b|\band\s+(?:(?:then|next|afterwards)\s+)?(?:tap|click|press|submit|send|delete|remove|pay|purchase|buy|transfer|withdraw|install|uninstall|grant|allow|revoke|subscribe|confirm|authorize|publish|post|share|open|launch|scroll|type|enter|fill)\s+\S|[,;]\s*(?:tap|click|press|submit|send|delete|remove|pay|purchase|buy|transfer|withdraw|install|uninstall|grant|allow|revoke|subscribe|confirm|authorize|publish|post|share|open|launch|scroll|type|enter|fill)\s+\S|[;\r\n]"""
    )

    /**
     * Targets must describe one visible control, not a sequence of actions. This is a final
     * parser-side guard in addition to the exact, user-authored command grammar above.
     */
    private fun cleanTarget(value: String): String? {
        val target = value.trim().removeSurrounding("\"").removeSurrounding("'")
        if (target.isBlank() || multiActionTargetPattern.containsMatchIn(target)) return null
        return target.take(180)
    }

    /**
     * Treat sensitive names as protected even when they belong to a button or static label.
     * Normalize separators first so "file_picker" is caught but "profile_tab" is not.
     */
    fun isSensitiveNode(isPassword: Boolean, hints: String): Boolean {
        if (isPassword) return true
        val normalized = hints
            .replace(Regex("([a-z0-9])([A-Z])"), "\$1 \$2")
            .replace(Regex("[^A-Za-z0-9]+"), " ")
            .lowercase(Locale.ROOT)
            .trim()
        return sensitiveHints.containsMatchIn(normalized)
    }

    fun requiresExplicitConfirmation(label: String, resourceId: String): Boolean =
        highImpactHints.containsMatchIn("$label $resourceId")


    /**
     * A screen snapshot may only be consumed by the same LOCAL-ONLY project that requested it.
     * Observations are process-only and expire quickly; they are never shared across projects.
     */
    fun mayUseObservation(
        appOptIn: Boolean,
        sourceProjectId: String,
        targetProjectId: String,
        targetProjectIsLocalOnly: Boolean,
        capturedAtMs: Long,
        nowMs: Long,
        maxAgeMs: Long = 90_000L
    ): Boolean =
        appOptIn &&
            targetProjectIsLocalOnly &&
            sourceProjectId.isNotBlank() &&
            sourceProjectId == targetProjectId &&
            capturedAtMs > 0L &&
            nowMs >= capturedAtMs &&
            maxAgeMs >= 0L &&
            nowMs - capturedAtMs <= maxAgeMs

    /**
     * Screen commands are executed locally but their targets and typed values must not be
     * copied into durable chat history, RAG memories, audits, or remote prompt context.
     */
    fun redactedPromptSummary(command: AndroidAccessibilityCommand): String = when (command) {
        is AndroidAccessibilityCommand.Inspect ->
            "[User requested an Android screen inspection. The screen context is transient and local-only.]"
        is AndroidAccessibilityCommand.ConfirmPending ->
            "[User requested confirmation of a pending Android screen action.]"
        is AndroidAccessibilityCommand.Click ->
            "[User requested an Android screen tap. The target label is kept out of chat history.]"
        is AndroidAccessibilityCommand.TypeText ->
            "[User requested Android screen text entry. The target and typed value are kept out of chat history.]"
        is AndroidAccessibilityCommand.Scroll ->
            "[User requested an Android screen scroll action.]"
    }

    /**
     * Queued commands are invalidated whenever the owner's selected app scope changes.
     * A command must never survive a permission-scope edit and then execute in a newly allowed app.
     */
    fun shouldInvalidateQueuedCommand(
        appOptIn: Boolean,
        previousAllowedPackages: Set<String>,
        currentAllowedPackages: Set<String>
    ): Boolean =
        !appOptIn || previousAllowedPackages != currentAllowedPackages

    fun shouldInvalidatePendingAction(
        appOptIn: Boolean,
        pendingPackageName: String?,
        currentAllowedPackages: Set<String>
    ): Boolean =
        !appOptIn || (pendingPackageName != null && pendingPackageName !in currentAllowedPackages)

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
