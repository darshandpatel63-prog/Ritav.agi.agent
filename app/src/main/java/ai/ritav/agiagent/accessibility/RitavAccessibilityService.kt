package ai.ritav.agiagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import ai.ritav.agiagent.data.PreferencesRepository
import ai.ritav.agiagent.data.UserSettingsState
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class AndroidAccessibilityStatus(
    val serviceConnected: Boolean = false,
    val appOptIn: Boolean = false,
    val allowedPackageCount: Int = 0,
    val activeAllowedPackage: String? = null,
    val accessibilityButtonAvailable: Boolean = false
)

data class AndroidAccessibilityResult(
    val success: Boolean,
    val message: String,
    val confirmationRequired: Boolean = false
)

/** Process-only screen snapshot; never serialized into workspace or chat history. */
data class AndroidAccessibilityObservation(
    val projectId: String,
    val text: String,
    val capturedAtMs: Long = System.currentTimeMillis()
)

/**
 * Process-local bridge. Screen text and pending actions are never persisted here or in Room.
 * Calls into AccessibilityService are marshalled to the main thread.
 */
object AndroidAccessibilityBridge {
    private val _status = MutableStateFlow(AndroidAccessibilityStatus())
    val status = _status.asStateFlow()
    private val _screenObservation = MutableStateFlow<AndroidAccessibilityObservation?>(null)
    val screenObservation = _screenObservation.asStateFlow()

    internal fun publishScreenObservation(projectId: String, text: String) {
        if (projectId.isBlank()) return
        _screenObservation.value = AndroidAccessibilityObservation(
            projectId = projectId,
            text = text.take(5_800)
        )
    }

    fun clearScreenObservation() {
        _screenObservation.value = null
    }

    suspend fun queueCommand(
        command: AndroidAccessibilityCommand,
        projectId: String
    ): AndroidAccessibilityResult = withContext(Dispatchers.Main.immediate) {
        val current = service
            ?: return@withContext AndroidAccessibilityResult(
                false,
                "Ritav Accessibility Service is not connected. Enable it in Android Accessibility Settings."
            )
        current.queueCommand(command, projectId)
    }

    @Volatile
    private var service: RitavAccessibilityService? = null

    internal fun attach(instance: RitavAccessibilityService) {
        service = instance
        _status.value = AndroidAccessibilityStatus(serviceConnected = true)
    }

    internal fun detach(instance: RitavAccessibilityService) {
        if (service === instance) {
            service = null
            _status.value = AndroidAccessibilityStatus()
        }
    }

    internal fun updateStatus(status: AndroidAccessibilityStatus) {
        _status.value = status
    }

    fun isEnabledBySystem(context: Context): Boolean {
        val expected = ComponentName(context, RitavAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }


}

/**
 * This service does not continuously read screen text. It receives only scoped window/focus events;
 * commands are queued in Ritav and executed only after the user activates the Android Accessibility
 * button while an explicitly allowed app is in the foreground.
 */
class RitavAccessibilityService : AccessibilityService() {
    private data class QueuedCommand(
        val command: AndroidAccessibilityCommand,
        val projectId: String,
        val expiresAtMs: Long
    )

    private var serviceScope: CoroutineScope? = null
    private var settings = UserSettingsState()
    private var queuedCommand: QueuedCommand? = null
    private var pendingAction: PendingAction? = null
    private var buttonController: AccessibilityButtonController? = null
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null
    private var accessibilityButtonAvailable = false

