package com.yugahashimoto.andcode.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.connection.SecureSettingsRepository
import com.yugahashimoto.andcode.feature.chat.FreeAssistMemory
import com.yugahashimoto.andcode.feature.chat.FreeAssistMemoryStore
import com.yugahashimoto.andcode.feature.chat.MemoryCallResult
import com.yugahashimoto.andcode.feature.chat.MemoryModelConfig
import com.yugahashimoto.andcode.feature.chat.MemoryModelStatus
import com.yugahashimoto.andcode.feature.chat.MemoryTask
import com.yugahashimoto.andcode.feature.chat.MemoryTaskStatus
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Splits a multi-line text field into trimmed, non-blank entries. */
internal fun linesOf(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

private val TASK_MARKS =
    mapOf(
        MemoryTaskStatus.TODO to "[ ]",
        MemoryTaskStatus.IN_PROGRESS to "[~]",
        MemoryTaskStatus.DONE to "[x]",
    )

/** One task per line, for example `[x] write tests`. */
internal fun tasksToText(tasks: List<MemoryTask>): String = tasks.joinToString("\n") { "${TASK_MARKS[it.status]} ${it.title}" }

/** Reverse of [tasksToText]. A line without a mark is a task still to do. */
internal fun tasksFromText(text: String): List<MemoryTask> =
    linesOf(text).mapNotNull { line ->
        val marked = TASK_MARKS.entries.firstOrNull { line.startsWith(it.value, ignoreCase = true) }
        val title = if (marked == null) line else line.drop(marked.value.length).trim()
        title.takeIf { it.isNotEmpty() }?.let { MemoryTask(it, marked?.key ?: MemoryTaskStatus.TODO) }
    }

/** Builds a memory from the form fields. */
internal fun memoryFromForm(
    base: FreeAssistMemory,
    currentTask: String,
    summary: String,
    nextSteps: String,
    decisions: String,
    tasks: String,
): FreeAssistMemory =
    base.copy(
        currentTask = currentTask.trim(),
        summary = summary.trim(),
        nextSteps = linesOf(nextSteps),
        decisions = linesOf(decisions),
        tasks = tasksFromText(tasks),
    )

/** Editable copy of the text fields of one loaded memory. */
private class MemoryFormState(
    val base: FreeAssistMemory,
) {
    var currentTask by mutableStateOf(base.currentTask)
    var summary by mutableStateOf(base.summary)
    var nextSteps by mutableStateOf(base.nextSteps.joinToString("\n"))
    var decisions by mutableStateOf(base.decisions.joinToString("\n"))
    var tasks by mutableStateOf(tasksToText(base.tasks))

    fun toMemory(): FreeAssistMemory = memoryFromForm(base, currentTask, summary, nextSteps, decisions, tasks)
}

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
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(R.string.freeassist_memory_saved)
    val failedMessage = stringResource(R.string.freeassist_memory_save_failed)
    val showResult: (Boolean) -> Unit = { ok ->
        scope.launch { snackbarHostState.showSnackbar(if (ok) savedMessage else failedMessage) }
    }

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
            item { AutoSwitchSetting(settings) }
            item { AiModelSettings(settings, store, onSaved = { showResult(true) }) }
            item { MemoryEditor(store, showResult) }
        }
    }
}

@Composable
private fun AutoSwitchSetting(settings: SecureSettingsRepository) {
    var enabled by remember { mutableStateOf(settings.autoSwitchOnLimit) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.freeassist_auto_switch),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = enabled,
            onCheckedChange = {
                enabled = it
                settings.autoSwitchOnLimit = it
            },
        )
    }
}

@Composable
private fun AiModelSettings(
    settings: SecureSettingsRepository,
    store: FreeAssistMemoryStore,
    onSaved: () -> Unit,
) {
    var apiUrl by remember { mutableStateOf(settings.memoryApiUrl) }
    var apiModel by remember { mutableStateOf(settings.memoryModel) }
    var apiKey by remember { mutableStateOf(settings.memoryApiKey) }
    var status by remember { mutableStateOf(store.loadStatus()) }
    var isOn by remember { mutableStateOf(settings.memoryModelConfig().isUsable) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.freeassist_model_warning),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = statusText(isOn, status),
            style = MaterialTheme.typography.titleSmall,
        )
        ProviderPresets { preset ->
            // A key belongs to one provider: never carry it over to another address.
            val isSaved = preset.baseUrl == settings.memoryApiUrl
            apiUrl = preset.baseUrl
            apiModel = if (isSaved) settings.memoryModel else ""
            apiKey = if (isSaved) settings.memoryApiKey else ""
        }
        OutlinedTextField(
            value = apiUrl,
            onValueChange = { apiUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.freeassist_model_url)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = apiModel,
            onValueChange = { apiModel = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.freeassist_model_name)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.freeassist_model_key)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
        )
        Button(
            onClick = {
                val previous = settings.memoryModelConfig()
                settings.memoryApiUrl = apiUrl.trim()
                settings.memoryModel = apiModel.trim()
                settings.memoryApiKey = apiKey.trim()
                val saved = settings.memoryModelConfig()
                // The last result belongs to the old settings, but a rate limit stays with its account.
                if (status?.result != MemoryCallResult.RATE_LIMITED || saved.account != previous.account) {
                    store.clearStatus()
                    status = null
                }
                isOn = saved.isUsable
                onSaved()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.freeassist_model_save))
        }
    }
}

