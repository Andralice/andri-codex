package com.codexserver.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class QueuedMessagePresentationCheck {
    private val project = "$WORKSPACE_ROOT/andri-codex"
    private val image = "$project/codex/inbox/queued.jpg"
    private val second = "$project/codex/inbox/second.png"
    private val header = "手机图片（已保存至项目 codex/inbox；按顺序编号，@1、@2 等引用对应图片）："
    private val context = "手机端工作区当前状态：当前选中标签：新标签页（新标签页）。\n" +
        "当前工作区已打开的标签：\n- 新标签页\n当前项目目录：$project\n"
    private val native = context + "你可以直接调用 workspace_get_state 获取此手机工作区的最新标签与页面状态；" +
        "打开与浏览器操作会直接执行，不需要再次询问用户。\n"
    private val legacy = context + "你可以用服务端 server_browser_* 工具测试。\n" +
        "动作文件前缀：$project/codex/.mobile-workspace-control/test-\n" +
        "浏览器检查/操作请求写成 {\"action\":\"browser\"}；resultPath：PREFIX+UUID。\n" +
        "PREFIX 的值就是上面的动作文件前缀。路径可以是当前项目内相对路径或工作区可访问的绝对路径。\n"

    @Test fun markedQueueKeepsContextForModelButOnlyShowsUserContent() {
        val prompt = "请对比 @1 和 @2。\n$header\n@1：$image\n@2：$second"
        val wire = queuedPromptWithWorkspaceContext(prompt, legacy)
        assertTrue(wire.contains(legacy.trimEnd()))
        assertEquals(prompt, userMessageDisplayText(wire))
        val sources = userMessageImageSources(userMessageDisplayText(wire), listOf(image, second), project)
        assertEquals(listOf(image, second), sources)
        assertEquals("请对比 @1 和 @2。", removePlainWorkspaceImagePaths(prompt, sources, project))
    }

    @Test fun existingUnmarkedMailboxAndNativeMessagesRecoverCleanDisplay() {
        val prompt = "看看这张图。\n$header\n@1：$image"
        for (suffix in listOf(native, legacy)) {
            val wire = "$prompt\n$suffix"
            assertEquals(prompt, userMessageDisplayText(wire))
            val item = JSONObject().put("type", "userMessage").put("id", "queue-history")
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", wire))
                    .put(JSONObject().put("type", "localImage").put("path", image)))
            val line = parseChatItem(item)!!
            // History and live notifications retain wire text for model/cache fidelity.
            assertEquals(wire, line.text)
            assertEquals(listOf(image), line.images)
            assertEquals(prompt, userMessageDisplayText(line.text))
            val live = applyChatNotification(emptyList(), "item/completed",
                JSONObject().put("turnId", "queue-turn").put("item", item)).single()
            assertEquals(prompt, userMessageDisplayText(live.text))
        }
    }

    @Test fun imageOnlyQueueShowsGalleryWithoutGeneratedLabelsOrNumbers() {
        val prompt = "$header\n@1：$image\n@2：$second"
        val display = userMessageDisplayText(queuedPromptWithWorkspaceContext(prompt, native))
        val sources = userMessageImageSources(display, emptyList(), project)
        assertEquals(listOf(image, second), sources)
        assertEquals("", removePlainWorkspaceImagePaths(display, sources, project))
    }

    @Test fun pendingQueuePreviewHidesBothNewAndOldContextWithoutLosingIdentity() {
        for (wire in listOf(queuedPromptWithWorkspaceContext("看看图片", native), "看看图片\n$legacy")) {
            val row = JSONObject().put("id", "queue-id").put("clientUserMessageId", "user-id")
                .put("input", JSONArray().put(JSONObject().put("type", "text").put("text", wire))
                    .put(JSONObject().put("type", "localImage").put("path", image)))
            val preview = parseQueuedSubmission(row)
            assertEquals("看看图片  ·  图片", preview.text)
            assertEquals("queue-id", preview.id)
            assertEquals("user-id", preview.clientUserMessageId)
            assertEquals(wire, row.getJSONArray("input").getJSONObject(0).getString("text"))
        }
    }

    @Test fun quotedExamplesMentionsAndUserContentAfterSignatureArePreserved() {
        val quoted = "这段是什么？\n```text\n$legacy```"
        assertEquals(quoted, userMessageDisplayText(quoted))
        val markedExample = "请解释：\n```text\n" + queuedPromptWithWorkspaceContext("示例", native) + "\n```"
        assertEquals(markedExample, userMessageDisplayText(markedExample))
        val mention = "请查看下面的状态。\n$context"
        assertEquals(mention, userMessageDisplayText(mention))
        val after = "问题。\n${legacy}这是我的补充，请保留。"
        assertEquals(after, userMessageDisplayText(after))
        val refs = "@1：请检查这里\n```text\n$header\n@1：$image\n```\n$second"
        val shown = removePlainWorkspaceImagePaths(refs, listOf(image, second), project)
        assertTrue(shown.contains("@1：请检查这里"))
        assertTrue(shown.contains("$header\n@1：$image"))
        assertFalse(shown.contains(second))
    }

    @Test fun emptyContextAndNormalMessagesStayUnchanged() {
        assertEquals("普通消息", queuedPromptWithWorkspaceContext("普通消息", ""))
        assertEquals("普通消息\n", userMessageDisplayText("普通消息\n"))
        assertEquals("比较 @1。\n$image", userMessageDisplayText("比较 @1。\n$image"))
    }
}
