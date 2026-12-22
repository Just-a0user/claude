package com.yugahashimoto.andcode.feature.chat

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/** Best first. OpenCode comes last because it is the one that can run on a free model. */
internal val AUTO_SWITCH_ORDER =
    listOf(LocalAgent.CLAUDE_CODE, LocalAgent.CODEX, LocalAgent.ANTIGRAVITY, LocalAgent.OPEN_CODE)

private const val LIMIT_COOLDOWN_MS = 60 * 60 * 1000L

private val USAGE_LIMIT_SIGNALS =
    listOf(
        "rate limit",
        "rate_limit",
        "usage limit",
        "hit your limit",
        "session limit",
        "too many requests",
        "exceeded your current quota",
    )

/** Whether a chat error says the account has reached a limit. */
internal fun isUsageLimit(error: String?): Boolean {
    if (classifyChatError(error) == ChatErrorKind.RATE_LIMITED) return true
    val normalized = error?.lowercase() ?: return false
    return USAGE_LIMIT_SIGNALS.any(normalized::contains)
}

/**
 * Picks the agent to move to when one reaches its limit. A limited agent is not picked again for
 * an hour, so the chat never bounces back to it. Each agent keeps its own single account.
 */
internal class AutoSwitch(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val limitedUntil = mutableMapOf<LocalAgent, Long>()

    /** Returns the best agent in [ready] that is not limited, or null to stay on [current]. */
    fun nextAfterLimit(
        current: LocalAgent,
        ready: Set<LocalAgent>,
    ): LocalAgent? {
        limitedUntil[current] = now() + LIMIT_COOLDOWN_MS
        return AUTO_SWITCH_ORDER.firstOrNull { it in ready && now() >= (limitedUntil[it] ?: 0L) }
    }
}

/**
 * Moves the chat to the next ready agent when the open one reports a usage limit. The last message
 * is put back in the composer instead of being sent, because the limited agent may have done part
 * of the work already.
 */
@Composable
internal fun AutoSwitchEffect(
    chatViewModel: ChatViewModel,
    current: RuntimeTarget?,
    targets: List<RuntimeTarget>,
    isSwitching: Boolean,
    isEnabled: () -> Boolean,
    onSwitch: (String, String?) -> Unit,
) {
    val context = LocalContext.current
    val autoSwitch = remember { AutoSwitch() }
    val latestTargets by rememberUpdatedState(targets)
    val latestIsSwitching by rememberUpdatedState(isSwitching)
    val latestOnSwitch by rememberUpdatedState(onSwitch)
    LaunchedEffect(chatViewModel, current?.id) {
        val agent = current?.agent ?: return@LaunchedEffect
        chatViewModel.uiState
            .map { it.error }
            .distinctUntilChanged()
            // Only an error that arrives now counts. Each agent keeps its view model, so an old
            // limit error is still there when the user picks that agent again.
            .drop(1)
            .collect { error ->
                val chat = chatViewModel.uiState.value
                val hitLimit = chat.messages.isNotEmpty() && isUsageLimit(error)
                if (latestIsSwitching || !hitLimit || !isEnabled()) return@collect
                val ready = latestTargets.filter { it.state.value is RuntimeState.Connected }
                val next = autoSwitch.nextAfterLimit(agent, ready.mapNotNull { it.agent }.toSet()) ?: return@collect
                latestOnSwitch(ready.first { it.agent == next }.id, chat.messages.lastOrNull { it.isUser }?.text)
                val notice = context.getString(R.string.freeassist_auto_switched, context.getString(next.displayNameRes))
                Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
            }
    }
}