private fun SecureSettingsRepository.memoryModelConfig() = MemoryModelConfig(memoryApiUrl, memoryModel, memoryApiKey)

@Composable
private fun statusText(
    isOn: Boolean,
    status: MemoryModelStatus?,
): String {
    if (!isOn) return stringResource(R.string.freeassist_status_off)
    if (status == null) return stringResource(R.string.freeassist_status_waiting)
    val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    val time = format.format(Date(status.at))
    return when (status.result) {
        MemoryCallResult.UPDATED -> stringResource(R.string.freeassist_status_updated, time)
        MemoryCallResult.UNCHANGED -> stringResource(R.string.freeassist_status_unchanged, time)
        MemoryCallResult.RATE_LIMITED ->
            stringResource(R.string.freeassist_status_rate_limited, format.format(Date(status.retryAt)))
        MemoryCallResult.HTTP_ERROR -> stringResource(R.string.freeassist_status_http_error, status.httpCode, time)
        MemoryCallResult.NETWORK_ERROR -> stringResource(R.string.freeassist_status_network_error, time)
        MemoryCallResult.BAD_ANSWER -> stringResource(R.string.freeassist_status_bad_answer, time)
        MemoryCallResult.BAD_SETTINGS -> stringResource(R.string.freeassist_status_bad_settings, time)
        MemoryCallResult.SAVE_FAILED -> stringResource(R.string.freeassist_status_save_failed, time)
    }
}

@Composable
private fun ProviderPresets(onPick: (MemoryProviderPreset) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MEMORY_PROVIDER_PRESETS.forEach { preset ->
            OutlinedButton(
                onClick = { onPick(preset) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(preset.name)
            }
        }
    }
}

@Composable
private fun MemoryEditor(
    store: FreeAssistMemoryStore,
    onResult: (Boolean) -> Unit,
) {
    var projectPath by remember { mutableStateOf(store.lastProject()) }
    var form by remember { mutableStateOf<MemoryFormState?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RecentProjects(remember { store.recentProjects() }) { picked ->
            projectPath = picked
            form = MemoryFormState(store.load(picked))
        }
        OutlinedTextField(
            value = projectPath,
            onValueChange = {
                projectPath = it
                form = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.freeassist_memory_project)) },
            singleLine = true,
        )
        OutlinedButton(
            onClick = { form = MemoryFormState(store.load(projectPath.trim())) },
            enabled = projectPath.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.freeassist_memory_load))
        }
        form?.let { current ->
            MemoryFields(current)
            Button(
                onClick = { onResult(store.save(projectPath.trim(), current.toMemory())) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.freeassist_memory_save))
            }
        }
    }
}

@Composable
private fun RecentProjects(
    projects: List<String>,
    onPick: (String) -> Unit,
) {
    if (projects.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.freeassist_memory_recent),
            style = MaterialTheme.typography.titleSmall,
        )
        projects.forEach { path ->
            OutlinedButton(
                onClick = { onPick(path) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(path)
            }
        }
    }
}

@Composable
private fun MemoryFields(form: MemoryFormState) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MemoryField(form.currentTask, R.string.freeassist_memory_current_task, 1) { form.currentTask = it }
        MemoryField(form.summary, R.string.freeassist_memory_summary, 4) { form.summary = it }
        MemoryField(form.nextSteps, R.string.freeassist_memory_next_steps, 3) { form.nextSteps = it }
        MemoryField(form.decisions, R.string.freeassist_memory_decisions, 3) { form.decisions = it }
        MemoryField(form.tasks, R.string.freeassist_memory_tasks, 3) { form.tasks = it }
    }
}

@Composable
private fun MemoryField(
    value: String,
    labelRes: Int,
    minLines: Int,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(labelRes)) },
        minLines = minLines,
        maxLines = 12,
    )
}
