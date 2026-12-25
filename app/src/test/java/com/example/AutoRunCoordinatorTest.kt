package com.example

import com.example.engine.AutoRunCoordinator
import com.example.engine.AutoRunEngineRole
import com.example.engine.AutoRunStepOutput
import com.example.engine.AutoRunStepStatus
import com.example.engine.MasterControllerEngine
import com.example.engine.MasterRouteKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRunCoordinatorTest {

    @Test
    fun loginPageCommand_runsFullFourEnginePipelineSequentially_passesContext_andSleepsEnginesAfter() = runBlocking {
        val spoken = mutableListOf<String>()
        val executionOrder = mutableListOf<AutoRunEngineRole>()
        val receivedInputs = mutableMapOf<AutoRunEngineRole, String>()
        val coordinator = AutoRunCoordinator(onSpeakSummary = { spoken.add(it) })

        val state = coordinator.executeAutoRun("make a login page") { spec, prevInput, _ ->
            executionOrder.add(spec.role)
            receivedInputs[spec.role] = prevInput
            // Only the active engine may be awake during its step.
            assertTrue(coordinator.state.value.engineAwakeMap[spec.role] == true)
            AutoRunEngineRole.entries.filter { it != spec.role }.forEach { other ->
                assertFalse("Engine $other should stay asleep during ${spec.role}", coordinator.state.value.engineAwakeMap[other] == true)
            }

            when (spec.role) {
                AutoRunEngineRole.PLAN_DESIGN -> AutoRunStepOutput(
                    text = "LOGIN_PLAN: Email field, masked password field, validation, Sign In button, forgot password link."
                )
                AutoRunEngineRole.CODE_GENERATE -> AutoRunStepOutput(
                    text = "fun LoginPage() { /* Kotlin Compose login UI from plan */ }"
                )
                AutoRunEngineRole.IMAGE_DESIGN -> AutoRunStepOutput(
                    text = "Mockup created",
                    imageLabel = "Sample login mockup",
                    imagePrompt = "Modern dark login screen mockup"
                )
                AutoRunEngineRole.CODE_REVIEW -> AutoRunStepOutput(
                    text = "Code check passed: no syntax errors or missing imports found."
                )
            }
        }

        // Exact order: Plan -> Generate Code -> Image -> Code Agent Check
        assertEquals(
            listOf(
                AutoRunEngineRole.PLAN_DESIGN,
                AutoRunEngineRole.CODE_GENERATE,
                AutoRunEngineRole.IMAGE_DESIGN,
                AutoRunEngineRole.CODE_REVIEW
            ),
            executionOrder
        )

        // Each step received the previous step's result
        assertTrue(receivedInputs[AutoRunEngineRole.CODE_GENERATE]!!.contains("LOGIN_PLAN"))
        assertTrue(receivedInputs[AutoRunEngineRole.IMAGE_DESIGN]!!.contains("LOGIN_PLAN"))
        assertTrue(receivedInputs[AutoRunEngineRole.CODE_REVIEW]!!.contains("fun LoginPage()"))

        // All engines went back to sleep after finishing
        assertTrue(state.engineAwakeMap.values.all { !it })
        assertTrue(state.hasCompletedRun)
        assertTrue(state.failedSteps.isEmpty())
        assertTrue(state.planText.contains("LOGIN_PLAN"))
        assertTrue(state.codeText.contains("fun LoginPage()"))
        assertTrue(state.codeText.contains("Code check passed"))
        assertEquals("Sample login mockup", state.imageLabel)
        assertTrue(state.fullCopyText.contains("=== PLAN ==="))
        assertTrue(state.fullCopyText.contains("=== CODE & CHECK ==="))
        assertTrue(state.fullCopyText.contains("=== SAMPLE PICTURE ==="))
        assertTrue(state.liveCallPreserved)
        assertTrue(spoken.isNotEmpty())
        assertTrue(spoken.last().contains("make a login page"))
    }

    @Test
    fun failedStep_retriesOnceAutomatically_thenReportsSimpleReasonIfStillFailing() = runBlocking {
        val spoken = mutableListOf<String>()
        val attemptsByRole = mutableMapOf<AutoRunEngineRole, Int>()
        val coordinator = AutoRunCoordinator(onSpeakSummary = { spoken.add(it) })

        val state = coordinator.executeAutoRun("make a login page") { spec, _, retryHint ->
            val count = (attemptsByRole[spec.role] ?: 0) + 1
            attemptsByRole[spec.role] = count
            when (spec.role) {
                AutoRunEngineRole.PLAN_DESIGN -> AutoRunStepOutput("Plan ready")
                AutoRunEngineRole.CODE_GENERATE -> {
                    // Fail first time, succeed on automatic self-fix retry
                    if (count == 1) {
                        throw IllegalStateException("Temporary empty draft")
                    }
                    assertNotNull(retryHint)
                    AutoRunStepOutput("fun FixedLoginPage() {}")
                }
                AutoRunEngineRole.IMAGE_DESIGN -> {
                    // Fail both times -> report simple reason and continue to Code Agent Check
                    throw IllegalStateException("429 quota exceeded")
                }
                AutoRunEngineRole.CODE_REVIEW -> AutoRunStepOutput("Review OK")
            }
        }

        // Self-fixed step succeeded on retry #2
        assertEquals(2, attemptsByRole[AutoRunEngineRole.CODE_GENERATE])
        val codeStep = state.steps.first { it.role == AutoRunEngineRole.CODE_GENERATE }
        assertEquals(AutoRunStepStatus.FIXED_ON_RETRY, codeStep.status)

        // Permanently failed image step tried twice, reported plainly, and pipeline still finished Code Review
        assertEquals(2, attemptsByRole[AutoRunEngineRole.IMAGE_DESIGN])
        val imgStep = state.steps.first { it.role == AutoRunEngineRole.IMAGE_DESIGN }
        assertEquals(AutoRunStepStatus.FAILED, imgStep.status)
        assertTrue(imgStep.failureReason!!.contains("quota", ignoreCase = true))
        assertEquals(1, state.failedSteps.size)
        assertTrue(state.codeText.contains("FixedLoginPage"))
        assertTrue(state.codeText.contains("Review OK"))
        assertTrue(state.engineAwakeMap.values.all { !it })
        assertTrue(spoken.last().contains("failed", ignoreCase = true))
    }

    @Test
    fun plainChat_keepsAllEnginesAsleep_andDoesNotTriggerAutoRun() = runBlocking {
        var ranAnyStep = false
        val coordinator = AutoRunCoordinator()

        assertTrue(AutoRunCoordinator.isPlainChat("hi"))
        assertTrue(AutoRunCoordinator.isPlainChat("hello how are you"))
        assertFalse(AutoRunCoordinator.shouldTriggerAutoRun("hello how are you"))
        assertTrue(AutoRunCoordinator.shouldTriggerAutoRun("make a login page"))

        val state = coordinator.executeAutoRun("hello how are you") { _, _, _ ->
            ranAnyStep = true
            AutoRunStepOutput("should not run")
        }

        assertFalse(ranAnyStep)
        assertFalse(state.hasCompletedRun)
        assertTrue(state.engineAwakeMap.values.all { !it })
    }

    @Test
    fun bigActions_askConfirmationFirst_beforeWakingAnyEngine() = runBlocking {
        var ranAnyStep = false
        val spoken = mutableListOf<String>()
        val coordinator = AutoRunCoordinator(onSpeakSummary = { spoken.add(it) })

        val blocked = coordinator.executeAutoRun("delete all old user accounts and build backup") { _, _, _ ->
            ranAnyStep = true
            AutoRunStepOutput("done")
        }
        assertFalse(ranAnyStep)
        assertTrue(blocked.awaitingBigActionConfirmation)
        assertTrue(blocked.engineAwakeMap.values.all { !it })
        assertTrue(spoken.last().contains("confirm", ignoreCase = true))

        assertNotNull(AutoRunCoordinator.detectBigActionReason("send money to ali"))
        assertNotNull(AutoRunCoordinator.detectBigActionReason("post publicly on facebook"))
        assertNotNull(AutoRunCoordinator.detectBigActionReason("delete account data"))

        val masterRoute = MasterControllerEngine.routeDirective("auto run make a login page")
        assertEquals(MasterRouteKind.AUTO_RUN, masterRoute.kind)
    }
}
