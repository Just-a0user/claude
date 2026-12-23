package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.runtime.LocalAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSwitchTest {
    private val all = LocalAgent.entries.toSet()

    @Test
    fun `limit errors are recognised and other errors are not`() {
        assertTrue(isUsageLimit("HTTP 429: slow down"))
        assertTrue(isUsageLimit("Claude AI usage limit reached"))
        assertTrue(isUsageLimit("You've hit your limit"))
        assertFalse(isUsageLimit("HTTP 401: unauthorized"))
        assertFalse(isUsageLimit(null))
    }

    @Test
    fun `limited agents are skipped until the hour is over`() {
        var time = 0L
        val switch = AutoSwitch { time }
        assertEquals(LocalAgent.CODEX, switch.nextAfterLimit(LocalAgent.CLAUDE_CODE, all))
        assertEquals(LocalAgent.ANTIGRAVITY, switch.nextAfterLimit(LocalAgent.CODEX, all))
        time = 60 * 60 * 1000L
        assertEquals(LocalAgent.CLAUDE_CODE, switch.nextAfterLimit(LocalAgent.ANTIGRAVITY, all))
    }

    @Test
    fun `nothing is picked when no other agent is ready`() {
        val switch = AutoSwitch { 0L }
        assertNull(switch.nextAfterLimit(LocalAgent.CLAUDE_CODE, setOf(LocalAgent.CLAUDE_CODE)))
    }
}
