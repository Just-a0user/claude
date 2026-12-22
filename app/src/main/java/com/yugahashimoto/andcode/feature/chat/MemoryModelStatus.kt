package com.yugahashimoto.andcode.feature.chat

/** How the last call to the memory model ended. */
enum class MemoryCallResult {
    UPDATED,
    UNCHANGED,
    RATE_LIMITED,
    HTTP_ERROR,
    NETWORK_ERROR,
    BAD_ANSWER,
    BAD_SETTINGS,
    SAVE_FAILED,
}

/**
 * The last thing the memory model did. [at] is when the call ended. [httpCode] is set for
 * [MemoryCallResult.HTTP_ERROR] and [retryAt] for [MemoryCallResult.RATE_LIMITED].
 */
data class MemoryModelStatus(
    val result: MemoryCallResult,
    val at: Long,
    val httpCode: Int = 0,
    val retryAt: Long = 0L,
) {
    fun encode(): String = listOf(result.name, at, httpCode, retryAt).joinToString(" ")

    companion object {
        /** Returns null for text that [encode] did not write. */
        fun decode(text: String): MemoryModelStatus? {
            val parts = text.trim().split(" ")
            val result = MemoryCallResult.values().firstOrNull { it.name == parts.first() } ?: return null
            val at = parts.getOrNull(1)?.toLongOrNull() ?: return null
            return MemoryModelStatus(
                result = result,
                at = at,
                httpCode = parts.getOrNull(2)?.toIntOrNull() ?: 0,
                retryAt = parts.getOrNull(3)?.toLongOrNull() ?: 0L,
            )
        }
    }
}
