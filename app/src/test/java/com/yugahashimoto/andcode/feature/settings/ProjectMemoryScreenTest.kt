package com.yugahashimoto.andcode.feature.settings

import com.yugahashimoto.andcode.feature.chat.FreeAssistMemory
import com.yugahashimoto.andcode.feature.chat.MemoryTask
import com.yugahashimoto.andcode.feature.chat.MemoryTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectMemoryScreenTest {
    @Test
    fun `linesOf trims and drops blank lines`() {
        assertEquals(listOf("a", "b"), linesOf(" a \n\n  \nb\n"))
    }

    @Test
    fun `form replaces the edited fields`() {
        val base = FreeAssistMemory(summary = "old", tasks = listOf(MemoryTask("t")))
        val result = memoryFromForm(base, " now ", " sum ", "x\ny", "d", "[x] t")
        assertEquals("now", result.currentTask)
        assertEquals("sum", result.summary)
        assertEquals(listOf("x", "y"), result.nextSteps)
        assertEquals(listOf("d"), result.decisions)
        assertEquals(listOf(MemoryTask("t", MemoryTaskStatus.DONE)), result.tasks)
    }

    @Test
    fun `tasks survive a round trip through the text field`() {
        val tasks = MemoryTaskStatus.values().map { MemoryTask(it.name, it) }
        assertEquals(tasks, tasksFromText(tasksToText(tasks)))
    }

    @Test
    fun `unmarked task lines are to do and empty ones are dropped`() {
        assertEquals(
            listOf(MemoryTask("plain"), MemoryTask("big x", MemoryTaskStatus.DONE)),
            tasksFromText("plain\n[ ]\n[X] big x"),
        )
    }
}