    private data class PendingAction(
        val command: AndroidAccessibilityCommand,
        val packageName: String,
        val projectId: String,
        val expiresAtMs: Long,
        val targetViewId: String?,
        val targetClassName: String?
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        AndroidAccessibilityBridge.attach(this)
        registerAccessibilityButton()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope?.cancel()
        serviceScope = scope
        scope.launch {
            PreferencesRepository(applicationContext).settingsFlow.collect { newSettings ->
                val previousSettings = settings
                if (AndroidAccessibilityPolicy.shouldInvalidateQueuedCommand(
                        appOptIn = newSettings.androidAccessibilityOptIn,
                        previousAllowedPackages = previousSettings.androidAccessibilityAllowedPackages,
                        currentAllowedPackages = newSettings.androidAccessibilityAllowedPackages
                    )
                ) {
                    queuedCommand = null
                }
                if (AndroidAccessibilityPolicy.shouldInvalidatePendingAction(
                        appOptIn = newSettings.androidAccessibilityOptIn,
                        pendingPackageName = pendingAction?.packageName,
                        currentAllowedPackages = newSettings.androidAccessibilityAllowedPackages
                    )
                ) {
                    pendingAction = null
                }
                if (!newSettings.androidAccessibilityOptIn) {
                    AndroidAccessibilityBridge.clearScreenObservation()
                }
                settings = newSettings
                updatePackageScope(newSettings)
                if (buttonCallback == null) {
                    registerAccessibilityButton()
                }
                publishStatus()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString()
        // The user may return to Ritav to review/confirm a pending action. Keep that
        // approval only while the foreground is either the same allowed app or Ritav itself.
        if (pendingAction != null &&
            packageName != pendingAction?.packageName &&
            packageName != this.packageName
        ) {
            pendingAction = null
        }
        val activeAllowed = packageName?.takeIf {
            settings.androidAccessibilityOptIn &&
                it in settings.androidAccessibilityAllowedPackages &&
                AndroidAccessibilityPolicy.isValidAllowedPackage(it)
        }
        AndroidAccessibilityBridge.updateStatus(
            AndroidAccessibilityStatus(
                serviceConnected = true,
                appOptIn = settings.androidAccessibilityOptIn,
                allowedPackageCount = settings.androidAccessibilityAllowedPackages.size,
                activeAllowedPackage = activeAllowed,
                accessibilityButtonAvailable = accessibilityButtonAvailable
            )
        )
    }

    override fun onInterrupt() {
        queuedCommand = null
        pendingAction = null
        publishStatus()
    }

    private fun registerAccessibilityButton() {
        val controller = accessibilityButtonController
        buttonController = controller
        accessibilityButtonAvailable = controller?.isAccessibilityButtonAvailable == true
        if (controller == null) {
            publishStatus()
            return
        }
        buttonCallback?.let(controller::unregisterAccessibilityButtonCallback)
        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                handleAccessibilityButtonPress()
            }

            override fun onAvailabilityChanged(
                controller: AccessibilityButtonController,
                available: Boolean
            ) {
                if (controller === buttonController) {
                    accessibilityButtonAvailable = available
                    if (!available) {
                        queuedCommand = null
                        pendingAction = null
                    }
                    publishStatus()
                }
            }
        }
        buttonCallback = callback
        controller.registerAccessibilityButtonCallback(callback, Handler(Looper.getMainLooper()))
        publishStatus()
    }

    private fun unregisterAccessibilityButton() {
        val controller = buttonController
        val callback = buttonCallback
        if (controller != null && callback != null) {
            controller.unregisterAccessibilityButtonCallback(callback)
        }
        buttonCallback = null
        buttonController = null
        accessibilityButtonAvailable = false
    }

