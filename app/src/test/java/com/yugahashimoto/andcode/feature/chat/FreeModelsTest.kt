package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeModelLimit
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreeModelsTest {
    private fun provider(
        id: String,
        vararg models: Pair<String, Long>,
    ) = OpenCodeProvider(
        id = id,
        models =
            models.associate { (model, context) ->
                model to OpenCodeModel(id = model, limit = OpenCodeModelLimit(context = context))
            },
    )

    @Test
    fun `one free model per connected provider in the fixed order`() {
        val catalog =
            ProviderCatalog(
                all =
                    listOf(
                        provider("openrouter", "paid" to 900L, "small:free" to 10L),
                        provider("groq", "a" to 10L, "b" to 20L, "whisper" to 99L),
                        provider("google", "g" to 5L),
                        provider("anthropic", "claude" to 100L),
                    ),
                connected = listOf("groq", "openrouter", "anthropic"),
            )
        assertEquals(
            listOf("openrouter/small:free", "groq/b"),
            freeModels(catalog).map { "${it.providerId}/${it.modelId}" },
        )
    }

    @Test
    fun `a limited provider is not picked again within the hour`() {
        val switch = AutoSwitch { 0L }
        val google = FreeModel("google", "g", "G")
        val groq = FreeModel("groq", "q", "Q")
        assertEquals(groq, switch.nextModelAfterLimit("google", listOf(google, groq)))
        assertNull(switch.nextModelAfterLimit("groq", listOf(google, groq)))
    }
}
