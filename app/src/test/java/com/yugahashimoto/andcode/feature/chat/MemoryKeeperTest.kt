package com.yugahashimoto.andcode.feature.chat

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val messages =
        (1..4).map { ChatMessage(id = "$it", isUser = true, parts = listOf(ChatPart.Text("p$it", "m$it"))) }

    @Test
    fun `without a key or with a plain http address nothing happens`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        val off = MemoryKeeper(store, { MemoryModelConfig("https://example.invalid", "m", "") })
        assertFalse(off.update("/p", messages))
        assertFalse(MemoryModelConfig("http://example.invalid", "m", "k").isUsable)
        assertEquals(FreeAssistMemory(), store.load("/p"))
    }

    private fun fakeClient(
        code: Int,
        body: String,
        calls: MutableList<String> = mutableListOf(),
    ): OkHttpClient =
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                calls += chain.request().url.toString()
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("x")
                    .header("Retry-After", "120")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()

    private val config = { MemoryModelConfig("https://example.invalid/v1/", "m", "k") }

    @Test
    fun `a good answer is saved and the same messages are not sent twice`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        val calls = mutableListOf<String>()
        val reply = """{"choices":[{"message":{"content":"{\"summary\":\"done\"}"}}]}"""
        val keeper = MemoryKeeper(store, config, fakeClient(200, reply, calls))
        assertTrue(keeper.update("/p", messages))
        assertEquals("done", store.load("/p").summary)
        assertFalse(keeper.update("/p", messages))
        assertEquals(listOf("https://example.invalid/v1/chat/completions"), calls)
    }

    @Test
    fun `a rate limit is respected until retry after has passed`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        val calls = mutableListOf<String>()
        var time = 0L
        val keeper = MemoryKeeper(store, config, fakeClient(429, "", calls), now = { time })
        assertFalse(keeper.update("/p", messages))
        time = 119_000L
        assertFalse(keeper.update("/p", messages))
        assertEquals(1, calls.size)
        time = 121_000L
        assertFalse(keeper.update("/p", messages))
        assertEquals(2, calls.size)
        assertEquals(
            MemoryModelStatus(MemoryCallResult.RATE_LIMITED, at = 121_000L, retryAt = 241_000L),
            store.loadStatus(),
        )
    }

    @Test
    fun `a rate limit does not hold back another account`() {
        val calls = mutableListOf<String>()
        var key = "a"
        val keeper =
            MemoryKeeper(
                FreeAssistMemoryStore(folder.newFolder()),
                { MemoryModelConfig("https://example.invalid/v1", "m", key) },
                fakeClient(429, "", calls),
                now = { 0L },
            )
        keeper.update("/p", messages)
        key = "b"
        keeper.update("/p", messages)
        key = "a"
        keeper.update("/p", messages)
        assertEquals(2, calls.size)
    }

    @Test
    fun `the status says how the last call ended`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        MemoryKeeper(store, config, fakeClient(401, ""), now = { 5L }).update("/p", messages)
        assertEquals(MemoryModelStatus(MemoryCallResult.HTTP_ERROR, at = 5L, httpCode = 401), store.loadStatus())
        MemoryKeeper(store, config, fakeClient(200, "not json"), now = { 6L }).update("/p", messages)
        assertEquals(MemoryModelStatus(MemoryCallResult.BAD_ANSWER, at = 6L), store.loadStatus())
        store.clearStatus()
        assertEquals(null, store.loadStatus())
    }

    @Test
    fun `last project is remembered`() {
        val store = FreeAssistMemoryStore(folder.newFolder())
        assertEquals("", store.lastProject())
        store.rememberProject("/work/app")
        store.rememberProject("/work/web")
        store.rememberProject("/work/app")
        assertEquals("/work/app", store.lastProject())
        assertEquals(listOf("/work/app", "/work/web"), store.recentProjects())
    }
}