    private fun handleAccessibilityButtonPress() {
        val queued = queuedCommand
        val pending = pendingAction
        val command = queued?.command ?: if (pending != null) {
            AndroidAccessibilityCommand.ConfirmPending
        } else {
            null
        }
        val projectId = queued?.projectId ?: pending?.projectId.orEmpty()
        if (command == null || projectId.isBlank()) {
            Toast.makeText(
                this,
                "No Ritav screen action is queued. Send a screen command in Ritav first.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (queued != null && System.currentTimeMillis() > queued.expiresAtMs) {
            queuedCommand = null
            Toast.makeText(this, "The queued screen command expired. Request it again in Ritav.", Toast.LENGTH_LONG).show()
            return
        }
        queuedCommand = null
        val result = executeCommand(command, projectId)
        if (command is AndroidAccessibilityCommand.Inspect && result.success) {
            AndroidAccessibilityBridge.publishScreenObservation(projectId, result.message)
            Toast.makeText(
                this,
                "Screen observed locally for the requesting project. Return to that project in Ritav and ask about the screen.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            val message = if (result.confirmationRequired) {
                result.message + " Press the Android Accessibility button again within 90 seconds to approve."
            } else {
                result.message
            }
            Toast.makeText(this, message.take(220), Toast.LENGTH_LONG).show()
        }
        publishStatus()
    }

    fun queueCommand(
        command: AndroidAccessibilityCommand,
        projectId: String
    ): AndroidAccessibilityResult {
        if (projectId.isBlank()) {
            return AndroidAccessibilityResult(false, "The requesting project identity is missing; no screen command was queued.")
        }
        if (!settings.androidAccessibilityOptIn) {
            return AndroidAccessibilityResult(false, "Ritav screen-control consent is off.")
        }
        if (!AndroidAccessibilityBridge.isEnabledBySystem(this)) {
            return AndroidAccessibilityResult(false, "Enable Ritav in Android Accessibility Settings first.")
        }
        if (settings.androidAccessibilityAllowedPackages.isEmpty()) {
            return AndroidAccessibilityResult(false, "Select at least one allowed app in Ritav Settings.")
        }
        if (!accessibilityButtonAvailable) {
            return AndroidAccessibilityResult(
                false,
                "Android does not currently expose an Accessibility button for this service. Enable the software Accessibility button/shortcut in Android Settings, then retry."
            )
        }
        if (command is AndroidAccessibilityCommand.ConfirmPending &&
            (pendingAction == null || pendingAction?.projectId != projectId)
        ) {
            return AndroidAccessibilityResult(false, "There is no pending screen action for this project.")
        }
        if (command !is AndroidAccessibilityCommand.ConfirmPending) {
            pendingAction = null
        }
        queuedCommand = QueuedCommand(
            command = command,
            projectId = projectId,
            expiresAtMs = System.currentTimeMillis() + 90_000L
        )
        return AndroidAccessibilityResult(
            true,
            "Queued for this project for 90 seconds. Switch to one of Ritav's allowed apps, then press the Android Accessibility button."
        )
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        unregisterAccessibilityButton()
        serviceScope?.cancel()
        serviceScope = null
        queuedCommand = null
        pendingAction = null
        AndroidAccessibilityBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterAccessibilityButton()
        serviceScope?.cancel()
        serviceScope = null
        queuedCommand = null
        pendingAction = null
        AndroidAccessibilityBridge.detach(this)
        super.onDestroy()
    }

    private fun updatePackageScope(value: UserSettingsState) {
        val allowed = if (value.androidAccessibilityOptIn) {
            value.androidAccessibilityAllowedPackages
                .filter(AndroidAccessibilityPolicy::isValidAllowedPackage)
                .distinct()
                .toTypedArray()
        } else {
            emptyArray()
        }
        val info = serviceInfo ?: AccessibilityServiceInfo()
        // An empty list means "all apps" on Android. Keep the system filter scoped to Ritav itself
        // until the owner opts in and selects one or more external app packages.
        info.packageNames = (allowed.toList() + packageName).distinct().toTypedArray()
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_FOCUSED
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.notificationTimeout = 120
        val managedFlags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON
        val requestedFlags = if (value.androidAccessibilityOptIn) managedFlags else 0
        info.flags = (info.flags and managedFlags.inv()) or requestedFlags
        setServiceInfo(info)
    }

    private fun publishStatus() {
        AndroidAccessibilityBridge.updateStatus(
            AndroidAccessibilityStatus(
                serviceConnected = true,
                appOptIn = settings.androidAccessibilityOptIn,
                allowedPackageCount = settings.androidAccessibilityAllowedPackages.size,
                accessibilityButtonAvailable = accessibilityButtonAvailable
            )
        )
    }

    private fun currentRootForAllowedApp(): Pair<AccessibilityNodeInfo, String>? {
        if (!settings.androidAccessibilityOptIn) return null
        val root = rootInActiveWindow ?: return null
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName !in settings.androidAccessibilityAllowedPackages ||
            !AndroidAccessibilityPolicy.isValidAllowedPackage(packageName) ||
            AndroidAccessibilityPolicy.isBlockedSystemPackage(packageName)
        ) return null
        return root to packageName
    }

