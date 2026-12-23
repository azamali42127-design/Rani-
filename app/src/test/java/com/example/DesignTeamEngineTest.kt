package com.example

import com.example.engine.DesignTeamEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTeamEngineTest {

    @Test
    fun detectsGiftFrameEntryAndFullKitPrompts() {
        val engine = DesignTeamEngine()
        assertTrue(engine.isDesignTaskPrompt("Royal Golden Crown Gift banao"))
        assertTrue(engine.isDesignTaskPrompt("VIP profile frame aur entry effect"))
        assertFalse(engine.isDesignTaskPrompt("today weather update"))

        assertEquals(listOf("gift_agent"), engine.detectRequestedAgents("Royal Golden Crown Gift"))
        assertEquals(
            listOf("designer_agent", "gift_agent", "frame_agent", "entry_agent"),
            engine.detectRequestedAgents("complete full kit for live room")
        )
    }

    @Test
    fun buildsAllFourCopyReadyCardsAndSleepsAfter() {
        val engine = DesignTeamEngine()
        val cards = engine.buildLocalFallbackCards("Midnight Neon Room", engine.agentIds)
        assertEquals(4, cards.size)
        assertEquals(
            listOf("designer_agent", "gift_agent", "frame_agent", "entry_agent"),
            cards.map { it.agentId }
        )
        engine.applyResult(
            prompt = "Midnight Neon Room",
            frameworkUsed = "google_adk",
            coreModel = "models/gemini-3.5-flash-lite",
            cards = cards
        )
        assertTrue(engine.state.value.allSleepingAfter)
        val combined = engine.buildCombinedCopyText()
        assertTrue(combined.contains("Gift:"))
        assertTrue(combined.contains("Frame:"))
        assertTrue(combined.contains("Entry:"))
        assertTrue(combined.contains("Visual:"))
    }
}
