package com.codexserver.mobile

import java.io.IOException
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ThreadTitleCheck {
    private fun preview(text: String = "帮我修复对话标题") =
        parseThread(JSONObject().put("id", "thread").put("preview", text))

    @Test fun previewsRemainEligibleRegardlessOfTheirDisplayTextOrShape() {
        listOf<Any>("用户第一句话", JSONObject().put("text", "用户第一句话"),
            org.json.JSONArray().put(JSONObject().put("text", "用户第一句话"))).forEach { value ->
            val row = parseThread(JSONObject().put("id", "thread").put("preview", value))
            assertEquals("用户第一句话", row.title)
            assertTrue(needsGeneratedThreadTitle(row))
        }
        assertTrue(needsGeneratedThreadTitle(preview("")))
        assertFalse(needsGeneratedThreadTitle(null))
    }

    @Test fun explicitNamesAreProtectedEvenWhenTheyEqualThePreviewOrPlaceholder() {
        for (field in listOf("name", "title")) {
            for (name in listOf("用户第一句话", "新对话", "我手动起的名字")) {
                val row = parseThread(JSONObject().put("id", "thread")
                    .put("preview", "用户第一句话").put(field, name))
                assertEquals(name, row.title)
                assertFalse(needsGeneratedThreadTitle(row))
            }
        }
        assertFalse(needsGeneratedThreadTitle(preview(), "手动名称"))
    }

    @Test fun refreshDuringGenerationDoesNotDiscardTheResultOrStartAnotherRequest() = runBlocking {
        val generator = ThreadTitleGenerator()
        var row = preview("")
        var knownName: String? = null
        var creates = 0
        val answer = CompletableDeferred<String>()
        suspend fun attempt() = generator.generate(row.id,
            canWrite = { needsGeneratedThreadTitle(row, knownName) },
            createTitle = { creates++; answer.await() },
            saveTitle = { knownName = it; row = row.withKnownTitle(it) })

        val first = launch(start = CoroutineStart.UNDISPATCHED) { attempt() }
        // A list response arrives while the model is still generating the title.
        row = preview("帮我修复对话标题")
        attempt()
        assertEquals(1, creates)
        answer.complete("修复对话标题")
        first.join()
        assertEquals("修复对话标题", row.title)
        assertFalse(row.titleIsFallback)
        row = preview().withKnownTitle(knownName) // Delayed list/snapshot response.
        assertEquals("修复对话标题", row.title)
        attempt()
        assertEquals(1, creates)
    }

    @Test fun staleExplicitNameFromListAlsoCannotReplaceAnAcknowledgedRename() {
        val old = parseThread(JSONObject().put("id", "thread").put("name", "旧名称"))
        val merged = old.withKnownTitle("新名称")
        assertEquals("新名称", merged.title)
        assertFalse(needsGeneratedThreadTitle(merged))
    }

    @Test fun userRenameWhileGenerationIsPendingWinsWithoutAnAutomaticSave() = runBlocking {
        val generator = ThreadTitleGenerator()
        var row = preview()
        val answer = CompletableDeferred<String>()
        var saves = 0
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            generator.generate(row.id, { needsGeneratedThreadTitle(row) },
                { answer.await() }, { saves++ })
        }
        row = row.withKnownTitle("晚晚的名称")
        answer.complete("模型名称")
        job.join()
        assertEquals(0, saves)
        assertEquals("晚晚的名称", row.title)
    }

    @Test fun losingWriteEligibilitySkipsTheSaveAndStillAllowsRetry() = runBlocking {
        val generator = ThreadTitleGenerator()
        var writable = true
        val answer = CompletableDeferred<String>()
        var saves = 0
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            generator.generate("thread", { writable }, { answer.await() }, { saves++ })
        }
        writable = false
        answer.complete("标题")
        job.join()
        assertEquals(0, saves)
        // A skipped write must also release the in-flight marker.
        writable = true
        generator.generate("thread", { writable }, { "重试标题" }, { saves++ })
        assertEquals(1, saves)
    }

    @Test fun generationFailureAndSaveFailureBothAllowRetry() = runBlocking {
        for (failOnSave in listOf(false, true)) {
            val generator = ThreadTitleGenerator()
            try {
                generator.generate("thread", { true },
                    { if (!failOnSave) throw IOException("generation failed") else "标题" },
                    { throw IOException("save failed") })
                fail("Failure must propagate to diagnostics")
            } catch (_: IOException) { }
            var saved = ""
            generator.generate("thread", { true }, { "重试标题" }, { saved = it })
            assertEquals("重试标题", saved)
        }
    }

    @Test fun cancellationReleasesTheInFlightMarker() = runBlocking {
        val generator = ThreadTitleGenerator()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            generator.generate("thread", { true }, { awaitCancellation() }, { fail("Cancelled request saved") })
        }
        job.cancelAndJoin()
        var saved = ""
        generator.generate("thread", { true }, { "重连后的标题" }, { saved = it })
        assertEquals("重连后的标题", saved)
    }
}