    fun inspectCurrentScreen(): AndroidAccessibilityResult {
        val (root, packageName) = currentRootForAllowedApp()
            ?: return AndroidAccessibilityResult(
                false,
                "Screen access is unavailable. Enable Ritav consent, select the current app in Allowed Apps, and make sure that app is in the foreground."
            )

        val output = StringBuilder()
        output.appendLine("Current app: $packageName")
        output.appendLine("Screen observations (visible, non-sensitive labels only):")
        var count = 0

        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 7 || count >= 90 || !node.isVisibleToUser) return
            val isEditable = node.isEditable
            val hints = listOfNotNull(
                node.viewIdResourceName,
                node.className?.toString(),
                node.contentDescription?.toString(),
                node.hintText?.toString(),
                if (!isEditable) node.text?.toString() else null
            ).joinToString(" ")
            val sensitive = AndroidAccessibilityPolicy.isSensitiveNode(
                isPassword = node.isPassword,
                hints = hints
            )
            val safeText = if (!isEditable && !sensitive) node.text?.toString().orEmpty().trim() else ""
            val safeDescription = if (sensitive) "" else if (isEditable) {
                node.hintText?.toString().orEmpty().trim()
            } else {
                node.contentDescription?.toString().orEmpty().trim()
            }
            val visibleLabel = safeText.ifBlank { safeDescription }
            val firewallAllowsLabel = visibleLabel.isBlank() ||
                SecurityEngine.inspectOutboundText(visibleLabel).allowed

            if (visibleLabel.isNotBlank() && firewallAllowsLabel) {
                val indent = "  ".repeat(depth.coerceAtMost(6))
                val viewId = node.viewIdResourceName?.substringAfterLast(':')?.take(90)
                output.append(indent)
                    .append(if (node.isClickable) "[button] " else if (isEditable) "[input] " else "")
                    .append(visibleLabel.replace(Regex("\\s+"), " ").take(150))
                if (!viewId.isNullOrBlank()) output.append(" {").append(viewId).append("}")
                output.appendLine()
                count++
            } else if (isEditable && sensitive) {
                output.append("  ".repeat(depth.coerceAtMost(6))).appendLine("[protected input omitted]")
                count++
            }

            for (index in 0 until node.childCount) {
                if (count >= 90) break
                node.getChild(index)?.let { child -> visit(child, depth + 1) }
            }
        }

