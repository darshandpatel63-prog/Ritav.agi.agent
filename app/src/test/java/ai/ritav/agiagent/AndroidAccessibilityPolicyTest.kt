package ai.ritav.agiagent

import ai.ritav.agiagent.accessibility.AndroidAccessibilityCommand
import ai.ritav.agiagent.accessibility.AndroidAccessibilityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAccessibilityPolicyTest {

    @Test
    fun parsesOnlyExplicitScreenCommands() {
        assertEquals(
            AndroidAccessibilityCommand.Inspect,
            AndroidAccessibilityPolicy.parseCommand("inspect current screen")
        )
        assertEquals(
            AndroidAccessibilityCommand.Inspect,
            AndroidAccessibilityPolicy.parseCommand("screen par shu chhe")
        )
        assertEquals(
            AndroidAccessibilityCommand.Click("Save"),
            AndroidAccessibilityPolicy.parseCommand("દબાવો Save")
        )
        assertEquals(
            AndroidAccessibilityCommand.Scroll(forward = false),
            AndroidAccessibilityPolicy.parseCommand("ઉપર સ્ક્રોલ કરો")
        )
        assertEquals(
            AndroidAccessibilityCommand.Click("Save"),
            AndroidAccessibilityPolicy.parseCommand("tap Save")
        )
        assertEquals(
            AndroidAccessibilityCommand.TypeText("hello", "Search"),
            AndroidAccessibilityPolicy.parseCommand("type \"hello\" into \"Search\"")
        )
        assertEquals(
            AndroidAccessibilityCommand.Scroll(forward = true),
            AndroidAccessibilityPolicy.parseCommand("scroll down")
        )
        assertEquals(
            AndroidAccessibilityCommand.Scroll(forward = false),
            AndroidAccessibilityPolicy.parseCommand("scroll up")
        )
        assertEquals(
            AndroidAccessibilityCommand.ConfirmPending,
            AndroidAccessibilityPolicy.parseCommand("confirm screen action")
        )
    }

    @Test
    fun ignoresAmbiguousOrOversizedNaturalLanguage() {
        assertNull(AndroidAccessibilityPolicy.parseCommand("open WhatsApp and do something"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("click"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("type my password"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("x".repeat(2_501)))
    }

    @Test
    fun rejectsChainedActionPlansButAllowsACompoundSingleControlLabel() {
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save, then tap Send"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save and then submit"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save and click Send"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save, send the form"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save; submit the form"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("after inspecting the page, tap Save"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("decide which button is best and click it"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("tap Save followed by Continue"))
        assertNull(AndroidAccessibilityPolicy.parseCommand("type \"hello\" into \"Search then submit\""))

        // The typed value is literal user-provided content, not a sequence of actions.
        assertEquals(
            AndroidAccessibilityCommand.TypeText("submit then save", "Search"),
            AndroidAccessibilityPolicy.parseCommand("type \"submit then save\" into \"Search\"")
        )

        // A compound label is still valid when it names one visible control.
        assertEquals(
            AndroidAccessibilityCommand.Click("Save and continue"),
            AndroidAccessibilityPolicy.parseCommand("tap Save and continue")
        )
        assertEquals(
            AndroidAccessibilityCommand.Click("Save and Send"),
            AndroidAccessibilityPolicy.parseCommand("tap Save and Send")
        )
    }

    @Test
    fun requiresASecondConfirmationForHighImpactControls() {
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Send", "submit_button"))
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Delete account", ""))
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Pay now", ""))
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("મોકલ", ""))
        assertFalse(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Open menu", ""))
        assertFalse(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Search", "search_field"))
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Checkout", ""))
        assertTrue(AndroidAccessibilityPolicy.requiresExplicitConfirmation("Place order", ""))
    }

    @Test
    fun sensitiveInputsAreNeverEligibleForTypingOrReading() {
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(true, ""))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "login.password_input"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "otp_code"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "credit_card_number"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "bank_account_number"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "attachment_picker"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "pin_code_field"))
        assertFalse(AndroidAccessibilityPolicy.isSensitiveNode(false, "shipping_address"))
        assertFalse(AndroidAccessibilityPolicy.isSensitiveNode(false, "profile_tab"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "file_picker_button"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "bank_transfer_account"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "creditCardNumber"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "one_time_code"))
        assertTrue(AndroidAccessibilityPolicy.isSensitiveNode(false, "Verification Code"))
        assertFalse(AndroidAccessibilityPolicy.isSensitiveNode(false, "search_query"))
        assertFalse(AndroidAccessibilityPolicy.isSensitiveNode(false, "message_text"))
    }

    @Test
    fun screenObservationsAreBoundToTheirLocalOnlyProjectAndExpire() {
        assertTrue(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = true,
                sourceProjectId = "project_a",
                targetProjectId = "project_a",
                targetProjectIsLocalOnly = true,
                capturedAtMs = 1_000L,
                nowMs = 30_000L
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = false,
                sourceProjectId = "project_a",
                targetProjectId = "project_a",
                targetProjectIsLocalOnly = true,
                capturedAtMs = 1_000L,
                nowMs = 30_000L
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = true,
                sourceProjectId = "project_a",
                targetProjectId = "project_b",
                targetProjectIsLocalOnly = true,
                capturedAtMs = 1_000L,
                nowMs = 30_000L
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = true,
                sourceProjectId = "project_a",
                targetProjectId = "project_a",
                targetProjectIsLocalOnly = false,
                capturedAtMs = 1_000L,
                nowMs = 30_000L
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = true,
                sourceProjectId = "project_a",
                targetProjectId = "project_a",
                targetProjectIsLocalOnly = true,
                capturedAtMs = 1_000L,
                nowMs = 91_001L
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.mayUseObservation(
                appOptIn = true,
                sourceProjectId = "project_a",
                targetProjectId = "project_a",
                targetProjectIsLocalOnly = true,
                capturedAtMs = 2_000L,
                nowMs = 1_999L
            )
        )
    }

    @Test
    fun redactedScreenCommandSummariesNeverContainTargetsOrTypedValues() {
        val click = AndroidAccessibilityPolicy.redactedPromptSummary(
            AndroidAccessibilityCommand.Click("Delete my account")
        )
        val type = AndroidAccessibilityPolicy.redactedPromptSummary(
            AndroidAccessibilityCommand.TypeText("secret typed text", "Payment reference")
        )
        assertFalse(click.contains("Delete my account"))
        assertFalse(type.contains("secret typed text"))
        assertFalse(type.contains("Payment reference"))
        assertTrue(type.contains("kept out of chat history"))
    }

    @Test
    fun queuedAndPendingActionsAreInvalidatedWhenConsentOrAppScopeChanges() {
        val originalScope = setOf("com.example.reader", "com.example.browser")

        assertFalse(
            AndroidAccessibilityPolicy.shouldInvalidateQueuedCommand(
                appOptIn = true,
                previousAllowedPackages = originalScope,
                currentAllowedPackages = originalScope
            )
        )
        assertTrue(
            AndroidAccessibilityPolicy.shouldInvalidateQueuedCommand(
                appOptIn = false,
                previousAllowedPackages = originalScope,
                currentAllowedPackages = originalScope
            )
        )
        assertTrue(
            AndroidAccessibilityPolicy.shouldInvalidateQueuedCommand(
                appOptIn = true,
                previousAllowedPackages = originalScope,
                currentAllowedPackages = setOf("com.example.reader")
            )
        )

        assertFalse(
            AndroidAccessibilityPolicy.shouldInvalidatePendingAction(
                appOptIn = true,
                pendingPackageName = "com.example.reader",
                currentAllowedPackages = originalScope
            )
        )
        assertTrue(
            AndroidAccessibilityPolicy.shouldInvalidatePendingAction(
                appOptIn = true,
                pendingPackageName = "com.example.browser",
                currentAllowedPackages = setOf("com.example.reader")
            )
        )
        assertTrue(
            AndroidAccessibilityPolicy.shouldInvalidatePendingAction(
                appOptIn = false,
                pendingPackageName = "com.example.reader",
                currentAllowedPackages = originalScope
            )
        )
        assertFalse(
            AndroidAccessibilityPolicy.shouldInvalidatePendingAction(
                appOptIn = true,
                pendingPackageName = null,
                currentAllowedPackages = emptySet()
            )
        )
    }

    @Test
    fun safeActionsNeedBothAppConsentAndScopedPackagePermission() {
        assertFalse(AndroidAccessibilityPolicy.mayAutoExecute(false, true, true, true, false))
        assertFalse(AndroidAccessibilityPolicy.mayAutoExecute(true, false, true, true, false))
        assertFalse(AndroidAccessibilityPolicy.mayAutoExecute(true, true, false, true, false))
        assertFalse(AndroidAccessibilityPolicy.mayAutoExecute(true, true, true, false, false))
        assertFalse(AndroidAccessibilityPolicy.mayAutoExecute(true, true, true, true, true))
        assertTrue(AndroidAccessibilityPolicy.mayAutoExecute(true, true, true, true, false))
    }

    @Test
    fun systemSettingsAndPermissionControllerAreNeverInUserAppScope() {
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("com.android.settings"))
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("com.android.permissioncontroller"))
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("com.google.android.packageinstaller"))
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("com.android.systemui"))
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("com.google.android.setupwizard"))
        assertTrue(AndroidAccessibilityPolicy.isValidAllowedPackage("com.example.reader"))
        assertFalse(AndroidAccessibilityPolicy.isValidAllowedPackage("not a package"))
    }
}
