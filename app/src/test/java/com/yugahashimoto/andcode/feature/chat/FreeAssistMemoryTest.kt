package com.yugahashimoto.andcode.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeAssistMemoryTest {
    private fun userMessage(text: String) =
        ChatMessage(
            isUser = true,
            parts = listOf(ChatPart.Text(id = "u-${text.hashCode()}", text = text)),
        )

    private fun assistantMessage(text: String) =
        ChatMessage(
            isUser = false,
            parts = listOf(ChatPart.Text(id = "a-${text.hashCode()}", text = text)),
        )

    private val sampleMemory =
        ProjectMemory(
            summary = "Notes app with a login screen.",
            architecture = "MVVM with Room.",
            currentTask = "Add password reset",
            nextSteps = listOf("Write the ViewModel"),
            decisions = listOf("Use Room, not raw SQLite"),
            tasks =
                listOf(
                    MemoryTask("Login screen", MemoryTaskStatus.DONE),
                    MemoryTask("Password reset", MemoryTaskStatus.IN_PROGRESS),
                ),
        )

    @Test
    fun `empty memory produces an empty block`() {
        val block = buildMemoryBlock(ProjectMemory())

        assertEquals("", block.text)
        assertTrue(block.omitted.isEmpty())
    }

    @Test
    fun `block lists all sections in priority order when everything fits`() {
        val block = buildMemoryBlock(sampleMemory)

        assertTrue(block.omitted.isEmpty())
        val text = block.text
        assertTrue(text.startsWith("Project memory"))
        assertTrue(text.contains("Add password reset"))
        assertTrue(text.contains("- Write the ViewModel"))
        assertTrue(text.contains("- [DONE] Login screen"))
        assertTrue(text.contains("- [IN_PROGRESS] Password reset"))
        assertTrue(text.contains("- Use Room, not raw SQLite"))
        assertTrue(text.contains("MVVM with Room."))
        assertTrue(text.indexOf("## Current task") < text.indexOf("## Project summary"))
        assertTrue(text.indexOf("## Project summary") < text.indexOf("## Tasks"))
        assertTrue(text.indexOf("## Tasks") < text.indexOf("## Decisions made"))
        assertTrue(text.indexOf("## Decisions made") < text.indexOf("## Architecture"))
    }

    @Test
    fun `sections that do not fit are left out whole and named`() {
        val memory =
            ProjectMemory(
                summary = "S".repeat(500),
                architecture = "A".repeat(500),
                currentTask = "Add reset",
                decisions = listOf("Use Room"),
            )

        val block = buildMemoryBlock(memory, maxChars = 300)

        assertEquals(listOf("Project summary", "Architecture"), block.omitted)
        assertTrue(block.text.contains("Add reset"))
        assertTrue(block.text.contains("Use Room"))
        assertFalse(block.text.contains("SSSS"))
        assertFalse(block.text.contains("AAAA"))
        assertTrue(block.text.contains("left out, did not fit: Project summary, Architecture"))
    }

    @Test
    fun `blank entries are ignored`() {
        val memory =
            ProjectMemory(
                currentTask = "  ",
                nextSteps = listOf(" ", "Real step"),
                decisions = listOf(""),
                tasks = listOf(MemoryTask("  ", MemoryTaskStatus.TODO)),
            )

        val block = buildMemoryBlock(memory)

        assertTrue(block.text.contains("- Real step"))
        assertFalse(block.text.contains("## Tasks"))
        assertFalse(block.text.contains("## Decisions made"))
    }

    @Test
    fun `handoff prompt without memory is unchanged`() {
        val messages = listOf(userMessage("Hello"), assistantMessage("Hi"))

        assertEquals(buildHandoffPrompt(messages), buildHandoffPrompt(messages, memoryBlock = ""))
        assertEquals(buildHandoffPrompt(messages), buildHandoffPrompt(messages, memoryBlock = "   "))
    }

    @Test
    fun `memory comes after the header and before the transcript`() {
        val messages = listOf(userMessage("Hello there"), assistantMessage("Hi, how can I help?"))
        val block = buildMemoryBlock(sampleMemory)

        val prompt = buildHandoffPrompt(messages, memoryBlock = block.text)

        assertTrue(prompt.startsWith("Below is a summary of a conversation handed over"))
        assertTrue(prompt.indexOf("Project memory") > 0)
        assertTrue(prompt.indexOf("Project memory") < prompt.indexOf("User: Hello there"))
        assertTrue(prompt.contains("Assistant: Hi, how can I help?"))
    }

    @Test
    fun `memory takes part of the budget and the newest message is still kept`() {
        val messages =
            (1..10).map { index ->
                if (index % 2 == 1) {
                    userMessage("user message number $index with some padding text")
                } else {
                    assistantMessage("assistant message number $index with some padding text")
                }
            }

        val prompt = buildHandoffPrompt(messages, maxChars = 500, memoryBlock = "m".repeat(350))

        assertTrue(prompt.contains("message number 10"))
        assertFalse(prompt.contains("message number 9 "))
    }

    @Test
    fun `memory inside the handoff context is stripped before display`() {
        val block = buildMemoryBlock(sampleMemory)
        val context =
            buildHandoffContext(
                listOf(userMessage("Earlier"), assistantMessage("Answer")),
                sourceLabel = "Codex",
                memoryBlock = block.text,
            )
        val prompt = appendHandoffContext(context, "Now implement it")

        assertTrue(context.contains("Add password reset"))
        assertEquals("Now implement it", stripHandoffContext(prompt))
    }

    @Test
    fun `memory containing the framing marker cannot end the handoff early`() {
        val marker = "[/AndCode handoff context]"
        val memory = ProjectMemory(summary = "Notes mention $marker in the middle", currentTask = "Task")
        val context =
            buildHandoffContext(
                listOf(userMessage("Earlier")),
                memoryBlock = buildMemoryBlock(memory).text,
            )
        val prompt = appendHandoffContext(context, "Keep $marker in my prompt")

        assertEquals("Keep $marker in my prompt", stripHandoffContext(prompt))
    }
}