        visit(root, 0)
        if (count == 0) output.appendLine("(No readable non-sensitive labels were exposed.)")
        if (output.length > 5_800) {
            output.setLength(5_800)
            output.appendLine("\n[Screen summary truncated at the local safety limit.]")
        }
        return AndroidAccessibilityResult(true, output.toString().trim())
    }

    fun executeCommand(
        command: AndroidAccessibilityCommand,
        projectId: String
    ): AndroidAccessibilityResult {
        if (projectId.isBlank()) {
            return AndroidAccessibilityResult(false, "The requesting project identity is missing.")
        }
        if (command is AndroidAccessibilityCommand.Inspect) {
            pendingAction = null
            return inspectCurrentScreen()
        }
        if (!settings.androidAccessibilityOptIn) {
            return AndroidAccessibilityResult(false, "Ritav screen control is turned off in app settings.")
        }
        if (command is AndroidAccessibilityCommand.ConfirmPending) return confirmPendingAction(projectId)
        pendingAction = null

        val (root, packageName) = currentRootForAllowedApp()
            ?: return AndroidAccessibilityResult(false, "The foreground app is not in Ritav's explicitly allowed app list.")
        val target = when (command) {
            is AndroidAccessibilityCommand.Click -> command.target
            is AndroidAccessibilityCommand.TypeText -> command.target
            is AndroidAccessibilityCommand.Scroll -> ""
            else -> ""
        }

        val candidate = when (command) {
            is AndroidAccessibilityCommand.Scroll -> findScrollable(root)
            else -> findTarget(root, target)
        } ?: return AndroidAccessibilityResult(
            false,
            if (command is AndroidAccessibilityCommand.Scroll) "No visible scrollable area was found." else "No visible matching screen element was found for '$target'."
        )

        val riskNode = if (command is AndroidAccessibilityCommand.Click) {
            findClickableAncestor(candidate) ?: candidate
        } else candidate
        val riskHints = listOfNotNull(
            if (riskNode.isEditable) null else riskNode.text?.toString(),
            riskNode.contentDescription?.toString(),
            riskNode.hintText?.toString(),
            if (candidate.isEditable) null else candidate.text?.toString(),
            candidate.contentDescription?.toString(),
            candidate.hintText?.toString()
        ).filterNotNull().joinToString(" ").take(300)
        val resourceId = riskNode.viewIdResourceName.orEmpty()
        val highImpact = AndroidAccessibilityPolicy.requiresExplicitConfirmation(riskHints, resourceId)
        val safeAuto = settings.androidAccessibilityAutoApproveSafeActions
        if (!AndroidAccessibilityPolicy.mayAutoExecute(
                appOptIn = settings.androidAccessibilityOptIn,
                osServiceEnabled = true,
                packageAllowed = packageName in settings.androidAccessibilityAllowedPackages,
                safeActionsAutoApproved = safeAuto,
                highImpact = highImpact
            )
        ) {
            pendingAction = PendingAction(
                command = command,
                packageName = packageName,
                projectId = projectId,
                expiresAtMs = System.currentTimeMillis() + 90_000L,
                targetViewId = candidate.viewIdResourceName,
                targetClassName = candidate.className?.toString()
            )
            val reason = when {
                highImpact -> "This looks like a high-impact control and always needs a separate confirmation."
                else -> "Safe-action auto mode is off. Enable it in Settings or confirm this one action."
            }
            return AndroidAccessibilityResult(
                false,
                "Approval required for " + commandLabel(command) + " on '$target'. " + reason + " Press the Android Accessibility button again within 90 seconds, or queue 'confirm screen action' in Ritav and press the button in the target app.",
                confirmationRequired = true
            )
        }

        return performResolvedAction(command, root, candidate)
    }

    private fun confirmPendingAction(projectId: String): AndroidAccessibilityResult {
        val pending = pendingAction ?: return AndroidAccessibilityResult(false, "There is no pending Android screen action.")
        pendingAction = null
        if (pending.projectId != projectId) {
            return AndroidAccessibilityResult(false, "The pending action belongs to another project. No action was performed.")
        }
        if (System.currentTimeMillis() > pending.expiresAtMs) {
            return AndroidAccessibilityResult(false, "The pending screen action expired. Request it again.")
        }
        val (root, packageName) = currentRootForAllowedApp()
            ?: return AndroidAccessibilityResult(false, "The allowed app is no longer in the foreground. No action was performed.")
        if (packageName != pending.packageName) {
            return AndroidAccessibilityResult(false, "The foreground app changed after approval was requested. No action was performed.")
        }
        val target = when (val command = pending.command) {
            is AndroidAccessibilityCommand.Click -> command.target
            is AndroidAccessibilityCommand.TypeText -> command.target
            else -> ""
        }
        val candidate = when (pending.command) {
            is AndroidAccessibilityCommand.Scroll -> findScrollable(root)
            else -> findTarget(root, target)
        } ?: return AndroidAccessibilityResult(false, "The target changed or disappeared. No action was performed.")
        if (candidate.viewIdResourceName != pending.targetViewId ||
            candidate.className?.toString() != pending.targetClassName
        ) {
            return AndroidAccessibilityResult(false, "The target's view identity changed after the request. The action was cancelled; inspect the screen and request it again.")
        }
        return performResolvedAction(pending.command, root, candidate)
    }

    private fun performResolvedAction(
        command: AndroidAccessibilityCommand,
        root: AccessibilityNodeInfo,
        candidate: AccessibilityNodeInfo
    ): AndroidAccessibilityResult {
        if (!candidate.isVisibleToUser || !candidate.isEnabled) {
            return AndroidAccessibilityResult(false, "The selected screen control is not visible or enabled.")
        }
        val foregroundRoot = rootInActiveWindow
        val foregroundPackage = foregroundRoot?.packageName?.toString()
        val originalPackage = root.packageName?.toString()
        if (foregroundPackage.isNullOrBlank() || foregroundPackage != originalPackage ||
            foregroundPackage !in settings.androidAccessibilityAllowedPackages
        ) {
            return AndroidAccessibilityResult(false, "The active window changed before the action. No action was performed.")
        }

        val (actionNode, action) = when (command) {
            is AndroidAccessibilityCommand.Click -> {
                val clickable = findClickableAncestor(candidate)
                    ?: return AndroidAccessibilityResult(false, "The matching item is not a clickable Android control.")
                val clickableHints = listOfNotNull(
                    clickable.viewIdResourceName,
                    clickable.className?.toString(),
                    clickable.contentDescription?.toString(),
                    clickable.hintText?.toString(),
                    clickable.text?.toString()
                ).joinToString(" ")
                if (AndroidAccessibilityPolicy.isSensitiveNode(clickable.isPassword, clickableHints)) {
                    return AndroidAccessibilityResult(false, "Clicks on password, OTP, PIN, payment, bank, file, attachment, and secret controls are blocked.")
                }
                if (!clickable.isVisibleToUser || !clickable.isEnabled) {
                    return AndroidAccessibilityResult(false, "The matching item is not a visible, enabled clickable Android control.")
                }
                clickable to AccessibilityNodeInfo.ACTION_CLICK
            }
            is AndroidAccessibilityCommand.TypeText -> {
                val hints = listOfNotNull(
                    candidate.viewIdResourceName,
                    candidate.className?.toString(),
                    candidate.contentDescription?.toString(),
                    candidate.hintText?.toString()
                ).joinToString(" ")
                if (!candidate.isEditable ||
                    AndroidAccessibilityPolicy.isSensitiveNode(candidate.isPassword, hints)
                ) {
                    return AndroidAccessibilityResult(false, "Typing is blocked for non-editable, password, OTP, PIN, payment, or secret fields.")
                }
                if (command.value.length > 500 || command.value.any { it == '\u0000' || it == '\n' || it == '\r' }) {
                    return AndroidAccessibilityResult(false, "Typed text is too long or contains unsupported control characters.")
                }
                val firewall = SecurityEngine.inspectOutboundText(command.value)
                if (!firewall.allowed) {
                    return AndroidAccessibilityResult(false, "Typing blocked by Ritav's sensitive-data firewall (" + firewall.matchedRule + ").")
                }
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, command.value)
                }
                val success = candidate.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                return AndroidAccessibilityResult(
                    success,
                    if (success) "Text action dispatched to the selected field. Ask Ritav to inspect the screen to verify it." else "Android refused to set text in that field."
                )
            }
            is AndroidAccessibilityCommand.Scroll -> {
                if (!candidate.isScrollable) {
                    return AndroidAccessibilityResult(false, "The selected area is not scrollable.")
                }
                candidate to if (command.forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            else -> return AndroidAccessibilityResult(false, "Unsupported Android screen action.")
        }

        val success = actionNode.performAction(action)
        return AndroidAccessibilityResult(
            success,
            if (success) commandLabel(command) + " dispatched to the visible control. Website/app completion is not inferred; inspect the screen again to verify." else "Android refused the requested screen action."
        )
    }

    private fun findTarget(root: AccessibilityNodeInfo, target: String): AccessibilityNodeInfo? {
        val needle = target.trim().lowercase(Locale.ROOT)
        if (needle.isBlank()) return null
        var found: AccessibilityNodeInfo? = null
        var matchCount = 0
        var visited = 0
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 8 || visited >= 320 || !node.isVisibleToUser) return
            visited++
            val hints = listOfNotNull(
                node.viewIdResourceName,
                node.className?.toString(),
                node.contentDescription?.toString(),
                node.hintText?.toString(),
                if (!node.isEditable) node.text?.toString() else null
            ).joinToString(" ")
            val sensitive = AndroidAccessibilityPolicy.isSensitiveNode(node.isPassword, hints)
            val text = if (!node.isEditable && !sensitive) node.text?.toString().orEmpty() else ""
            val description = if (sensitive) "" else if (node.isEditable) node.hintText?.toString().orEmpty() else node.contentDescription?.toString().orEmpty()
            val resourceId = if (sensitive) "" else node.viewIdResourceName.orEmpty()
            val matched = sequenceOf(text, description, resourceId)
                .map { it.lowercase(Locale.ROOT) }
                .any { it == needle || it.substringAfterLast('/') == needle }
            if (matched) {
                matchCount++
                if (matchCount == 1) found = node else found = null
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { visit(it, depth + 1) }
            }
        }
        visit(root, 0)
        // Ambiguous labels are rejected: the caller must narrow the target (for example by view ID).
        return found.takeIf { matchCount == 1 }
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (!current.isClickable && depth < 5) {
            current = current.parent ?: return null
            depth++
        }
        return current.takeIf { it.isClickable }
    }

    private fun findScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var visited = 0
        fun visit(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (depth > 8 || visited >= 320 || !node.isVisibleToUser) return null
            visited++
            if (node.isScrollable && node.isEnabled) return node
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                visit(child, depth + 1)?.let { return it }
            }
            return null
        }
        return visit(root, 0)
    }

    private fun commandLabel(command: AndroidAccessibilityCommand): String = when (command) {
        is AndroidAccessibilityCommand.Click -> "Tap"
        is AndroidAccessibilityCommand.TypeText -> "Type text"
        is AndroidAccessibilityCommand.Scroll -> if (command.forward) "Scroll down" else "Scroll up"
        else -> "Screen action"
    }
}
