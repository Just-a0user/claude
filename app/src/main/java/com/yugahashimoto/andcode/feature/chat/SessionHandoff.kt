package com.yugahashimoto.andcode.feature.chat

private const val HANDOFF_HEADER =
    "Below is a summary of a conversation handed over from another session. Continue from where it left off."

private const val HANDOFF_CONTEXT_OPEN = "[AndCode handoff context"
private const val HANDOFF_CONTEXT_CLOSE = "[/AndCode handoff context]"

/** Prefix on local-only messages carried from before an agent switch. */
internal const val CARRIED_MESSAGE_ID_PREFIX = "handoff:"

internal fun carriedMessageId(id: String): String = if (id.startsWith(CARRIED_MESSAGE_ID_PREFIX)) id else "$CARRIED_MESSAGE_ID_PREFIX$id"

internal fun isCarriedMessageId(id: String): Boolean = id.startsWith(CARRIED_MESSAGE_ID_PREFIX)

fun buildHandoffPrompt(
    messages: List<ChatMessage>,
    maxChars: Int = 6000,
    memoryBlock: String = "",
): String {
    val memory = memoryBlock.trim()
    val memoryLength = if (memory.isEmpty()) 0 else memory.length + 2
    val lines =
        messages.mapNotNull { message ->
            val text = message.text.trim()
            if (text.isEmpty()) return@mapNotNull null
            val role = if (message.isUser) "User" else "Assistant"
            "$role: $text"
        }
    if (lines.isEmpty()) return if (memory.isEmpty()) HANDOFF_HEADER else "$HANDOFF_HEADER\n\n$memory"

    val kept = ArrayDeque<String>()
    var length = HANDOFF_HEADER.length + 2 + memoryLength
    for (line in lines.asReversed()) {
        val addedLength = line.length + 2
        if (kept.isNotEmpty() && length + addedLength > maxChars) break
        kept.addFirst(line)
        length += addedLength
    }

    return buildString {
        append(HANDOFF_HEADER)
        append("\n\n")
        if (memory.isNotEmpty()) {
            append(memory)
            append("\n\n")
        }
        append(kept.joinToString("\n\n"))
    }
}

/**
 * Wraps the prior transcript in a handoff block that can be prefixed to the user's next prompt when
 * a chat moves to another agent mid-session.
 *
 * The marker is stripped again before anything is drawn on screen, so the user keeps seeing the
 * same conversation instead of an internal prompt block.
 */
internal fun buildHandoffContext(
    messages: List<ChatMessage>,
    sourceLabel: String? = null,
    maxChars: Int = 6000,
    memoryBlock: String = "",
): String {
    val label = escapeHandoffFrame(sourceLabel.orEmpty().replace(Regex("\\s+"), " ").trim().take(60))
    val opening = if (label.isEmpty()) "$HANDOFF_CONTEXT_OPEN]" else "$HANDOFF_CONTEXT_OPEN · $label]"
    val body = escapeHandoffFrame(buildHandoffPrompt(messages, maxChars, memoryBlock))
    return buildString {
        append(opening)
        append('\n')
        append(body)
        append('\n')
        append("Treat the conversation above as prior context for this same chat and continue from where it left off.")
        append('\n')
        append(HANDOFF_CONTEXT_CLOSE)
    }
}

/** Keeps carried text from imitating the framing marker that [stripHandoffContext] looks for. */
private fun escapeHandoffFrame(text: String): String =
    text
        .replace(HANDOFF_CONTEXT_CLOSE, "[/AndCode handoff_context]")
        .replace(HANDOFF_CONTEXT_OPEN, "[AndCode handoff_context")

internal fun appendHandoffContext(
    context: String,
    userText: String,
): String =
    if (userText.isBlank()) {
        context
    } else {
        "$context\n\n$userText"
    }

internal fun stripHandoffContext(text: String): String {
    if (!text.startsWith(HANDOFF_CONTEXT_OPEN)) return text
    val end = text.indexOf(HANDOFF_CONTEXT_CLOSE)
    if (end < 0) return text
    return text.substring(end + HANDOFF_CONTEXT_CLOSE.length).trimStart('\n', '\r', ' ')
}
