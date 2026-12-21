package com.yugahashimoto.andcode.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val messages =
        (1..4).map { ChatMessage(id = "$it", isUser = true, parts = listOf(ChatPart.Text("p$it", "m$it"))) }

    @Test
    fun `without a key or with a plain http address nothing happens`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        val off = MemoryKeeper(store, { MemoryModelConfig("https://example.invalid", "m", "") })
        assertFalse(off.update("/p", messages))
        assertFalse(MemoryModelConfig("http://example.invalid", "m", "k").isUsable)
        assertEquals(FreeAssistMemory(), store.load("/p"))
    }
}
