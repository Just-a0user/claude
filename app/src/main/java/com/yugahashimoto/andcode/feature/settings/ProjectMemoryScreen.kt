package com.yugahashimoto.andcode.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.connection.SecureSettingsRepository
import com.yugahashimoto.andcode.feature.chat.FreeAssistMemory
import com.yugahashimoto.andcode.feature.chat.FreeAssistMemoryStore
import kotlinx.coroutines.launch

/** Splits a multi-line text field into trimmed, non-blank entries. */
internal fun linesOf(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

/** Builds a memory from the form fields; tasks are kept from [base] because the form has no editor for them. */
internal fun memoryFromForm(
    base: FreeAssistMemory,
    currentTask: String,
    summary: String,
    nextSteps: String,
    decisions: String,
): FreeAssistMemory =
    base.copy(
        currentTask = currentTask.trim(),
        summary = summary.trim(),
        nextSteps = linesOf(nextSteps),
        decisions = linesOf(decisions),
    )

/**
 * Lets the user view and correct the memory that is handed to the next agent. The memory is stored
 * per project folder path, the same key the chat uses when it builds a handoff.
 */
@Composable
fun ProjectMemoryScreen(
    store: FreeAssistMemoryStore,
    settings: SecureSettingsRepository,
    onBack: () -> Unit,
) {
    var apiUrl by remember { mutableStateOf(settings.memoryApiUrl) }
    var apiModel by remember { mutableStateOf(settings.memoryModel) }
    var apiKey by remember { mutableStateOf(settings.memoryApiKey) }
    var projectPath by remember { mutableStateOf(store.lastProject()) }
    var loaded by remember { mutableStateOf<FreeAssistMemory?>(null) }
    var currentTask by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var nextSteps by remember { mutableStateOf("") }
    var decisions by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.freeassist_memory_saved)
    val failedMessage = stringResource(R.string.freeassist_memory_save_failed)

    SettingsScaffold(
        title = stringResource(R.string.freeassist_memory_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.freeassist_memory_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Text(
                    text = stringResource(R.string.freeassist_model_warning),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item {
                OutlinedTextField(
                    value = apiUrl,
                    onValueChange = { apiUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.freeassist_model_url)) },
                    singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    value = apiModel,
                    onValueChange = { apiModel = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.freeassist_model_name)) },
                    singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.freeassist_model_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
            item {
                Button(
                    onClick = {
                        settings.memoryApiUrl = apiUrl.trim()
                        settings.memoryModel = apiModel.trim()
                        settings.memoryApiKey = apiKey.trim()
                        scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.freeassist_model_save))
                }
            }
            item {
                OutlinedTextField(
                    value = projectPath,
                    onValueChange = { projectPath = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.freeassist_memory_project)) },
                    singleLine = true,
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        val memory = store.load(projectPath.trim())
                        loaded = memory
                        currentTask = memory.currentTask
                        summary = memory.summary
                        nextSteps = memory.nextSteps.joinToString("\n")
                        decisions = memory.decisions.joinToString("\n")
                    },
                    enabled = projectPath.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.freeassist_memory_load))
                }
            }
            if (loaded != null) {
                item {
                    OutlinedTextField(
                        value = currentTask,
                        onValueChange = { currentTask = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.freeassist_memory_current_task)) },
                    )
                }
                item {
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.freeassist_memory_summary)) },
                        minLines = 4,
                        maxLines = 12,
                    )
                }
                item {
                    OutlinedTextField(
                        value = nextSteps,
                        onValueChange = { nextSteps = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.freeassist_memory_next_steps)) },
                        minLines = 3,
                        maxLines = 10,
                    )
                }
                item {
                    OutlinedTextField(
                        value = decisions,
                        onValueChange = { decisions = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.freeassist_memory_decisions)) },
                        minLines = 3,
                        maxLines = 10,
                    )
                }
                item {
                    Button(
                        onClick = {
                            val base = loaded ?: FreeAssistMemory()
                            val updated = memoryFromForm(base, currentTask, summary, nextSteps, decisions)
                            val ok = store.save(projectPath.trim(), updated)
                            if (ok) loaded = updated
                            scope.launch { snackbarHostState.showSnackbar(if (ok) savedMessage else failedMessage) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.freeassist_memory_save))
                    }
                }
            }
        }
    }
}
