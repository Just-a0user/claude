package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * OpenCode providers with a free tier, in the order they are tried. The order is a fixed choice,
 * not a quality measurement. Whether a key is really on a free tier depends on the user's account.
 */
private val FREE_PROVIDERS = listOf("google", "openrouter", "cerebras", "groq", "mistral", "opencode")

/** Providers that also sell models mark the free ones in the model id. */
private val FREE_SUFFIXES = mapOf("openrouter" to ":free", "opencode" to "-free")

private val NOT_CHAT_MODELS = listOf("embed", "whisper", "tts", "guard", "image", "audio")

/** One model for each connected free provider: the one with the largest context window. */
internal fun freeModels(catalog: ProviderCatalog): List<FreeModel> =
    FREE_PROVIDERS
        .filter { it in catalog.connected }
        .mapNotNull { providerId ->
            val models =
                catalog.all
                    .firstOrNull { it.id == providerId }
                    ?.models
                    .orEmpty()
            models.entries
                .filter { (id, model) -> isUsableForChat(providerId, id, model) }
                // On equal size the later id wins, which is usually the newer model.
                .sortedByDescending { it.key }
                .maxByOrNull { it.value.limit?.context ?: 0L }
                ?.let { FreeModel(providerId, it.key, it.value.name) }
        }

private fun isUsableForChat(
    providerId: String,
    modelId: String,
    model: OpenCodeModel,
): Boolean {
    val suffix = FREE_SUFFIXES[providerId]
    if (suffix != null && !modelId.endsWith(suffix)) return false
    // "pro" models often have no free tier.
    if (model.status == "deprecated" || "-pro" in modelId || NOT_CHAT_MODELS.any { modelId.contains(it, ignoreCase = true) }) return false
    val toolCall = (model.capabilities as? JsonObject)?.get("toolcall") as? JsonPrimitive
    // Coding needs tools. Only a definite "no" rules a model out.
    return toolCall?.booleanOrNull != false
}
