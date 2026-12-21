package com.yugahashimoto.andcode.feature.chat

private const val MEMORY_HEADER = "Project memory (kept up to date across agent switches):"
private const val DEFAULT_MEMORY_CHARS = 3000
private const val SECTION_SEPARATOR_LENGTH = 2

enum class MemoryTaskStatus { TODO, IN_PROGRESS, DONE }

data class MemoryTask(
    val title: String,
    val status: MemoryTaskStatus,
)

data class ProjectMemory(
    val summary: String = "",
    val architecture: String = "",
    val currentTask: String = "",
    val nextSteps: List<String> = emptyList(),
    val decisions: List<String> = emptyList(),
    val tasks: List<MemoryTask> = emptyList(),
)

data class MemoryBlock(
    val text: String,
    val omitted: List<String>,
)

/**
 * Renders the project memory as text for the handoff prompt. Sections are added in priority order
 * (current task, summary, tasks, decisions, architecture); a section that does not fit is left out
 * whole and named in the block, so the next agent knows what it is missing.
 */
fun buildMemoryBlock(
    memory: ProjectMemory,
    maxChars: Int = DEFAULT_MEMORY_CHARS,
): MemoryBlock {
    val sections =
        listOf(
            "Current task" to currentTaskBody(memory),
            "Project summary" to memory.summary.trim(),
            "Tasks" to tasksBody(memory.tasks),
            "Decisions made" to bulletList(memory.decisions),
            "Architecture" to memory.architecture.trim(),
        ).filter { (_, body) -> body.isNotEmpty() }
    if (sections.isEmpty()) return MemoryBlock(text = "", omitted = emptyList())

    val kept = mutableListOf<String>()
    val omitted = mutableListOf<String>()
    var length = MEMORY_HEADER.length
    for ((title, body) in sections) {
        val rendered = "## $title\n$body"
        val cost = rendered.length + SECTION_SEPARATOR_LENGTH
        if (length + cost <= maxChars) {
            kept.add(rendered)
            length += cost
        } else {
            omitted.add(title)
        }
    }

    val text =
        buildString {
            append(MEMORY_HEADER)
            kept.forEach {
                append("\n\n")
                append(it)
            }
            if (omitted.isNotEmpty()) {
                append("\n\n(left out, did not fit: ")
                append(omitted.joinToString(", "))
                append(")")
            }
        }
    return MemoryBlock(text = text, omitted = omitted)
}

private fun currentTaskBody(memory: ProjectMemory): String {
    val steps = bulletList(memory.nextSteps)
    return listOf(
        memory.currentTask.trim(),
        if (steps.isEmpty()) "" else "Next steps:\n$steps",
    ).filter { it.isNotEmpty() }.joinToString("\n\n")
}

private fun tasksBody(tasks: List<MemoryTask>): String =
    tasks
        .filter { it.title.isNotBlank() }
        .joinToString("\n") { "- [${it.status}] ${it.title.trim()}" }

private fun bulletList(items: List<String>): String =
    items
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n") { "- $it" }
