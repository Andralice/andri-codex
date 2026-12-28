package com.codexserver.mobile

import android.app.Application
import android.net.Uri
import android.content.ContentValues
import android.provider.MediaStore
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import androidx.work.WorkInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import android.util.Base64
import com.jcraft.jsch.KeyPair
import com.jcraft.jsch.JSch

data class ImageAttachment(val dataUrl: String, val label: String)
data class IncomingImage(val bytes: ByteArray, val mimeType: String, val label: String)
data class VideoAttachment(val file: File, val label: String, val sizeBytes: Long)
data class SharedFileAttachment(val file: File, val label: String, val sizeBytes: Long, val mimeType: String)
data class ContextReference(val id: String, val label: String, val prompt: String)
internal data class WorkspaceOpenRequest(val id: String, val threadId: String, val target: String, val baseDirectory: String)
internal data class WorkspaceBrowserRequest(val id: String, val threadId: String, val action: String,
    val arguments: JSONObject, val resultPath: String = "", val project: String = "")
data class QueuedTask(val id: String, val clientUserMessageId: String, val prompt: String,
    val autoStartAllowed: Boolean = false)

class MobileViewModel(application: Application) : AndroidViewModel(application) {
    private data class BufferedAgentDelta(val turnId: String, val text: StringBuilder, var origin: JSONObject? = null)

    companion object {
        const val UPDATE_MANIFEST = "latest.json"
        const val PENDING_SHARED_FILES = "__pending_shared_files__"
        const val RECENT_THREAD_PRELOAD_LIMIT = 5
        val FALLBACK_MODELS = listOf("gpt-6-luna", "gpt-6.1-sol")
    }
    private val authApi = AuthApi(application)
    internal var authUser by mutableStateOf<AuthUser?>(null)
        private set
    internal var authProfiles by mutableStateOf<List<ServerProfile>>(emptyList())
        private set
    internal var managedMembers by mutableStateOf<List<ManagedMember>>(emptyList())
        private set
    internal var managedMembersBusy by mutableStateOf(false)
        private set
    var authLoading by mutableStateOf(true)
        private set
    var authBusy by mutableStateOf(false)
        private set
    var authError by mutableStateOf("")
        private set
    var selectedProfileId by mutableStateOf("")
        private set
    val authenticated: Boolean get() = authUser != null
    internal val canRetryAuthentication: Boolean get() = authApi.hasRefreshToken()
    internal val selectedProfile: ServerProfile? get() = authProfiles.firstOrNull { it.id == selectedProfileId }
    private val settings = application.getSharedPreferences("connection", 0)
    private val updateReminders = UpdateReminderPolicy(
        read = { settings.getStringSet("update.remindedVersions", emptySet()).orEmpty().toSet() },
        write = { settings.edit().putStringSet("update.remindedVersions", it).apply() }
    )
    fun shouldRemindUpdate(info: UpdateInfo): Boolean = updateReminders.shouldRemind(info.versionCode)
    fun markUpdateReminded(info: UpdateInfo) = updateReminders.markReminded(info.versionCode)
    internal var dotBridgeGrants by mutableStateOf<List<DotBridgeGrant>>(emptyList())
        private set
    internal var activeDotBridgeGrant by mutableStateOf<DotBridgeGrant?>(null)
        private set
    internal var dotBridgeMessage by mutableStateOf("")
        private set
    internal var dotBridgeForeground by mutableStateOf(false)
    internal var dotBridgeBusy by mutableStateOf(false)
        private set
    internal var dotBridgeNavigation by mutableStateOf<DotBridgeNavigation?>(null)
        private set
    private var dotBridgeNavigationCompletion: CompletableDeferred<Boolean>? = null

    internal fun loadDotBridgeGrants() = dotBridgeSettingsOperation {
        dotBridgeGrants = authApi.listDotBridgeGrants()
    }

    internal fun pairDotBridge(code: String) = dotBridgeSettingsOperation {
        val profile = selectedProfileId
        val account = authUser?.id
        require(profile.isNotBlank() && code.matches(Regex("[a-f0-9]{64}")))
        val grant = authApi.createDotBridgeGrant(profile, code)
        if (account != authUser?.id || profile != selectedProfileId) {
            authApi.revokeDotBridgeGrant(grant.id)
            return@dotBridgeSettingsOperation
        }
        dotBridgeGrants = authApi.listDotBridgeGrants()
        activeDotBridgeGrant = grant
        dotBridgeMessage = "已启用此服务器的联动授权"
    }

    internal fun resumeDotBridge(grant: DotBridgeGrant) {
        if (authUser?.isOwner == true && grant.profileId == selectedProfileId && grant in dotBridgeGrants) {
            activeDotBridgeGrant = grant
            dotBridgeMessage = "已启用此服务器的联动授权"
        }
    }

    internal fun pauseDotBridge() {
        activeDotBridgeGrant = null
        dotBridgeNavigationCompletion?.complete(false)
        dotBridgeNavigation = null
        dotBridgeMessage = "已暂停手机处理联动请求"
    }

    internal fun revokeDotBridge(grant: DotBridgeGrant) = dotBridgeSettingsOperation {
        if (activeDotBridgeGrant?.id == grant.id) pauseDotBridge()
        authApi.revokeDotBridgeGrant(grant.id)
        dotBridgeGrants = authApi.listDotBridgeGrants()
        dotBridgeMessage = "授权已撤销"
    }

    private fun dotBridgeSettingsOperation(block: suspend () -> Unit) {
        if (authUser?.isOwner != true || dotBridgeBusy) return
        dotBridgeBusy = true
        dotBridgeMessage = ""
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { dotBridgeMessage = "联动接口暂不可用，请核对连接和服务端版本" }
            finally { dotBridgeBusy = false }
        }
    }

    private fun bridgeCurrent(grant: DotBridgeGrant): Boolean = authUser?.isOwner == true &&
        connected && dotBridgeForeground && activeDotBridgeGrant?.id == grant.id && selectedProfileId == grant.profileId

    // Called only while the Andri activity is foregrounded. Cancellation or a
    // lost claim response never causes a command to be delivered twice.
    internal suspend fun pollDotBridge(grant: DotBridgeGrant) {
        while (bridgeCurrent(grant)) {
            try {
                val command = authApi.claimDotBridgeCommand(grant)
                if (command != null && bridgeCurrent(grant)) {
                    val outcome = try { handleDotBridgeCommand(grant, command) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { bridgeRejected("无法核对当前服务器的会话或页面") }
                    if (bridgeCurrent(grant)) authApi.completeDotBridgeCommand(grant, command, outcome.state, outcome.result)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is AuthHttpException && e.statusCode in setOf(401, 403)) {
                    pauseDotBridge()
                    dotBridgeMessage = "联动授权已失效，请重新授权"
                    return
                }
                dotBridgeMessage = "联动暂时不可用；已领取的请求不自动重发"
                delay(10_000)
            }
            delay(3_000)
        }
    }

    internal fun finishDotBridgeNavigation(id: String, visible: Boolean) {
        if (dotBridgeNavigation?.id != id) return
        dotBridgeNavigationCompletion?.complete(visible)
        dotBridgeNavigation = null
    }

    private suspend fun handleDotBridgeCommand(grant: DotBridgeGrant, command: JSONObject): DotBridgeResult {
        if (!bridgeCurrent(grant)) return bridgeRejected("服务器连接已变化")
        val expiresAt = command.optLong("expiresAt")
        if (expiresAt <= System.currentTimeMillis() / 1000L) return bridgeRejected("联动请求已过期")
        val params = command.optJSONObject("params") ?: return bridgeRejected("参数无效")
        val threadId = params.optString("threadId")
        val connection = client ?: return bridgeRejected("服务器未连接")
        val action = command.optString("action")
        // Read from the active SSH server rather than the UI cache to avoid
        // leaking a just-disconnected profile's cached threads.
        val snapshot = if (threadId.isNotBlank()) connection.readThread(threadId) else null
        requireCurrent(connection)
        if (!bridgeCurrent(grant) || expiresAt <= System.currentTimeMillis() / 1000L)
            return bridgeRejected("服务器连接已变化或联动请求已过期")
        val row = snapshot?.optJSONObject("thread")
        val target = row?.let { parseThread(it, snapshot?.text("model").orEmpty()) }
            ?.takeIf { it.id == threadId && it.serverRole != "manager" && it.id != knownManagerThreadId }
        return when (action) {
            "list_threads" -> {
                val listed = connection.listThreads(firstPageOnly = true)
                requireCurrent(connection)
                if (!bridgeCurrent(grant)) return bridgeRejected("服务器连接已变化")
                val rows = listed.filter { it.serverRole != "manager" && it.id != knownManagerThreadId }
                    .map { thread -> JSONObject().put("id", thread.id).put("title", thread.title.take(100))
                        .put("running", thread.running).put("turnId", thread.turnId) }
                bridgeSuccess(JSONObject().put("profileId", grant.profileId)
                    .put("observedAt", System.currentTimeMillis()).put("threads", JSONArray(rows))
                    .put("firstPageOnly", true))
            }
            "read_thread" -> {
                if (target == null || row == null) return bridgeRejected("当前服务器没有该会话")
                val rows = parseMessages(row).filter { it.role in setOf("user", "assistant") && it.text.isNotBlank() }
                    .takeLast(8).map { line -> JSONObject().put("role", line.role)
                        .put("text", line.text.take(800)).put("truncated", line.text.length > 800)
                        .put("turnId", line.turnId) }
                bridgeSuccess(JSONObject().put("profileId", grant.profileId).put("threadId", threadId)
                    .put("running", target.running).put("observedAt", System.currentTimeMillis())
                    .put("messages", JSONArray(rows)).put("boundedSnapshot", true))
            }
            "send_message" -> {
                if (target == null) return bridgeRejected("当前服务器没有该会话")
                submitDotBridgeMessage(grant, target, params.optString("text"), expiresAt)
            }
            "open_page" -> {
                val page = params.optString("page")
                if (page !in setOf("chat", "workspace", "threads") ||
                    (page != "threads" && target == null)) return bridgeRejected("页面或会话不在允许范围")
                if (page == "threads") { closeManagerPage(); back() }
                else {
                    if (target != null) upsert(target)
                    if (activeId != threadId) openThread(threadId)
                }
                val request = DotBridgeNavigation(command.getString("id"), page, threadId)
                val completion = CompletableDeferred<Boolean>()
                dotBridgeNavigationCompletion = completion
                dotBridgeNavigation = request
                try {
                    val visible = kotlinx.coroutines.withTimeoutOrNull(10_000) { completion.await() }
                    if (visible == true) bridgeSuccess(JSONObject().put("page", page).put("threadId", threadId))
                    else bridgeUnknown("未确认页面已显示")
                } finally {
                    if (dotBridgeNavigationCompletion === completion) {
                        dotBridgeNavigationCompletion = null
                        dotBridgeNavigation = null
                    }
                }
            }
            else -> bridgeRejected("不支持的联动操作")
        }
    }

    /** Submit a text-only turn without stealing or clearing the user's composer draft.
     * Existing queue and approval settings remain authoritative. Never auto-retry. */
    private suspend fun submitDotBridgeMessage(grant: DotBridgeGrant, thread: CodexThread, prompt: String, expiresAt: Long): DotBridgeResult {
        val id = thread.id
        if (!bridgeCurrent(grant) || thread.running || !canSendToThread(id) || prompt.isBlank() || prompt.toByteArray().size > 8192 ||
            id in running || id in sending || id in queueSubmitting || queuedTasks[id].orEmpty().isNotEmpty() ||
            requests.any { it.optJSONObject("params")?.text("threadId") == id }) {
            return bridgeRejected("会话未就绪、正在执行或等待处理；请稍后核对后再提交")
        }
        val connection = client ?: return bridgeRejected("服务器未连接")
        val serverQueue = connection.listQueuedSubmissions(id)
        requireCurrent(connection)
        if (!bridgeCurrent(grant) || expiresAt <= System.currentTimeMillis() / 1000L || serverQueue.isNotEmpty() || id in running || id in sending || id in queueSubmitting)
            return bridgeRejected("已有执行或排队任务，请先核对")
        val options = threadExecution[id] ?: savedExecution(id) ?: currentExecution
        val selectedModel = settings.getString("thread.$id.nextModel", null) ?: thread.model.ifBlank { model }
        sending += id
        mobileTurnStartedDuringSend.remove(id)
        startingComposers += id
        val revision = threadReads.revision(id)
        return try {
            val turnId = connection.sendTurn(id, selectedModel, prompt, options = options)
            requireCurrent(connection)
            if (turnId.isBlank()) bridgeUnknown("服务器未返回回合编号，请先核实状态")
            else {
                executionApplied(id, options)
                localEmptyThreads.remove(id)
                settings.edit().remove("thread.$id.localEmpty").apply()
                confirmStartedTurn(id, turnId, revision)
                promoteThread(id)
                TaskRecoveryScheduler.enqueue(getApplication(), id, options.cwd)
                bridgeSuccess(JSONObject().put("threadId", id).put("turnId", turnId).put("accepted", true))
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            // A lost response is not a rejected turn. The bridge records unknown
            // instead of issuing another potentially billable turn.
            bridgeUnknown("请求结果待核实；不会自动重发")
        } finally {
            if (client === connection) {
                sending.remove(id)
                mobileTurnStartedDuringSend.remove(id)
                startingComposers.remove(id)
            }
        }
    }

    private val workspaceUiStates = mutableMapOf<String, MutableState<WorkspaceSessionState>>()
    private val workspaceTerminalStates = mutableStateMapOf<String, WorkspaceTerminalState>()
    private val workspaceControlJobs = mutableMapOf<String, Job>()
    private val workspaceOpenCompletions = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val workspaceBrowserCompletions = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
    internal var workspaceBrowserRequests by mutableStateOf<List<WorkspaceBrowserRequest>>(emptyList())
        private set
    internal var workspaceOpenRequests by mutableStateOf<List<WorkspaceOpenRequest>>(emptyList())
        private set

    internal fun consumeWorkspaceOpenRequest(requestId: String) {
        workspaceOpenRequests = workspaceOpenRequests.filterNot { it.id == requestId }
    }

    private fun workspaceApplicationContext(
        id: String,
        project: String,
        mailboxPrefix: String?,
        includeActionInstructions: Boolean = true
    ): JSONObject {
        val session = workspaceUiFor(id, project)
        val tab = session.activeTab
        val location = tab?.let { active -> when (active.kind) {
            0 -> active.location.ifBlank { session.directory }
            2 -> active.location
            3 -> active.location
            5 -> active.previews.lastOrNull() ?: active.location
            6 -> session.directory
            else -> active.location
        } }.orEmpty()
        val page = if (tab == null) "工作区尚未打开过标签页。" else buildString {
            append("当前选中标签：${tab.title}（${workspaceTabTitle(tab.kind)}）。")
            if (location.isNotBlank()) append("当前页面路径或网址：$location。")
            if (tab.kind == 0 && location.isNotBlank()) append("当前文件目录：$location。")
        }
        val value = buildString {
            appendLine("手机端工作区当前状态：$page")
            if (session.tabs.isNotEmpty()) {
                appendLine("当前工作区已打开的标签：")
                session.tabs.forEach { openTab ->
                    val openLocation = when (openTab.kind) {
                        0 -> openTab.location.ifBlank { session.directory }
                        2, 3 -> openTab.location
                        5 -> openTab.previews.lastOrNull() ?: openTab.location
                        6 -> session.directory
                        else -> openTab.location
                    }
                    appendLine("- ${openTab.title}（${workspaceTabTitle(openTab.kind)}）${if (openTab.id == tab?.id) "；当前选中" else ""}" +
                        if (openLocation.isNotBlank()) "：$openLocation" else "")
                }
            }
            appendLine("当前项目目录：$project")
            appendLine(INLINE_PAGE_INSTRUCTIONS)
            if (includeActionInstructions && hasNativeWorkspaceTools(id)) {
                appendLine("你可以直接调用 workspace_get_state 获取此手机工作区的最新标签与页面状态；调用 workspace_open 可打开文件、目录或网页。若要测试此 Codex 服务器上的前端（包括服务器 localhost），优先用 server_browser_open、server_browser_inspect、server_browser_click/fill/press/scroll、server_browser_screenshot 等服务端浏览器工具；它们不依赖手机 WebView。workspace_browser 用于测试手机工作区 WebView 中的网页。打开与浏览器操作会直接执行，不需要再次询问用户。")
            } else if (includeActionInstructions && mailboxPrefix != null) {
                appendLine("你可以用服务端 server_browser_* 工具测试此 Codex 服务器上的前端，包括服务器 localhost；不依赖手机 WebView。也可以控制手机工作区打开页面并检查网页，旧对话的手机动作通过现有 shell 工具写入动作文件，由手机执行并回传结果：")
                appendLine("动作文件前缀：$mailboxPrefix")
                appendLine("每个目标使用一个新 UUID 文件，文件名为此前缀加 UUID 再加 .json，内容为 {\"target\":\"目标路径或 http/https 网址\"}。动作完成会自动删除该文件。")
                val encodedPrefix = android.util.Base64.encodeToString(mailboxPrefix.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                appendLine("命令模板：python3 -c 'import base64,json,pathlib,uuid; p=base64.b64decode(\"$encodedPrefix\").decode(); pathlib.Path(p+str(uuid.uuid4())+\".json\").write_text(json.dumps({\"target\":\"/path/to/page\"}))'")
                appendLine("浏览器检查/操作请求写成 {\"action\":\"browser\",\"browser\":{\"action\":\"inspect\"},\"resultPath\":PREFIX+UUID+\".result.json\"}；action 支持 inspect、screenshot、click、fill、press、scroll、refresh、back。click 可给 selector 或 text；fill 给 selector/value；press 给 selector/key；scroll 可给 deltaY/selector。先用 workspace 网页标签打开 URL。写请求后可轮询 resultPath（最多等 60 秒）读取 JSON 结果。")
                appendLine("PREFIX 的值就是上面的动作文件前缀。只有在确实需要用户查看页面或执行网页测试时才调用；可连续打开多个目标。路径可以是当前项目内相对路径或工作区可访问的绝对路径。")
            }
        }
        return JSONObject().put("andri-mobile-workspace", JSONObject()
            .put("kind", "application").put("value", value))
    }

    private fun hasNativeWorkspaceTools(id: String): Boolean = settings.getBoolean("thread.$id.workspaceTools", false)

    private fun workspaceDynamicTools(): JSONArray {
        val getState = JSONObject()
            .put("type", "function").put("name", "workspace_get_state")
            .put("description", "读取用户在 Andri 手机上的工作区标签、当前选中页面和路径或网址。")
            .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject())
                .put("additionalProperties", false))
        val open = JSONObject()
            .put("type", "function").put("name", "workspace_open")
            .put("description", "在用户的 Andri 手机工作区新开标签并打开文件、目录或网页。用户需要查看某个页面时使用；多次调用会创建多个标签。")
            .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject()
                .put("target", JSONObject().put("type", "string")
                    .put("description", "工作区文件路径、目录路径或 HTTP(S) 网址；相对路径按当前项目目录解析。")))
                .put("required", JSONArray().put("target")).put("additionalProperties", false))
        val browser = JSONObject()
            .put("type", "function").put("name", "workspace_browser")
            .put("description", "检查并操作 Andri 手机工作区 WebView 中打开的网页。可读取标题、地址、正文、控件、Console/HTTP 错误并截图，也可点击、填写表单、按键、滚动、刷新或返回。网页必须先用 workspace_open 打开。注意这是手机内嵌浏览器，不是电脑 Chrome DevTools 标签；localhost 指手机本机，电脑开发服务器需使用手机可访问的局域网地址，并让服务监听 0.0.0.0。")
            .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject()
                .put("action", JSONObject().put("type", "string").put("enum", JSONArray().put("inspect").put("screenshot").put("click").put("fill").put("press").put("scroll").put("refresh").put("back")))
                .put("selector", JSONObject().put("type", "string").put("description", "CSS 选择器；click/fill/press 可用。"))
                .put("text", JSONObject().put("type", "string").put("description", "按可见文本查找要点击的按钮或链接。"))
                .put("value", JSONObject().put("type", "string").put("description", "fill 要输入的值。"))
                .put("key", JSONObject().put("type", "string").put("description", "要按下的键，例如 Enter、Tab、Escape。"))
                .put("deltaY", JSONObject().put("type", "integer").put("description", "scroll 的垂直滚动量，正数向下。")))
                .put("required", JSONArray().put("action")).put("additionalProperties", false))
        return JSONArray().put(getState).put(open).put(browser)
    }

    internal fun completeWorkspaceOpenRequest(requestId: String, opened: Boolean) {
        workspaceOpenCompletions.remove(requestId)?.complete(opened)
    }

    internal fun resolveWorkspaceBrowserRequest(requestId: String, result: JSONObject) {
        val request = workspaceBrowserRequests.firstOrNull { it.id == requestId } ?: return
        workspaceBrowserCompletions.remove(requestId)?.complete(result)
        workspaceBrowserRequests = workspaceBrowserRequests.filterNot { it.id == requestId }
        if (request.resultPath.isNotBlank()) {
            val connection = client ?: return
            val project = request.project.ifBlank { executionFor(request.threadId).cwd }
            viewModelScope.launch {
                runCatching { connection.writeWorkspaceActionResult(project, request.resultPath, result.toString()) }
                    .onFailure { recordChatDiagnostic("workspace_control.result_write_failed", request.threadId, "",
                        JSONObject().put("reason", it.message.orEmpty().take(160))) }
            }
        }
    }

    private fun watchWorkspaceActions(
        id: String,
        connection: SshCodexClient,
        project: String,
        mailboxPrefix: String,
        queuedTaskId: String? = null
    ) {
        workspaceControlJobs.remove(id)?.cancel()
        workspaceControlJobs[id] = viewModelScope.launch {
            try {
                var failures = 0
                while (client === connection && (id in running || id in sending || id in startingComposers || id in queueSubmitting)) {
                    try {
                        val requests = connection.consumeWorkspaceActionMailbox(project, mailboxPrefix)
                        failures = 0
                        requests.forEach { value ->
                            val payload = runCatching { JSONObject(value) }.getOrNull() ?: return@forEach
                            val rawTarget = payload.optString("target").trim()
                            val target = rawTarget.takeIf { it.isNotBlank() }?.let { workspacePreviewTarget(it, project) }
                            if (target != null) {
                                workspaceOpenRequests = workspaceOpenRequests + WorkspaceOpenRequest(
                                    java.util.UUID.randomUUID().toString(), id, target.navigationLink, target.linkBase)
                            }
                            if (payload.optString("action") == "browser") {
                                val browser = payload.optJSONObject("browser") ?: JSONObject()
                                val action = browser.optString("action")
                                val resultPath = payload.optString("resultPath")
                                if (action in setOf("inspect", "screenshot", "click", "fill", "press", "scroll", "refresh", "back") &&
                                    resultPath.startsWith(mailboxPrefix) && resultPath.removePrefix(mailboxPrefix).matches(Regex("[a-f0-9-]{36}\\.result\\.json"))) {
                                    workspaceBrowserRequests = workspaceBrowserRequests + WorkspaceBrowserRequest(
                                        resultPath.removePrefix(mailboxPrefix).removeSuffix(".result.json"), id, action, browser, resultPath, project)
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failures++
                        if (failures >= 4) break
                    }
                    delay(900)
                }
            } finally {
                runCatching { connection.removeWorkspaceActionMailbox(project, mailboxPrefix) }
                queuedTaskId?.let { settings.edit().remove("queue.$it.workspaceMailbox").apply() }
                if (workspaceControlJobs[id] === kotlinx.coroutines.currentCoroutineContext()[Job])
                    workspaceControlJobs.remove(id)
            }
        }
    }

    internal fun workspaceUiFor(id: String?, project: String? = null): WorkspaceSessionState {
        if (id == null) return WorkspaceSessionState()
        val key = workspaceSessionKey(id, project ?: executionFor(id).cwd)
        return workspaceUiStates.getOrPut(key) {
            mutableStateOf(WorkspaceSessionState.decode(settings.getString("workspace.$key.ui", "").orEmpty()))
        }.value
    }
    internal fun updateWorkspaceUi(id: String?, project: String? = null, change: (WorkspaceSessionState) -> WorkspaceSessionState) {
        if (id == null) return
        val old = workspaceUiFor(id, project)
        val next = change(old)
        if (next == old) return
        val key = workspaceSessionKey(id, project ?: executionFor(id).cwd)
        workspaceUiStates.getValue(key).value = next
        settings.edit().putString("workspace.$key.ui", next.encode()).apply()
    }
    internal fun workspaceTerminalFor(tabId: String): WorkspaceTerminalState =
        workspaceTerminalStates[tabId] ?: WorkspaceTerminalState()

    internal fun runWorkspaceCommand(tabId: String, path: String, command: String) {
        val connection = client ?: run {
            workspaceTerminalStates[tabId] = workspaceTerminalFor(tabId).copy(error = "请先连接服务器。")
            return
        }
        val cleaned = command.trim()
        if (cleaned.isBlank() || workspaceTerminalFor(tabId).running) return
        val previous = workspaceTerminalFor(tabId)
        workspaceTerminalStates[tabId] = previous.copy(
            output = (previous.output + "\n$ $cleaned\n").takeLast(32_000), running = true, error = "")
        viewModelScope.launch {
            try {
                val result = connection.executeWorkspaceCommand(path, cleaned)
                requireCurrent(connection)
                val exit = if (result.exitCode == 0) "" else "\n[退出码 ${result.exitCode}]\n"
                val output = result.stdout + result.stderr + exit
                workspaceTerminalStates[tabId] = workspaceTerminalFor(tabId).copy(
                    output = (workspaceTerminalFor(tabId).output + output).takeLast(32_000), running = false)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                workspaceTerminalStates[tabId] = workspaceTerminalFor(tabId).copy(
                    output = (workspaceTerminalFor(tabId).output + "\n${error.message ?: "命令执行失败"}\n").takeLast(32_000),
                    running = false, error = error.message.orEmpty())
            }
        }
    }

    internal fun clearWorkspaceTerminal(tabId: String) {
        if (workspaceTerminalFor(tabId).running) return
        workspaceTerminalStates[tabId] = WorkspaceTerminalState()
    }
    private val gitHistories = mutableStateMapOf<String, GitHistoryState>()
    private val gitCommitDiffs = mutableStateMapOf<String, GitCommitDiffState>()
    private val gitHistoryGenerations = mutableMapOf<String, Int>()
    private val gitCommitGenerations = mutableMapOf<String, Int>()
    internal fun gitHistoryFor(path: String): GitHistoryState = gitHistories[path] ?: GitHistoryState()
    internal fun gitCommitDiffFor(path: String, revision: String): GitCommitDiffState = gitCommitDiffs["$path:$revision"] ?: GitCommitDiffState()
    internal fun loadGitHistory(path: String, refresh: Boolean = false, more: Boolean = false) {
        val connection = client ?: return
        val previous = gitHistoryFor(path)
        if (previous.busy || (!refresh && !more && previous.loaded) || (more && !previous.hasMore)) return
        val generation = (gitHistoryGenerations[path] ?: 0) + 1
        gitHistoryGenerations[path] = generation
        gitHistories[path] = previous.copy(busy = true, error = "")
        actions.launch {
            try {
                val page = connection.readGitHistory(path, if (more) previous.commits.size else 0,
                    if (more) previous.commits.firstOrNull()?.revision else null)
                requireCurrent(connection)
                if (gitHistoryGenerations[path] == generation) gitHistories[path] = GitHistoryState(
                    commits = (if (more) previous.commits else emptyList()) + page.take(30),
                    hasMore = page.size > 30, loaded = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (gitHistoryGenerations[path] == generation) gitHistories[path] = previous.copy(error = e.message.orEmpty())
            } finally {
                if (gitHistoryGenerations[path] == generation) gitHistories[path] = gitHistoryFor(path).copy(busy = false)
            }
        }
    }
    internal fun loadGitCommitDiff(path: String, revision: String, refresh: Boolean = false) {
        val connection = client ?: return
        val key = "$path:$revision"
        val previous = gitCommitDiffFor(path, revision)
        if (previous.busy || (previous.loaded && !refresh)) return
        val generation = (gitCommitGenerations[key] ?: 0) + 1
        gitCommitGenerations[key] = generation
        gitCommitDiffs[key] = previous.copy(busy = true, error = "")
        actions.launch {
            try {
                val text = connection.readGitCommitDiff(path, revision)
                requireCurrent(connection)
                if (gitCommitGenerations[key] == generation) gitCommitDiffs[key] = GitCommitDiffState(text, loaded = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (gitCommitGenerations[key] == generation) gitCommitDiffs[key] = previous.copy(error = e.message.orEmpty())
            } finally {
                if (gitCommitGenerations[key] == generation) gitCommitDiffs[key] = gitCommitDiffFor(path, revision).copy(busy = false)
            }
        }
    }
    private val conversationCache = LocalConversationCache(application)
    private val workspaceVideoJobs = ConcurrentHashMap<String, Deferred<File>>()
    private val mediaDownloads = mutableStateMapOf<String, MediaDownloadState>()
    private var pendingMediaExport: WorkspaceMedia? = null
    internal fun prepareMediaExport(media: WorkspaceMedia) { pendingMediaExport = media }
    internal fun takeMediaExport(key: String): WorkspaceMedia? = pendingMediaExport?.takeIf { it.key == key }
        ?.also { pendingMediaExport = null }
    internal var mediaCacheRevision by mutableIntStateOf(0)
        private set
    private var chatImageFileOwner: SshCodexClient? = null
    private val chatImageFiles = linkedMapOf<String, File>()
    internal fun mediaDownloadFor(key: String): MediaDownloadState = mediaDownloads[key]
        ?: MediaDownloadState(saved = settings.contains("media.saved.$key"))

    private fun observeVideoDownloads() {
        val checkpoints = getApplication<Application>().getSharedPreferences(VIDEO_PROGRESS_PREFERENCES, 0)
        viewModelScope.launch {
            WorkManager.getInstance(getApplication<Application>()).getWorkInfosByTagFlow(VideoDownloadScheduler.TAG)
                .collectLatest { infos ->
                    infos.forEach { info ->
                        val key = info.tags.firstOrNull { it.startsWith("media-key:") }?.removePrefix("media-key:") ?: return@forEach
                        if (settings.getString("media.work.$key", null) != info.id.toString()) return@forEach
                        val persisted = runCatching { JSONObject(checkpoints.getString(key, "{}").orEmpty()) }.getOrNull()
                        val data = if (info.state == WorkInfo.State.SUCCEEDED) info.outputData else info.progress
                        var progress = MediaTransferProgress(
                            data.getString("stage") ?: persisted?.optString("stage")?.takeIf { it.isNotBlank() } ?: "等待网络或调度",
                            data.getLong("downloaded", persisted?.optLong("downloaded") ?: 0L),
                            data.getLong("total", persisted?.optLong("total") ?: 0L), data.getLong("speed", 0L))
                        if (info.state == WorkInfo.State.ENQUEUED) progress = progress.copy(
                            stage = if (info.runAttemptCount > 0) "等待网络恢复后自动续传" else "等待网络或下载调度", bytesPerSecond = 0)
                        val wasSaved = mediaDownloads[key]?.saved == true
                        mediaDownloads[key] = when (info.state) {
                            WorkInfo.State.SUCCEEDED -> MediaDownloadState(saved = true, progress = progress)
                            WorkInfo.State.FAILED -> MediaDownloadState(error = info.outputData.getString("error") ?: "视频下载失败，点击可从断点重试", progress = progress)
                            WorkInfo.State.CANCELLED -> MediaDownloadState(error = "下载已停止，点击可从断点继续", progress = progress)
                            else -> MediaDownloadState(busy = true, progress = progress)
                        }
                        if (!wasSaved && info.state == WorkInfo.State.SUCCEEDED) mediaCacheRevision++
                    }
                }
        }
    }

    internal fun cachedWorkspaceMedia(media: WorkspaceMedia, baseDirectory: String): File? {
        val cache = getApplication<Application>().cacheDir
        val recorded = settings.getString("media.cache.${media.key}", null)?.let(::File)
        val fallback = when {
            media.source.startsWith("https://", true) && !media.video -> File(cache, "linked-images/${media.key}.img")
            media.video -> {
                val key = mediaSourceHash(baseDirectory + "\n" + media.source)
                File(cache, "workspace-videos/$key.${media.source.substringAfterLast('.', "mp4").lowercase()}")
            }
            else -> null
        }
        val durableRoot = File(getApplication<Application>().filesDir, "video-downloads").canonicalPath + "/"
        return listOfNotNull(recorded, fallback).firstOrNull {
            it.isFile && it.length() > 0L && (it.canonicalPath.startsWith(cache.canonicalPath + "/") ||
                it.canonicalPath.startsWith(durableRoot))
        }
    }

    private suspend fun rememberMediaCache(source: String, baseDirectory: String, file: File) {
        val key = mediaSourceHash(workspacePreviewTarget(source, baseDirectory)?.source ?: source)
        withContext(Dispatchers.Main.immediate) {
            if (settings.getString("media.cache.$key", null) != file.absolutePath) {
                settings.edit().putString("media.cache.$key", file.absolutePath).apply()
            }
            mediaCacheRevision++
        }
    }

    private suspend fun discardMediaDownload(destination: Uri) = withContext(Dispatchers.IO + NonCancellable) {
        val resolver = getApplication<Application>().contentResolver
        runCatching { resolver.delete(destination, null, null) }
        runCatching { android.provider.DocumentsContract.deleteDocument(resolver, destination) }
        Unit
    }

    internal fun saveWorkspaceMedia(
        media: WorkspaceMedia,
        baseDirectory: String,
        destination: Uri,
        publishVideoToGallery: Boolean = false,
    ) {
        if (mediaDownloadFor(media.key).busy) return
        mediaDownloads[media.key] = MediaDownloadState(busy = true)
        if (media.video) {
            // Finish the short durable enqueue even if this UI session is destroyed.
            viewModelScope.launch(NonCancellable) {
                try {
                    if (!VideoDownloadScheduler.enqueue(getApplication(), media, baseDirectory, destination, publishVideoToGallery)) {
                        discardMediaDownload(destination)
                    }
                } catch (failure: Exception) {
                    discardMediaDownload(destination)
                    mediaDownloads[media.key] = MediaDownloadState(error = failure.message ?: "无法创建视频下载任务")
                    if (failure is CancellationException) throw failure
                }
            }
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val file = cachedWorkspaceMedia(media, baseDirectory) ?: when {
                        media.source.startsWith("data:image/", true) -> {
                            val encoded = media.source.substringAfter(',')
                            check(encoded.length <= SshCodexClient.MAX_CHAT_IMAGE_BYTES * 2) { "图片超过 10 MB" }
                            val bytes = Base64.decode(encoded, Base64.DEFAULT)
                            check(bytes.size <= SshCodexClient.MAX_CHAT_IMAGE_BYTES && isSupportedImageBytes(bytes)) { "图片内容无效" }
                            val folder = File(getApplication<Application>().cacheDir, "markdown-images").apply { mkdirs() }
                            File(folder, "${media.key}.img").apply { writeBytes(bytes) }
                        }
                        media.source.startsWith("https://", true) -> {
                            val cache = getApplication<Application>().cacheDir
                            val folder = File(cache, if (media.video) "workspace-videos" else "linked-images").apply { mkdirs() }
                            val staged = downloadWorkspacePreviewUrl(media.source, folder,
                                if (media.video) SshCodexClient.MAX_CHAT_VIDEO_BYTES else SshCodexClient.MAX_CHAT_IMAGE_BYTES.toLong())
                            try {
                                if (!media.video) check(isSupportedImageBytes(staged.readBytes())) { "链接返回的不是受支持的图片" }
                                val suffix = if (media.video) media.label.substringAfterLast('.', "mp4") else "img"
                                File(folder, "${media.key}.$suffix").also { check(staged.renameTo(it)) { "无法保存媒体缓存" } }
                            } finally { staged.delete() }
                        }
                        media.video -> cacheWorkspaceVideo(media.source, baseDirectory)
                        else -> File(java.net.URI(cacheWorkspaceImage(media.source, baseDirectory)))
                    }
                    rememberMediaCache(media.source, baseDirectory, file)
                    val resolver = getApplication<Application>().contentResolver
                    checkNotNull(resolver.openOutputStream(destination, "w")) { "无法写入所选位置" }.use { output ->
                        file.inputStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    if (publishVideoToGallery) {
                        check(media.video) { "只有视频可以保存到相册" }
                        check(resolver.update(destination, ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }, null, null) > 0) { "无法发布相册视频" }
                    }
                }
                mediaDownloads[media.key] = MediaDownloadState(saved = true)
            } catch (cancelled: CancellationException) {
                discardMediaDownload(destination)
                mediaDownloads[media.key] = MediaDownloadState()
                throw cancelled
            } catch (failure: Exception) {
                discardMediaDownload(destination)
                mediaDownloads[media.key] = MediaDownloadState(error = failure.message ?: "下载失败，请重试")
            }
        }
    }
    private var cacheWriteJob: Job? = null
    private fun secretsForProfile(profileId: String = selectedProfileId): SecureStore? {
        val account = authUser?.id ?: return null
        if (profileId.isBlank()) return null
        return runCatching { SecureStore(getApplication(), "profile-$account-$profileId") }.getOrNull()
    }
    internal var modelRoute by mutableStateOf("")
    internal var modelRouteBusy by mutableStateOf(false)
    internal var modelRouteMessage by mutableStateOf("")
    internal var modelProviders by mutableStateOf<List<ModelProviderProfile>>(emptyList())
    internal var modelProvidersBusy by mutableStateOf(false)
    internal var modelProvidersMessage by mutableStateOf("")
    private var modelTokenUsageRevision by mutableIntStateOf(0)

    internal fun modelTokenUsage(): ModelTokenUsage {
        modelTokenUsageRevision
        val key = modelTokenUsagePreferenceKey() ?: return ModelTokenUsage()
        val snapshots = runCatching { JSONObject(settings.getString(key, "{}").orEmpty()) }
            .getOrDefault(JSONObject())
        return aggregateTokenUsage(snapshots) { threadId ->
            val thread = threads.firstOrNull { it.id == threadId }
            ModelUsageIdentity(thread?.model.orEmpty().ifBlank { model }, thread?.modelProvider.orEmpty())
        }
    }

    private fun modelTokenUsagePreferenceKey(): String? {
        val accountId = authUser?.id?.takeIf { it.isNotBlank() } ?: return null
        val profileId = selectedProfileId.takeIf { it.isNotBlank() } ?: return null
        return "model.tokenUsage.$accountId.$profileId"
    }

    private fun recordModelTokenUsage(params: JSONObject) {
        val key = modelTokenUsagePreferenceKey() ?: return
        val threadId = params.text("threadId")
        val thread = threads.firstOrNull { it.id == threadId }
        val modelName = params.optString("model").ifBlank { thread?.model.orEmpty() }.ifBlank { model }
        val providerId = params.optString("modelProvider").ifBlank { params.optString("model_provider") }
            .ifBlank { thread?.modelProvider.orEmpty() }
        val matchingProviders = modelProviders.filter { it.model == modelName }
        val providerName = modelProviders.firstOrNull { it.id == providerId }?.name
            ?: providerId.ifBlank { matchingProviders.singleOrNull()?.name.orEmpty() }
        val snapshot = tokenUsageSnapshot(params, modelName, providerName) ?: return
        val actualThreadId = snapshot.getString("threadId")
        val snapshots = runCatching { JSONObject(settings.getString(key, "{}").orEmpty()) }
            .getOrDefault(JSONObject())
        val previous = snapshots.optJSONObject(actualThreadId)
        if (previous != null && snapshot.optLong("totalTokens") < previous.optLong("totalTokens")) return
        if (previous != null && snapshot.optString("model") == "未知模型") {
            snapshot.put("model", previous.optString("model", "未知模型"))
        }
        if (previous != null && snapshot.optString("provider") == "未知供应商") {
            snapshot.put("provider", previous.optString("provider", "未知供应商"))
        }
        if (previous?.toString() == snapshot.toString()) return
        snapshots.put(actualThreadId, snapshot)
        settings.edit().putString(key, snapshots.toString()).apply()
        modelTokenUsageRevision++
    }

    internal fun changeModelRoute(action: String) {
        if (authUser?.isOwner != true) {
            modelRouteMessage = "只有所有者账号可以管理服务器级模型路线。"
            return
        }
        val connection = client ?: run { modelRouteMessage = "请先连接服务器。"; return }
        if (modelRouteBusy) return
        val command = modelRouteCommand(action)
        modelRouteBusy = true
        modelRouteMessage = ""
        viewModelScope.launch {
            try {
                val result = connection.executeWorkspaceCommand(workspaceRoot, command)
                requireCurrent(connection)
                modelRoute = parseModelRoute(result)
                modelRouteMessage = if (action == "status") "已读取服务器当前配置。" else
                    "切换命令已执行；服务将重启，进行中的任务可能中断，连接可能需要恢复。"
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                modelRoute = ""
                modelRouteMessage = "操作未确认：${failure.message ?: "连接失败"}。请重新连接后查询当前路线。"
            } finally { modelRouteBusy = false }
        }
    }

    internal fun refreshModelProviders() {
        val connection = client ?: run { modelProvidersMessage = "请先连接服务器。"; return }
        if (modelProvidersBusy) return
        modelProvidersBusy = true
        modelProvidersMessage = ""
        viewModelScope.launch {
            try {
                val (rows, activation) = connection.modelProviders()
                requireCurrent(connection)
                modelProviders = rows
                modelProvidersMessage = when (activation) {
                    "waiting_for_idle" -> "配置已保存，服务器正在等待当前任务结束后安全重启。"
                    "restarting", "verifying" -> "服务器正在重启并检查模型配置。"
                    "verified" -> "服务器已就绪，模型列表已更新。"
                    "not_activated", "activation_failed", "verification_failed" -> "服务器未能完成自动重启；检查服务器状态后再试。"
                    else -> if (rows.isEmpty()) "尚未添加自定义供应商。" else "已读取服务器上的供应商配置。"
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                modelProvidersMessage = failure.message ?: "读取供应商配置失败。"
            } finally { modelProvidersBusy = false }
        }
    }

    internal fun saveModelProvider(provider: ModelProviderProfile, apiKey: String) {
        val connection = client ?: run { modelProvidersMessage = "请先连接服务器。"; return }
        if (modelProvidersBusy) return
        modelProvidersBusy = true
        modelProvidersMessage = ""
        viewModelScope.launch {
            try {
                connection.saveModelProvider(provider, apiKey)
                requireCurrent(connection)
                val (rows, _) = connection.modelProviders()
                modelProviders = rows
                modelProvidersMessage = "模型已添加到列表。服务器会等当前任务结束后安全重启以更新模型列表；密钥只保存在服务器。"
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                modelProvidersMessage = failure.message ?: "供应商配置保存失败。"
            } finally { modelProvidersBusy = false }
        }
    }

    internal fun activateModelProvider(id: String) {
        val connection = client ?: run { modelProvidersMessage = "请先连接服务器。"; return }
        if (modelProvidersBusy) return
        modelProvidersBusy = true
        modelProvidersMessage = ""
        viewModelScope.launch {
            try {
                connection.activateModelProvider(id)
                requireCurrent(connection)
                modelProvidersMessage = "已切换供应商。服务器会等当前任务结束后安全重启。"
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                modelProvidersMessage = failure.message ?: "供应商切换失败。"
            } finally { modelProvidersBusy = false }
        }
    }

    internal fun deleteModelProvider(id: String) {
        val connection = client ?: run { modelProvidersMessage = "请先连接服务器。"; return }
        if (modelProvidersBusy) return
        modelProvidersBusy = true
        modelProvidersMessage = ""
        viewModelScope.launch {
            try {
                connection.deleteModelProvider(id)
                requireCurrent(connection)
                val (rows, _) = connection.modelProviders()
                modelProviders = rows
                modelProvidersMessage = "已删除模型及其服务器密钥。服务器会等当前任务结束后安全重启。"
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                modelProvidersMessage = failure.message ?: "删除模型失败。"
            } finally { modelProvidersBusy = false }
        }
    }

    var host by mutableStateOf("")
        private set
    var port by mutableStateOf("22")
        private set
    var username by mutableStateOf("")
        private set
    var workspaceRoot by mutableStateOf(WORKSPACE_ROOT)
        private set
    var cwd by mutableStateOf(WORKSPACE_ROOT)
    private var defaultMode by mutableStateOf(runCatching { ExecutionMode.valueOf(settings.getString("executionMode", "ASK").orEmpty()) }.getOrDefault(ExecutionMode.ASK))
    private val threadExecution = mutableStateMapOf<String, ExecutionOptions>()
    private val taskStatuses = mutableStateMapOf<String, String>()
    private val taskStatusListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key != null && key.startsWith("thread.") && key.endsWith(".lastTaskStatus")) {
            val id = key.removePrefix("thread.").removeSuffix(".lastTaskStatus")
            taskStatuses[id] = prefs.getString(key, "").orEmpty()
        }
    }
    // Keep the newest turn identity even after it finishes. App-server notifications
    // can arrive late around reconnects; threadId alone is not enough to distinguish
    // a stale event from the turn currently being shown.
    private val latestTurnIds = mutableMapOf<String, String>()
    private val turnAcceptanceState = TurnAcceptanceState()
    private val threadReads = ThreadReadState()
    private val lastHydratedUpdatedAt = mutableMapOf<String, Long>()
    private val bufferedAgentDeltas = mutableMapOf<String, LinkedHashMap<String, BufferedAgentDelta>>()
    private val agentDeltaFlushJobs = mutableMapOf<String, Job>()
    private val timelineSyncing = mutableSetOf<String>()
    private val chatDiagnosticTrail = mutableMapOf<String, MutableList<JSONObject>>()
    private val lastChatDiagnosticUpload = mutableMapOf<String, Long>()
    private val pendingChatDiagnosticReasons = mutableMapOf<String, String>()
    private var threadSelectionGeneration = 0
    private val threadNames = ConcurrentHashMap<String, String>()
    private val threadTitleGenerator = ThreadTitleGenerator()
    var workspaceListing by mutableStateOf<RemoteDirectory?>(null)
        private set
    var workspaceBusy by mutableStateOf(false)
        private set
    var workspaceCreating by mutableStateOf(false)
        private set
    val executionSaving = mutableStateListOf<String>()
    private var workspaceReadJob: Job? = null
    private var workspaceReadGeneration = 0
    var projectFilesListing by mutableStateOf<RemoteDirectory?>(null)
        private set
    var projectFilesBusy by mutableStateOf(false)
        private set
    var projectFilesError by mutableStateOf("")
        private set
    private var projectFilesJob: Job? = null
    private var projectFilesGeneration = 0
    private var gitDiffJob: Job? = null
    private var gitDiffGeneration = 0
    var workspaceError by mutableStateOf("")
        private set
    var workspaceStatus by mutableStateOf("")
        private set
    internal var workbookItems by mutableStateOf<List<WorkbookItem>>(emptyList())
        private set
    internal var workbookBusy by mutableStateOf(false)
        private set
    internal var workbookError by mutableStateOf("")
        private set
    private var workbookSyncAt = 0L

    internal fun refreshWorkbook() {
        if (workbookBusy || authUser == null) return
        workbookBusy = true
        workbookError = ""
        viewModelScope.launch {
            try {
                val (items, serverTime) = authApi.listWorkbookItems(since = 0L)
                workbookItems = items.filterNot { it.deleted }.sortedWith(compareByDescending<WorkbookItem> { it.updatedAt }.thenBy { it.id })
                workbookSyncAt = serverTime
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                workbookError = failure.message ?: "工作簿加载失败"
            } finally { workbookBusy = false }
        }
    }

    internal fun createWorkbookItem(kind: String, data: JSONObject) {
        if (workbookBusy || authUser == null) return
        workbookBusy = true
        workbookError = ""
        viewModelScope.launch {
            try {
                val item = authApi.createWorkbookItem(kind, data)
                workbookItems = listOf(item) + workbookItems
                workbookSyncAt = maxOf(workbookSyncAt, item.updatedAt)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                workbookError = failure.message ?: "工作簿保存失败"
            } finally { workbookBusy = false }
        }
    }

    internal fun archiveWorkbookItem(item: WorkbookItem) {
        if (workbookBusy) return
        workbookBusy = true
        workbookError = ""
        viewModelScope.launch {
            try {
                authApi.archiveWorkbookItem(item)
                workbookItems = workbookItems.filterNot { it.id == item.id }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                workbookError = failure.message ?: "工作簿归档失败"
            } finally { workbookBusy = false }
        }
    }

    internal fun updateWorkbookItem(item: WorkbookItem, data: JSONObject) {
        if (workbookBusy) return
        workbookBusy = true
        workbookError = ""
        viewModelScope.launch {
            try {
                val updated = authApi.updateWorkbookItem(item, data = data)
                workbookItems = workbookItems.map { if (it.id == updated.id) updated else it }
                workbookSyncAt = maxOf(workbookSyncAt, updated.updatedAt)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                workbookError = failure.message ?: "工作簿更新失败"
            } finally { workbookBusy = false }
        }
    }
    var globalInstructionsDocument by mutableStateOf<GlobalInstructionsDocument?>(null)
        private set
    var globalInstructionsDraft by mutableStateOf("")
        private set
    var globalInstructionsBusy by mutableStateOf(false)
        private set
    var globalInstructionsError by mutableStateOf("")
        private set
    var globalInstructionsMessage by mutableStateOf("")
        private set
    var requestError by mutableStateOf("")
        private set
    var privateKey by mutableStateOf("")
        private set
    var passphrase by mutableStateOf("")
    var connected by mutableStateOf(false)
        private set
    var hasCachedSession by mutableStateOf(false)
        private set
    var availableModels by mutableStateOf(FALLBACK_MODELS)
        private set
    private var modelEfforts by mutableStateOf(
        FALLBACK_MODELS.associateWith { listOf("low", "medium", "high", "xhigh", "max") }
            .toMutableMap().apply { this["gpt-6.1-sol"] = listOf("low", "medium", "high", "xhigh", "max", "ultra") }
    )
    private val operations = mutableStateMapOf<String, Any>()
    val busy: Boolean get() = operations.isNotEmpty()
    fun operationPending(stage: String, id: String? = activeId): Boolean = "$stage:${id.orEmpty()}" in operations
    private var actions = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
    private val draftRevisions = mutableMapOf<String, Long>()
    private val submittingComposers = mutableMapOf<String, ComposerSubmission>()
    private val startingComposers = mutableSetOf<String>()
    private val queueLocks = mutableMapOf<String, Mutex>()
    val removingQueuedTasks = mutableStateListOf<String>()
    private val pendingExecutionIds = mutableStateListOf<String>()
    var connecting by mutableStateOf(false)
        private set
    var synchronizing by mutableStateOf(false)
        private set
    var status by mutableStateOf("通过 SSH 连接服务器，管理多个 Andri 长对话")
    var error by mutableStateOf("")
    var model by mutableStateOf("gpt-6-luna")
    private var defaultReasoningEffort by mutableStateOf(settings.getString("reasoningEffort", "medium").orEmpty().ifBlank { "medium" })
    var threadSearch by mutableStateOf("")
    var onlyRunningThreads by mutableStateOf(false)
    internal var managerPageVisible by mutableStateOf(false)
        private set
    internal var managerOverview by mutableStateOf<ManagerOverview?>(null)
        private set
    internal var managerLoading by mutableStateOf(false)
        private set
    internal var managerError by mutableStateOf("")
        private set
    internal var scheduledTasks by mutableStateOf<List<ScheduledTask>>(emptyList())
        private set
    internal var scheduleError by mutableStateOf("")
        private set
    internal var scheduleBusy by mutableStateOf(false)
        private set
    private var managerRequestGeneration = 0L
    private var managerPoll: Job? = null
    private var managerOpenRequested = false
    private var knownManagerThreadId = settings.getString("manager.threadId", "").orEmpty()
    internal val conversationThreads: List<CodexThread> get() = threads.filter {
        it.serverRole != "manager" && it.id != knownManagerThreadId
    }
    internal fun openManagerPage() {
        managerPageVisible = true
        managerOpenRequested = true
        openManagerChat()
    }
    internal fun closeManagerPage() { managerPageVisible = false; managerOpenRequested = false }
    internal fun openManagerChat() {
        val id = managerOverview?.threadId.orEmpty().ifBlank { knownManagerThreadId }
        if (id.isBlank()) { managerOpenRequested = true; refreshManager(); return }
        managerOpenRequested = false
        val current = threads.firstOrNull { it.id == id }
        upsert(current?.copy(serverRole = "manager") ?: CodexThread(id, "玖玖", serverRole = "manager"))
        managerPageVisible = false
        openThread(id)
    }
    internal fun openManagerTask(event: ManagerEvent) {
        openManagerTask(event.threadId, event.title)
    }
    internal fun openManagerTask(threadId: String, title: String) {
        if (threadId.isBlank()) return
        if (threads.none { it.id == threadId }) upsert(CodexThread(threadId, title))
        managerPageVisible = false
        openThread(threadId)
    }
    internal fun openManagerQuestion(item: ManagerInboxItem) {
        val request = requests.firstOrNull { request ->
            val params = request.optJSONObject("params")
            params != null && params.text("threadId") == managerOverview?.threadId &&
                params.optJSONArray("questions")?.let { questions ->
                    (0 until questions.length()).any { questions.optJSONObject(it)?.text("id") == "monitor_" + item.eventId }
                } == true
        }
        openManagerChat()
        if (request != null) openPendingRequest(request.get("id").toString())
    }
    internal fun refreshManager(loadMore: Boolean = false, inboxSection: String = "", automatic: Boolean = false) {
        val connection = client?.takeIf { connected } ?: run {
            managerError = "当前离线，连接后可刷新管家记录。"; return
        }
        if (managerLoading) return
        val cursor = if (loadMore) when (inboxSection) {
            "questions" -> managerOverview?.inbox?.questionsNextCursor.orEmpty()
            "notifications" -> managerOverview?.inbox?.notificationsNextCursor.orEmpty()
            else -> managerOverview?.nextCursor.orEmpty()
        } else ""
        if (loadMore && cursor.isBlank()) return
        val generation = ++managerRequestGeneration
        managerLoading = true; managerError = ""
        viewModelScope.launch {
            try {
                val result = connection.managerOverview(cursor, inboxSection)
                if (client !== connection || !connected || generation != managerRequestGeneration) return@launch
                managerOverview = mergeManagerOverview(managerOverview, result,
                    if (loadMore) inboxSection.ifBlank { "records" } else if (automatic) "refresh" else "")
                if (!loadMore && result.available && result.threadId.isNotBlank()) {
                    val updates = result.inbox?.notifications.orEmpty().filter { it.kind == "watch" }
                    val key = "manager.watch." + result.threadId
                    val seen = settings.getStringSet(key, emptySet()).orEmpty()
                    val fresh = updates.filterNot { it.id in seen }
                    if (fresh.isNotEmpty()) {
                        val posted = (activeId == result.threadId && inForeground) ||
                            TaskNotifications.managerUpdate(getApplication(), result.threadId, fresh.size).sent
                        if (posted) settings.edit().putStringSet(key, updates.map { it.id }.toSet()).apply()
                    }
                }
                if (result.threadId.isNotBlank()) {
                    knownManagerThreadId = result.threadId
                    settings.edit().putString("manager.threadId", result.threadId).apply()
                    if (managerOpenRequested) openManagerChat()
                }
                if (managerOpenRequested && result.threadId.isBlank()) {
                    managerOpenRequested = false
                    managerPageVisible = true
                }
                if (!loadMore && (!automatic || activeId == result.threadId) && !scheduleBusy) {
                    val plans = runCatching { connection.scheduledTasks() }
                    if (client !== connection || !connected || generation != managerRequestGeneration || scheduleBusy) return@launch
                    plans.onSuccess { scheduledTasks = it; scheduleError = "" }
                        .onFailure { scheduleError = "定时任务服务尚未启用或暂不可用。" }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (client === connection) managerError = "读取管家记录失败，请刷新或重新连接。"
            } finally {
                if (generation == managerRequestGeneration) managerLoading = false
            }
        }
    }
    internal fun createScheduledTask(threadId: String, prompt: String, runAt: Long,
        timezone: String, repeatDaily: Boolean, title: String) {
        val connection = client?.takeIf { connected } ?: return
        if (scheduleBusy) return
        scheduleBusy = true
        scheduleError = ""
        viewModelScope.launch {
            try {
                connection.createScheduledTask(threadId, prompt, runAt, timezone, repeatDaily, title)
                scheduledTasks = connection.scheduledTasks()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                scheduleError = e.message?.takeIf { it.isNotBlank() } ?: "创建定时任务失败，请刷新后重试。"
            } finally { if (client === connection) scheduleBusy = false }
        }
    }
    internal fun cancelScheduledTask(id: String) {
        val connection = client?.takeIf { connected } ?: return
        if (scheduleBusy) return
        scheduleBusy = true
        scheduleError = ""
        viewModelScope.launch {
            try {
                connection.cancelScheduledTask(id)
                scheduledTasks = connection.scheduledTasks()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                scheduleError = e.message?.takeIf { it.isNotBlank() } ?: "取消定时任务失败，请刷新后重试。"
            } finally { if (client === connection) scheduleBusy = false }
        }
    }
    var activeId by mutableStateOf<String?>(null)
        private set
    var openingThreadId by mutableStateOf<String?>(null)
        private set
    var threadOpenError by mutableStateOf("")
        private set
    val respondingRequests = mutableStateListOf<String>()
    val requestAnswers = mutableStateMapOf<String, Map<String, String>>()
    val requestErrors = mutableStateMapOf<String, String>()
    var visibleRequestId by mutableStateOf<String?>(null)
        private set
    fun openPendingRequest(id: String? = null) {
        visibleRequestId = requests.firstOrNull { id == null || it.get("id").toString() == id }?.get("id")?.toString()
    }
    fun dismissPendingRequest() { visibleRequestId = null }
    fun setRequestAnswer(requestId: String, questionId: String, value: String) {
        requestAnswers[requestId] = updateRequestAnswer(requestAnswers[requestId].orEmpty(), questionId, value)
    }
    val threads = mutableStateListOf<CodexThread>()
    val syncingThreadIds = mutableStateListOf<String>()
    private val localEmptyThreads = mutableSetOf<String>()
    private val localThreadIds = mutableSetOf<String>()
    private var listedThreadIds = emptySet<String>()
    val running = mutableStateMapOf<String, String>()
    val runningSince = mutableStateMapOf<String, Long>()
    private val pinnedThreadIds = mutableStateMapOf<String, Boolean>()
    val sending = mutableStateListOf<String>()
    private val mobileTurnStartedDuringSend = mutableSetOf<String>()
    private val readyThreadIds = mutableStateListOf<String>()
    fun canSendToThread(id: String): Boolean = connected && id in readyThreadIds && !operationPending("归档对话", id)
    val messages = mutableStateMapOf<String, List<ChatLine>>()
    private val sideChats = mutableStateMapOf<String, SideChatState>()
    private data class SideChatSession(val connection: SshCodexClient, val threadId: String, val model: String)
    private val sideChatSessions = mutableMapOf<String, SideChatSession>()

    internal fun sideChatFor(id: String): SideChatState = sideChats[id] ?: SideChatState()

    internal fun editSideChat(id: String, draft: String) {
        val current = sideChatFor(id)
        if (current.pendingQuestion == null) sideChats[id] = current.copy(draft = draft.take(MAX_SIDE_CHAT_QUESTION), error = "")
    }

    internal fun resetSideChat(id: String) {
        if (sideChatFor(id).pendingQuestion != null) return
        sideChats.remove(id)
        sideChatSessions.remove(id)?.takeIf { it.connection === client }?.let { old ->
            viewModelScope.launch { runCatching { old.connection.closeSideChat(old.threadId) } }
        }
    }

    internal fun sendSideChat(id: String) {
        val connection = client ?: return
        val thread = activeThread?.takeIf { connected && it.id == id } ?: return
        val current = sideChatFor(id)
        val question = current.draft.trim()
        if (question.isBlank() || current.pendingQuestion != null) return
        val cwd = currentExecution.cwd
        val selectedModel = thread.model.ifBlank { model }
        val existing = sideChatSessions[id]?.takeIf { it.connection === connection }
        val base = if (existing == null && current.exchanges.isNotEmpty()) current.copy(
            exchanges = emptyList(), notice = "连接已变化，这次会从主任务重新开聊。"
        ) else current
        sideChats[id] = base.copy(draft = "", pendingQuestion = question, error = "")
        viewModelScope.launch {
            try {
                val session = existing ?: SideChatSession(connection, connection.forkSideChat(id, cwd, selectedModel), selectedModel).also {
                    requireCurrent(connection)
                    sideChatSessions[id] = it
                }
                val answer = connection.askSideChat(session.threadId, session.model, question)
                requireCurrent(connection)
                sideChats[id] = base.copy(draft = "", error = "", exchanges =
                    (base.exchanges + SideChatExchange(question, answer)).takeLast(MAX_SIDE_CHAT_EXCHANGES))
            } catch (cancelled: CancellationException) {
                sideChats[id] = base
                throw cancelled
            } catch (failure: Exception) {
                sideChats[id] = base.copy(error = failure.message.orEmpty().take(220).ifBlank { "侧边聊天暂时无法回答" })
            }
        }
    }

    val queuedTasks = mutableStateMapOf<String, List<QueuedTask>>()
    val historyCursors = mutableStateMapOf<String, String>()
    val drafts = mutableStateMapOf<String, String>()
    val imageAttachments = mutableStateMapOf<String, List<ImageAttachment>>()
    val videoAttachments = mutableStateMapOf<String, VideoAttachment>()
    val sharedFileAttachments = mutableStateMapOf<String, List<SharedFileAttachment>>()
    val contextReferences = mutableStateMapOf<String, List<ContextReference>>()
    var gitDiffPath by mutableStateOf("")
        private set
    var gitDiffLoaded by mutableStateOf(false)
        private set
    var gitDiff by mutableStateOf("")
        private set
    var gitDiffBusy by mutableStateOf(false)
        private set
    var gitDiffError by mutableStateOf("")
        private set
    var fileBrowserPath by mutableStateOf("")
        private set
    var downloadedWorkspaceFile by mutableStateOf<File?>(null)
        private set
    var downloadedWorkspaceFileName by mutableStateOf("")
        private set
    var workspaceFileBusy by mutableStateOf(false)
        private set
    var workspaceFileError by mutableStateOf("")
        private set
    val requests = mutableStateListOf<JSONObject>()
    val toolItems = mutableStateMapOf<String, JSONObject>()
    val activity = mutableStateMapOf<String, String>()
    val answeredQuestionItems = mutableStateListOf<String>()
    val questionAnswerDrafts = mutableStateMapOf<String, Map<Int, String>>()
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
        private set
    var updateBusy by mutableStateOf(false)
        private set
    internal var updateProgress by mutableStateOf<MediaTransferProgress?>(null)
        private set
    var updateError by mutableStateOf("")
        private set
    private var downloadedUpdate by mutableStateOf<DownloadedUpdate?>(null)
    val updateFile: File? get() = downloadedUpdate?.file
    var updateChecking by mutableStateOf(false)
        private set
    var updateDialog by mutableStateOf(false)
        private set
    var updateMessage by mutableStateOf("")
        private set
    private var updateJob: Job? = null
    private var checkJob: Job? = null
    var historyDialog by mutableStateOf(false)
        private set
    var historyReleases by mutableStateOf<List<UpdateInfo>>(emptyList())
        private set
    var historyBusy by mutableStateOf(false)
        private set
    internal var historyProgress by mutableStateOf<MediaTransferProgress?>(null)
        private set
    var historyError by mutableStateOf("")
        private set
    var historyMessage by mutableStateOf("")
        private set
    var historyExportBusy by mutableStateOf(false)
        private set
    var historyExportMessage by mutableStateOf("")
        private set
    internal var historicalDownload by mutableStateOf<DownloadedUpdate?>(null)
        private set
    private var historyJob: Job? = null
    private var historyClient: SshCodexClient? = null
    private var connectionStage = "connect-start"

    private var client: SshCodexClient? = null
    private val recovery = ConnectionRecovery()
    private var connectionJob: Job? = null
    private var synchronizationJob: Job? = null
    private val runningConversationRecovery = RunningConversationRecovery(
        settings.getStringSet("sync.pendingRunningThreadIds", emptySet()).orEmpty().toSet(),
        settings.getStringSet("sync.runningAtLeaveThreadIds", emptySet()).orEmpty().toSet()
    ) { ids -> settings.edit().putStringSet("sync.pendingRunningThreadIds", ids).apply() }
    private val threadPreloads = ConversationPreloadQueue<SshCodexClient>(viewModelScope,
        isCurrent = { client === it && connected && it.isAlive() },
        load = { connection, id -> preloadThread(connection, id) })
    private val runningThreadDiscovery = BackgroundThreadDiscovery<SshCodexClient>(viewModelScope,
        now = ::connectionTime, isCurrent = { client === it && connected && it.isAlive() })
    private var lastForegroundSyncAt = Long.MIN_VALUE
    private var threadOpenJob: Job? = null
    private var reconnectJob: Job? = null
    private var inForeground = false
    var foregroundGeneration by mutableIntStateOf(0)
        private set
    private var foregroundStartedAt = System.nanoTime()
    private var uploadedConnectionTimingId: String? = null
    private fun connectionTime() = System.nanoTime() / 1_000_000
    private var reconnectOnForeground by mutableStateOf(settings.getBoolean("autoReconnect", privateKey.isNotBlank()))
    val recoveringConnection: Boolean get() = authUser != null && !connected && reconnectOnForeground && privateKey.isNotBlank()
    val queueSubmitting = mutableStateListOf<String>()
    val activeThread: CodexThread? get() = threads.firstOrNull { it.id == activeId }

    fun login(username: String, password: String) {
        if (authBusy) return
        if (!authApi.configured) {
            authError = "登录服务尚未配置，请联系管理员安装正式客户端。"
            return
        }
        authBusy = true
        authError = ""
        val previousAccountId = authApi.currentAccountId()
        viewModelScope.launch {
            try {
                val result = authApi.login(username, password)
                acceptAuth(result, previousAccountId)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "登录失败，请检查账号和网络。"
            } finally {
                authBusy = false
            }
        }
    }

    private fun restoreAuthentication() {
        if (!authApi.hasRefreshToken()) {
            reconnectOnForeground = false
            settings.edit().putBoolean("autoReconnect", false).apply()
            ConnectionKeepAliveService.release(getApplication())
            authLoading = false
            return
        }
        val previousAccountId = authApi.currentAccountId()
        viewModelScope.launch {
            try {
                acceptAuth(authApi.restore(), previousAccountId)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                val expired = failure is AuthHttpException && failure.statusCode == 401
                if (expired) authApi.clearLocalTokens()
                authError = if (expired) "登录状态已失效，请重新登录。"
                    else failure.message ?: "暂时无法恢复登录，请检查网络后重试。"
                if (expired) {
                    reconnectOnForeground = false
                    settings.edit().putBoolean("autoReconnect", false).apply()
                    ConnectionKeepAliveService.release(getApplication())
                }
            } finally {
                authLoading = false
            }
        }
    }

    internal fun retryRestoreAuthentication() {
        if (authLoading || authUser != null || !authApi.hasRefreshToken()) return
        authLoading = true
        authError = ""
        restoreAuthentication()
    }

    private fun acceptAuth(result: AuthResult, previousAccountId: String) {
        val switching = previousAccountId.isNotBlank() && previousAccountId != result.user.id
        val firstMemberLogin = previousAccountId.isBlank() && result.user.role == "member"
        if (switching || firstMemberLogin) clearAccountLocalState()
        authUser = result.user
        authProfiles = result.profiles
        selectedProfileId = ""
        val lastProfile = settings.getString("auth.profile.${result.user.id}", "").orEmpty()
        val selected = if (result.user.role == "member") {
            result.profiles.firstOrNull { it.id == "andri-workspace" }
        } else {
            result.profiles.firstOrNull { it.id == lastProfile } ?: result.profiles.firstOrNull()
        }
        if (selected != null) selectServerProfile(selected.id)
        authLoading = false
        authError = ""
        if (result.user.isOwner) refreshManagedMembers()
        if (firstMemberLogin || previousAccountId.isBlank()) {
            // Legacy installs may contain a key not bound to an authenticated profile.
            runCatching { SecureStore(getApplication(), "legacy").clear() }
        }
        // Friends always enter their isolated Andri workspace. Their SSH identity
        // is created and provisioned automatically on the device; no key picker or
        // server selection is part of the member login flow.
        if (result.user.role == "member" && selectedProfile?.id == "andri-workspace") {
            connect(automatic = true)
        } else if (result.user.isOwner && reconnectOnForeground && privateKey.isNotBlank()) {
            // The installer can recreate the app process. Restore the owner SSH
            // connection after token/profile restoration instead of leaving the
            // user on a stale connected screen until they disconnect manually.
            connect(automatic = true)
        }
    }

    private fun generateMemberSshIdentity(): Pair<String, String> {
        val pair = KeyPair.genKeyPair(JSch(), KeyPair.RSA, 3072)
        try {
            val privateKeyBytes = ByteArrayOutputStream().apply { pair.writePrivateKey(this) }.toByteArray()
            val publicBlob = pair.publicKeyBlob ?: error("无法创建 SSH 公钥")
            require(publicBlob.size >= 8) { "SSH 公钥格式无效" }
            val typeLength = java.nio.ByteBuffer.wrap(publicBlob, 0, 4).int
            require(typeLength in 1..64 && publicBlob.size > typeLength + 4) { "SSH 公钥格式无效" }
            val type = publicBlob.copyOfRange(4, typeLength + 4).toString(Charsets.US_ASCII)
            val publicKey = "$type ${Base64.encodeToString(publicBlob, Base64.NO_WRAP)} andri-mobile"
            return String(privateKeyBytes, Charsets.US_ASCII) to publicKey
        } finally {
            pair.dispose()
        }
    }

    private fun publicKeyForPrivateKey(value: String, secret: String): String {
        val pair = KeyPair.load(JSch(), value.toByteArray(Charsets.UTF_8), null)
        if (pair.isEncrypted && !pair.decrypt(secret.toByteArray(Charsets.UTF_8))) {
            throw IllegalArgumentException("SSH 私钥口令不正确")
        }
        val blob = pair.publicKeyBlob ?: throw IllegalArgumentException("无法从私钥读取公钥")
        require(blob.size >= 8) { "SSH 公钥格式无效" }
        val length = java.nio.ByteBuffer.wrap(blob, 0, 4).int
        require(length in 1..64 && blob.size > length + 4) { "SSH 公钥格式无效" }
        val type = blob.copyOfRange(4, length + 4).toString(Charsets.US_ASCII)
        require(type in setOf("ssh-ed25519", "ssh-rsa", "ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384", "ecdsa-sha2-nistp521")) {
            "此 SSH 密钥类型暂不支持 Andri 隔离工作区"
        }
        return "$type ${android.util.Base64.encodeToString(blob, android.util.Base64.NO_WRAP)} andri-mobile"
    }

    private fun clearAccountLocalState() {
        pauseDotBridge()
        dotBridgeGrants = emptyList()
        managerOverview = null
        knownManagerThreadId = ""
        scheduledTasks = emptyList()
        closeManagerPage()
        MarkdownFrameCache.clear()
        InlinePageDocumentCache.clear()
        disconnect()
        WorkManager.getInstance(getApplication<Application>()).cancelAllWork()
        settings.edit().clear().apply()
        runCatching { SecureStore(getApplication(), "legacy").clear() }
        conversationCache.clear()
        getApplication<Application>().getSharedPreferences(VIDEO_PROGRESS_PREFERENCES, 0).edit().clear().apply()
        getApplication<Application>().cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        runCatching { File(getApplication<Application>().filesDir, "video-downloads").deleteRecursively() }
        getApplication<Application>().getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
        threads.clear()
        messages.clear()
        activeId = null
        hasCachedSession = false
        running.clear()
        runningSince.clear()
        sending.clear()
        requests.clear()
        queuedTasks.clear()
        workspaceUiStates.clear()
        workspaceTerminalStates.clear()
        mediaDownloads.clear()
        taskStatuses.clear()
        pendingExecutionIds.clear()
        privateKey = ""
        passphrase = ""
        selectedProfileId = ""
        workspaceRoot = WORKSPACE_ROOT
        activeWorkspaceRoot = WORKSPACE_ROOT
        authProfiles = emptyList()
        managedMembers = emptyList()
    }

    fun selectServerProfile(profileId: String) {
        val profile = authProfiles.firstOrNull { it.id == profileId } ?: return
        if (selectedProfileId == profile.id && host == profile.host && port == profile.port.toString()) return
        pauseDotBridge()
        if (connected || connecting) disconnect()
        selectedProfileId = profile.id
        host = profile.host
        port = profile.port.toString()
        username = profile.username
        workspaceRoot = profile.workspaceRoot
        activeWorkspaceRoot = profile.workspaceRoot
        cwd = profile.workspaceRoot
        settings.edit().putString("auth.profile.${authUser?.id}", profile.id)
            .putString("host", host).putString("port", port).putString("username", username)
            .putString("workspaceRoot", workspaceRoot).putString("cwd", cwd)
            .putString("hostKeyFingerprint", profile.hostKeyFingerprint)
            .putString("profileId", profile.id).putString("accountId", authUser?.id.orEmpty()).apply()
        val secrets = secretsForProfile(profile.id)
        privateKey = runCatching { secrets?.get("privateKey") }.getOrNull().orEmpty()
        passphrase = runCatching { secrets?.get("passphrase") }.getOrNull().orEmpty()
        error = ""
    }

    fun addServerProfile(name: String, host: String, port: String, username: String,
        workspaceRoot: String, fingerprint: String) {
        val user = authUser ?: return
        if (authBusy) return
        val parsedPort = port.toIntOrNull() ?: run { authError = "端口无效。"; return }
        authBusy = true
        authError = ""
        viewModelScope.launch {
            try {
                val profile = authApi.addProfile(ServerProfile("", name.trim(), host.trim(), parsedPort,
                    username.trim(), workspaceRoot.trim(), fingerprint.trim(), false))
                authProfiles = authProfiles + profile
                selectServerProfile(profile.id)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "添加服务器失败。"
            } finally { authBusy = false }
        }
    }

    fun refreshManagedMembers() {
        if (authUser?.isOwner != true || managedMembersBusy) return
        managedMembersBusy = true
        viewModelScope.launch {
            try {
                managedMembers = authApi.listMembers()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "读取朋友账号失败。"
            } finally { managedMembersBusy = false }
        }
    }

    internal fun createManagedMember(username: String, password: String, completed: (AuthUser?) -> Unit) {
        if (authUser?.isOwner != true || authBusy) return
        authBusy = true
        viewModelScope.launch {
            var created: AuthUser? = null
            try {
                created = authApi.createMember(username, password)
                managedMembers = authApi.listMembers()
                authError = ""
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "创建朋友账号失败。"
            } finally {
                authBusy = false
                completed(created)
            }
        }
    }

    internal fun setManagedMemberEnabled(member: ManagedMember, enabled: Boolean) {
        if (authUser?.isOwner != true || authBusy) return
        authBusy = true
        viewModelScope.launch {
            try {
                if (enabled) authApi.enableMember(member.id) else authApi.disableMember(member.id)
                managedMembers = authApi.listMembers()
                authError = ""
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "更新朋友账号失败。"
            } finally { authBusy = false }
        }
    }

    internal fun resetManagedMemberPassword(member: ManagedMember, password: String, completed: (Boolean) -> Unit) {
        if (authUser?.isOwner != true || authBusy) return
        authBusy = true
        viewModelScope.launch {
            var success = false
            try {
                authApi.resetMemberPassword(member.id, password)
                success = true
                authError = ""
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                authError = failure.message ?: "重置密码失败。"
            } finally {
                authBusy = false
                completed(success)
            }
        }
    }

    fun logout() {
        if (authBusy) return
        authBusy = true
        viewModelScope.launch {
            try {
                authApi.logout()
            } finally {
                clearAccountLocalState()
                pauseDotBridge()
                dotBridgeGrants = emptyList()
                authUser = null
                authProfiles = emptyList()
                selectedProfileId = ""
                host = ""
                username = ""
                port = "22"
                authLoading = false
                authError = ""
                authBusy = false
            }
        }
    }

    init {
        ConnectionDiagnostics.initialize(application)
        observeVideoDownloads()
        settings.all.forEach { (key, value) ->
            if (key.startsWith("thread.") && key.endsWith(".lastTaskStatus") && value is String) {
                taskStatuses[key.removePrefix("thread.").removeSuffix(".lastTaskStatus")] = value
            }
        }
        settings.registerOnSharedPreferenceChangeListener(taskStatusListener)
        settings.all.filter { (key, value) -> key.startsWith("thread.") && key.endsWith(".pendingExecution") && value == true }
            .keys.forEach { pendingExecutionIds += it.removePrefix("thread.").removeSuffix(".pendingExecution") }
        restoreSharedFiles()
        restoreContextReferences()
        conversationCache.load()?.let { cached ->
            threads.addAll(cached.threads)
            messages.putAll(cached.messages)
            cached.messages.forEach { (id, lines) ->
                recordChatDiagnostic("cache.restore", id, "", JSONObject()
                    .put("lineCount", lines.size).put("tail", diagnosticLineIds(lines)))
            }
            model = cached.model
            activeId = cached.lastThreadId?.takeIf { id -> cached.threads.any { it.id == id } }
            hasCachedSession = cached.threads.isNotEmpty() || cached.messages.isNotEmpty()
            val cachedRunning = cached.threads.filter { it.running }
            runningConversationRecovery.remember(cachedRunning.map { it.id })
            cachedRunning.forEach { thread ->
                runningSince[thread.id] = System.currentTimeMillis()
                TaskRecoveryScheduler.enqueue(application, thread.id, thread.cwd.ifBlank { cwd })
            }
        }
        viewModelScope.launch(Dispatchers.IO) { CacheMaintenance.trim(application.cacheDir) }
        cacheWriteJob = viewModelScope.launch {
            snapshotFlow {
                val cachedThreads = threads.take(100)
                val lastThread = activeId ?: settings.getString("lastThreadId", null)
                val includedIds = (listOfNotNull(lastThread) + cachedThreads.take(12).map { it.id }).distinct()
                CachedConversationState(
                    threads = cachedThreads,
                    messages = includedIds.mapNotNull { id -> messages[id]?.let { id to it.takeLast(250) } }.toMap(),
                    lastThreadId = lastThread,
                    model = model
                )
            }.collectLatest { snapshot ->
                delay(500)
                withContext(Dispatchers.IO) { conversationCache.save(snapshot) }
                hasCachedSession = snapshot.threads.isNotEmpty() || snapshot.messages.isNotEmpty()
            }
        }
        restoreAuthentication()
    }
    fun executionFor(id: String): ExecutionOptions = resolveThreadExecution(
        threadExecution[id], savedExecution(id), threads.firstOrNull { it.id == id }?.cwd,
        ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
    )

    fun projectFor(id: String): String = projectNameForPath(executionFor(id).cwd, workspaceRoot)

    fun isPinned(id: String): Boolean = pinnedThreadIds[id]
        ?: settings.getBoolean("thread.$id.pinned", false)

    fun togglePinned(id: String) {
        val next = !isPinned(id)
        pinnedThreadIds[id] = next
        settings.edit().putBoolean("thread.$id.pinned", next).apply()
    }

    /** The app-server exposes archive for user threads; the list removes it immediately after success. */
    fun archiveThread(id: String, deleteLabel: Boolean = false) {
        if (id in running || id in sending || id in queueSubmitting) {
            reportChatError("请先停止当前任务再归档会话", "归档对话", id)
            return
        }
        operation("归档对话", id) { connection ->
            connection.archiveThread(id)
            requireCurrent(connection)
            threadReads.archive(id)
            listedThreadIds = listedThreadIds - id
            localThreadIds.remove(id)
            localEmptyThreads.remove(id)
            readyThreadIds.remove(id)
            runningConversationRecovery.forget(id)
            settings.edit().putStringSet("sync.runningAtLeaveThreadIds",
                settings.getStringSet("sync.runningAtLeaveThreadIds", emptySet()).orEmpty() - id).apply()
            threads.removeAll { it.id == id }
            messages.remove(id)
            running.remove(id)
            runningSince.remove(id)
            pinnedThreadIds.remove(id)
            settings.edit().remove("thread.$id.pinned")
                .remove("thread.$id.localThread").remove("thread.$id.localEmpty").apply()
            if (activeId == id) back()
        }
    }
    fun lastTaskStatus(id: String): String = taskStatuses[id].orEmpty()
        .takeIf { it.isNotBlank() }?.let { state ->
            when (state) { "completed" -> "最近任务已完成"; "failed" -> "最近任务失败"; else -> "最近任务已中断" }
        }.orEmpty()
    private fun clearTaskStatus(id: String) {
        taskStatuses.remove(id)
        TaskNotifications.acknowledge(getApplication(), id)
    }
    private fun autoStartQueueIds(threadId: String): Set<String> =
        settings.getStringSet("thread.$threadId.autoStartQueueIds", emptySet()).orEmpty().toSet()
    private fun allowQueueAutoStart(threadId: String, queueId: String) {
        settings.edit().putStringSet("thread.$threadId.autoStartQueueIds", autoStartQueueIds(threadId) + queueId).apply()
    }
    private fun consumeQueueAutoStart(threadId: String, queueId: String) {
        val ids = autoStartQueueIds(threadId) - queueId
        settings.edit().putStringSet("thread.$threadId.autoStartQueueIds", ids).apply()
    }
    val currentExecution: ExecutionOptions
        get() = activeId?.let(::executionFor) ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
    val approvalPolicy: String get() = currentExecution.mode.policy
    val approvalsReviewer: String get() = currentExecution.mode.reviewer
    val sandbox: String get() = currentExecution.mode.sandbox

    fun reasoningEfforts(forModel: String = model): List<String> = modelEfforts[forModel]
        ?: listOf("low", "medium", "high", "xhigh", "max")

    private fun applyModels(models: List<CodexModel>) {
        if (models.isEmpty()) return
        availableModels = (models.map { it.id } + model).filter { it.isNotBlank() }.distinct()
        modelEfforts = models.associate { it.id to it.reasoningEfforts.ifEmpty { reasoningEfforts(it.id) } }
            .toMutableMap().apply { putIfAbsent(model, reasoningEfforts(model)) }
    }

    fun selectModel(value: String) {
        model = value
        activeId?.let { settings.edit().putString("thread.$it.nextModel", value).apply() }
        if (currentExecution.effort !in reasoningEfforts(value)) setReasoningEffort(reasoningEfforts(value).first())
    }

    fun setReasoningEffort(value: String) {
        if (value !in reasoningEfforts()) return
        val id = activeId
        if (id != null) {
            val current = threadExecution[id] ?: currentExecution
            markExecutionPending(id, current.copy(effort = value))
        } else {
            defaultReasoningEffort = value
            settings.edit().putString("reasoningEffort", value).apply()
        }
    }

    private fun savedExecution(id: String): ExecutionOptions? {
        val path = settings.getString("thread.$id.cwd", null) ?: return null
        val mode = runCatching { ExecutionMode.valueOf(settings.getString("thread.$id.mode", "ASK").orEmpty()) }.getOrDefault(ExecutionMode.ASK)
        val effort = settings.getString("thread.$id.effort", defaultReasoningEffort).orEmpty().ifBlank { defaultReasoningEffort }
        return ExecutionOptions(path, mode, effort)
    }

    private fun rememberExecution(id: String, options: ExecutionOptions) {
        threadExecution[id] = options
        settings.edit().putString("thread.$id.cwd", options.cwd).putString("thread.$id.mode", options.mode.name)
            .putString("thread.$id.effort", options.effort).apply()
    }

    fun hasPendingExecution(id: String): Boolean = id in pendingExecutionIds

    private fun markExecutionPending(id: String, options: ExecutionOptions) {
        rememberExecution(id, options)
        if (id !in pendingExecutionIds) pendingExecutionIds += id
        settings.edit().putBoolean("thread.$id.pendingExecution", true).apply()
    }

    private fun executionApplied(id: String, options: ExecutionOptions) {
        threads.firstOrNull { it.id == id }?.let { upsert(it.copy(cwd = options.cwd)) }
        if ((threadExecution[id] ?: savedExecution(id)) == options) {
            pendingExecutionIds.remove(id)
            settings.edit().remove("thread.$id.pendingExecution").apply()
        }
    }

    private fun requireCurrent(connection: SshCodexClient) {
        check(client === connection && connected) { "连接已变更，本次结果已忽略" }
    }

    private fun resetActions() {
        threadPreloads.cancel()
        runningThreadDiscovery.cancel()
        sideChatSessions.clear()
        actions.cancel()
        actions = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
        operations.clear()
        queueSubmitting.clear()
        removingQueuedTasks.clear()
        respondingRequests.clear()
        startingComposers.clear()
        mobileTurnStartedDuringSend.clear()
        requestAnswers.clear()
        requestErrors.clear()
        executionSaving.clear()
        workspaceReadGeneration++
        projectFilesGeneration++
        gitDiffGeneration++
        workspaceBusy = false
        workspaceCreating = false
        projectFilesBusy = false
        gitDiffBusy = false
        // Invalidate canceled readers before a new connection can start loading.
        gitHistories.keys.toList().forEach { path ->
            gitHistoryGenerations[path] = (gitHistoryGenerations[path] ?: 0) + 1
            gitHistories[path] = gitHistories.getValue(path).copy(busy = false, loaded = false)
        }
        gitCommitDiffs.keys.toList().forEach { key ->
            gitCommitGenerations[key] = (gitCommitGenerations[key] ?: 0) + 1
            gitCommitDiffs[key] = gitCommitDiffs.getValue(key).copy(busy = false)
        }
        globalInstructionsBusy = false
        visibleRequestId = null
    }

    fun importKey(value: String) {
        if (!value.contains("PRIVATE KEY")) {
            error = "请选择 SSH 私钥文件；.pub 文件是公钥，不能用于登录"
            return
        }
        privateKey = value
        runCatching { secretsForProfile()?.put("privateKey", value) }
            .onFailure { error = "密钥可用于本次连接，但保存失败：" + it.message }
        status = "SSH 私钥已导入"
    }

    fun connect(preserveUpdateState: Boolean = false, automatic: Boolean = false) {
        if (authUser == null) {
            error = "请先登录账号。"
            return
        }
        if (selectedProfile == null) {
            error = "当前账号没有可用的服务器配置。"
            return
        }
        val memberProfile = authUser?.role == "member" && selectedProfile?.id == "andri-workspace"
        if (memberProfile && privateKey.isBlank()) {
            if (connectionJob?.isActive == true) return
            connecting = true
            status = "正在为你的独立工作区准备安全连接…"
            error = ""
            connectionJob = viewModelScope.launch {
                try {
                    val (generatedPrivateKey, _) = withContext(Dispatchers.IO) { generateMemberSshIdentity() }
                    privateKey = generatedPrivateKey
                    secretsForProfile(selectedProfileId)?.put("privateKey", generatedPrivateKey)
                    // Continue into the normal connection path after persisting the
                    // device-generated identity in this account's encrypted store.
                    connectionJob = null
                    connecting = false
                    connect(preserveUpdateState, automatic)
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    connectionJob = null
                    connecting = false
                    error = failure.message ?: "无法准备独立 SSH 身份，请重试。"
                    status = "连接准备失败"
                }
            }
            return
        }
        if (connectionJob?.isActive == true) return
        resetActions()
        flushAllAgentDeltas()
        val validPort = port.toIntOrNull()
        if (host.isBlank() || username.isBlank() || validPort == null || validPort !in 1..65535) {
            error = "请填写有效的服务器地址、用户名和端口"
            return
        }
        val token = recovery.begin(connectionTime(), automatic) ?: return
        ConnectionDiagnostics.event("connection_attempt", JSONObject()
            .put("automatic", automatic).put("generation", token).put("foreground", inForeground)
            .put("serviceActive", ConnectionKeepAliveService.isActive()), ConnectionDiagnostics.networkSnapshot(getApplication()))
        if (!automatic) reconnectJob?.cancel()
        connecting = true
        synchronizationJob?.cancel()
        synchronizing = false
        error = ""
        // A foreground reconnect replaces the dead SSH socket, but must not make an
        // update the user already started disappear from the UI.
        cancelUpdates(preserveState = preserveUpdateState)
        connected = false
        readyThreadIds.clear()
        client?.let { previous ->
            previous.close("connect_replaced_previous")
        }
        sending.clear()
        requests.clear()
        settings.edit().putString("host", host.trim()).putString("port", port)
            .putString("username", username.trim()).putString("cwd", cwd)
            .putString("executionMode", defaultMode.name).apply()
        runCatching { secretsForProfile()?.put("passphrase", passphrase) }
        status = "正在建立 SSH 安全连接…"
        lateinit var connection: SshCodexClient
        connectionStage = "connect-start"
        val profile = selectedProfile ?: run { error = "服务器配置已失效，请重新登录。"; return }
        connection = SshCodexClient(host.trim(), validPort, username.trim(), privateKey, passphrase,
            expectedHostKeyFingerprint = profile.hostKeyFingerprint,
            workspaceRoot = profile.workspaceRoot,
            forcePrivateCodexHome = authUser?.role == "member" && profile.id == "andri-workspace",
            onConnectionStage = { stage -> viewModelScope.launch {
                if (client === connection && recovery.isCurrent(token) && connecting) {
                    connectionStage = stage
                    status = connectionStageLabel(stage)
                }
            } }) { event ->
            viewModelScope.launch {
                if (client === connection && recovery.isCurrent(token)) {
                    if (event.has("localError")) recovery.failed(token, connectionTime())
                    handleEvent(event)
                }
            }
        }
        client = connection
        connectionJob = viewModelScope.launch {
            try {
                ConnectionKeepAliveService.hold(getApplication(), connection)
                if (authUser?.role == "member" && profile.id == "andri-workspace") {
                    status = "正在准备你的独立 Andri 工作区…"
                    val publicKey = withContext(Dispatchers.IO) { publicKeyForPrivateKey(privateKey, passphrase) }
                    val fingerprint = authApi.registerMemberSshKey(publicKey)
                    val provisionDeadline = System.nanoTime() + 90_000_000_000L
                    while (!authApi.isMemberSshKeyProvisioned(fingerprint)) {
                        check(System.nanoTime() < provisionDeadline) { "工作区正在初始化，请稍后重试。" }
                        delay(2_000L)
                    }
                }
                awaitConnectionAttempt(abort = { connection.close("connect_attempt_aborted") }) { connection.connect() }
                if (client !== connection || !recovery.isCurrent(token)) return@launch
                connected = true
                connecting = false
                recovery.connected(token, connectionTime())
                ConnectionDiagnostics.event("connection_established", JSONObject()
                    .put("diagnosticId", connection.diagnosticId).put("generation", token)
                    .put("foreground", inForeground).put("serviceActive", ConnectionKeepAliveService.isActive()),
                    ConnectionDiagnostics.networkSnapshot(getApplication()))
                reconnectOnForeground = true
                settings.edit().putBoolean("autoReconnect", true).apply()
                status = "已通过 SSH 连接到 ${host.trim()}"
                synchronizeInBackground(connection, restoreSubscription = true)
                flushPendingChatDiagnostics()
                checkForUpdate()
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) {
                    ConnectionDiagnostics.event("connection_attempt_cancelled", JSONObject()
                        .put("diagnosticId", connection.diagnosticId).put("generation", token)
                        .put("stage", connectionStage).put("foreground", inForeground)
                        .put("reconnectEnabled", reconnectOnForeground))
                    throw e
                }
                viewModelScope.launch(Dispatchers.IO) { connection.close("connect_attempt_failed") }
                if (client === connection && recovery.isCurrent(token)) {
                    ConnectionKeepAliveService.clear(connection)
                    recovery.failed(token, connectionTime())
                    ConnectionDiagnostics.event("connection_attempt_failed", JSONObject()
                        .put("diagnosticId", connection.diagnosticId).put("generation", token)
                        .put("stage", connectionStage).put("foreground", inForeground)
                        .put("errorType", e::class.java.simpleName).put("reason", connectionErrorCategory(e))
                        .put("nextDelayMs", recovery.delayMillis(connectionTime())), ConnectionDiagnostics.networkSnapshot(getApplication()))
                    client = null
                    connected = false
                    error = if (!connectionFailureNeedsAttention(automatic, e)) ""
                        else if (e is TimeoutCancellationException)
                            "连接超时（45 秒）：" + connectionStageLabel(connectionStage).removeSuffix("…") + "。可重试或打开历史版本。"
                        else e.message ?: "连接失败"
                    status = "连接失败，可重试或查看历史版本"
                }
            } finally {
                if (client === connection || client == null) {
                    connecting = false
                    connectionJob = null
                    if (!connected) {
                        if (reconnectOnForeground) scheduleReconnect()
                        else ConnectionKeepAliveService.release(getApplication())
                    }
                }
            }
        }
    }

    fun cancelConnection() {
        ConnectionDiagnostics.event("connection_cancel_requested", JSONObject()
            .put("source", "cancel_button").put("diagnosticId", client?.diagnosticId.orEmpty())
            .put("stage", connectionStage).put("foreground", inForeground))
        reconnectJob?.cancel()
        reconnectJob = null
        recovery.reset()
        connectionJob?.cancel()
        connectionJob = null
        val previous = client
        client = null
        previous?.let {
            ConnectionKeepAliveService.clear(it)
            viewModelScope.launch(Dispatchers.IO) { it.close("cancel_button") }
        }
        connecting = false
        connected = false
        reconnectOnForeground = false
        settings.edit().putBoolean("autoReconnect", false).apply()
        ConnectionKeepAliveService.release(getApplication())
        status = "连接已取消，可修改配置或查看历史版本"
    }

    /** Transport recovery and history synchronization never acquire the UI operation lock. */
    private fun synchronizeInBackground(connection: SshCodexClient, restoreSubscription: Boolean = false) {
        if (synchronizationJob?.isActive == true) return
        lastForegroundSyncAt = connectionTime()
        val restore = activeId
        val selectionGeneration = threadSelectionGeneration
        synchronizing = true
        refreshManager()
        managerPoll?.cancel()
        managerPoll = viewModelScope.launch {
            while (connected && client === connection) {
                delay(30_000)
                if (connected && client === connection && managerOverview?.available == true)
                    refreshManager(automatic = true)
            }
        }
        synchronizationJob = viewModelScope.launch {
            try {
                // Conversation status drives the sidebar, so don't make it wait for
                // the independent model catalogue request on slow connections.
                viewModelScope.launch {
                    runCatching { connection.listModels() }
                        .onSuccess { models -> if (client === connection && connected) applyModels(models) }
                        .onFailure { if (it !is CancellationException) android.util.Log.w("MobileSync", "读取 Codex 模型列表失败", it) }
                }
                // On an already-live connection, thread/list is enough to tell
                // whether the selected conversation changed. Avoid another
                // turns/list read when its server timestamp is unchanged.
                val listedActiveThread = CompletableDeferred<CodexThread?>()
                syncConversationContent(
                    syncList = {
                        try {
                            val revisions = threadReads.snapshot()
                            val rows = connection.listThreads(firstPageOnly = true)
                            listedActiveThread.complete(rows.firstOrNull { it.id == restore })
                            if (client === connection && connected) {
                                // A first page is partial: keep older cached conversations available.
                                replaceThreads(rows, partial = true, revisions = revisions)
                                updateRunningThreads(rows, revisions)
                                // A reconnect does a full list below; that full result is the
                                // source for the newest-five preload. On a live foreground refresh
                                // there is no second list, so use this first page directly.
                                if (!restoreSubscription) {
                                    scheduleThreadPreload(connection, rows, skipHydration = setOfNotNull(restore))
                                }
                                // A reconnect needs a full reconciliation and task recovery.
                                // A foreground refresh on the same live socket only needs the
                                // first page; the full scan and serial resumes add no new data.
                                if (restoreSubscription) {
                                    refreshThreadListInBackground(connection, skipHydration = setOfNotNull(restore))
                                }
                            }
                        } finally {
                            // A failed list read must fall back to fetching the conversation.
                            listedActiveThread.complete(null)
                        }
                    },
                    syncThread = {
                        if (restore != null) {
                            if (restoreSubscription) loadThread(restore, selectionGeneration)
                            else if (restore !in localEmptyThreads) {
                                val listed = listedActiveThread.await()
                                val knownUpdatedAt = lastHydratedUpdatedAt[restore] ?: 0L
                                val unchanged = listed?.updatedAt?.let { it > 0L && it == knownUpdatedAt } == true
                                if (!unchanged) {
                                    val revision = threadReads.revision(restore)
                                    val snapshot = connection.readThread(restore)
                                    if (client === connection && connected) applySnapshot(snapshot, revision)
                                }
                            }
                        }
                    },
                    onFailure = { e ->
                        if (client === connection) error = "同步暂未完成，可继续操作：" + (e.message ?: "未知错误")
                    }
                )
            } finally {
                if (client === connection) synchronizing = false
            }
        }
    }

    private fun updateRunningThreads(rows: List<CodexThread>, revisions: Map<String, Long>) {
        rows.forEach {
            if (!threadReads.accepts(it.id, revisions[it.id] ?: 0L)) return@forEach
            val wasRunning = it.id in running
            val previousTurnId = running[it.id]
            if (it.running) {
                runningConversationRecovery.remember(listOf(it.id))
                running[it.id] = running[it.id] ?: it.turnId
                runningSince.putIfAbsent(it.id, System.currentTimeMillis())
                if (it.turnId.isNotBlank()) latestTurnIds[it.id] = it.turnId
            } else {
                running.remove(it.id)
                runningSince.remove(it.id)
            }
            if (wasRunning != (it.id in running) || previousTurnId != running[it.id]) threadReads.changed(it.id)
        }
    }

    private fun refreshThreadListInBackground(
        connection: SshCodexClient,
        skipHydration: Set<String> = emptySet(),
        force: Boolean = true
    ) {
        runningThreadDiscovery.request(connection, force) {
            val revisions = threadReads.snapshot()
            runCatching { connection.listThreads() }
                .onSuccess { rows ->
                    if (client === connection && connected) {
                        replaceThreads(rows, revisions = revisions)
                        updateRunningThreads(rows, revisions)
                        // replaceThreads retains activity newer than this list read.
                        runningConversationRecovery.retainVisible(threads.mapTo(mutableSetOf()) { it.id })
                        scheduleThreadPreload(connection, rows, skipHydration)
                    }
                }
                .onFailure { if (it !is CancellationException) android.util.Log.w("MobileSync", "后台刷新对话列表失败", it) }
        }
    }

    /**
     * Running and previously running conversations take priority over the newest five.
     * The serial queue merges arrivals while a read is suspended instead of dropping them.
     */
    private fun scheduleThreadPreload(
        connection: SshCodexClient,
        rows: List<CodexThread>,
        skipHydration: Set<String> = emptySet()
    ) {
        if (client !== connection || !connected) return
        val ids = runningConversationRecovery.candidates(rows, RECENT_THREAD_PRELOAD_LIMIT)
            .filter { id ->
                id.isNotBlank() && id !in skipHydration && id != activeId &&
                    (id !in readyThreadIds || runningConversationRecovery.contains(id) && id !in running) &&
                    id != openingThreadId && !threadReads.isArchived(id)
            }
        threadPreloads.enqueue(connection, ids)
    }

    private suspend fun preloadThread(connection: SshCodexClient, id: String) {
        if (client !== connection || !connected || !connection.isAlive() || threadReads.isArchived(id)) return
        if (openingThreadId == id || activeId == id) return
        val alreadyReady = id in readyThreadIds
        if (alreadyReady && (!runningConversationRecovery.contains(id) || id in running)) return
        try {
            val saved = savedExecution(id)
            val revision = threadReads.revision(id)
            val result = if (alreadyReady) connection.readThread(id)
                else connection.resumeThread(id, if (hasPendingExecution(id)) null else saved)
            if (client !== connection || !connected || threadReads.isArchived(id)) return
            if (id !in readyThreadIds) readyThreadIds += id
            val fallback = saved ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
            if (!hasPendingExecution(id)) threadExecution[id] = executionOptions(result, fallback)
            applySnapshot(result, revision)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            android.util.Log.w("MobileSync", "后台预加载进行中任务失败", e)
        }
    }

    private fun scheduleReconnect() {
        if (authUser == null) return
        if ((!inForeground && !ConnectionKeepAliveService.isActive()) || !reconnectOnForeground || reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            retryConnection(
                shouldRetry = { (inForeground || ConnectionKeepAliveService.isActive()) && reconnectOnForeground && !connected },
                delayMillis = { recovery.delayMillis(connectionTime()).coerceAtLeast(2_000) },
                onWaiting = { wait ->
                    ConnectionDiagnostics.event("reconnect_wait", JSONObject().put("delayMs", wait)
                        .put("foreground", inForeground).put("serviceActive", ConnectionKeepAliveService.isActive()))
                    status = "连接中断，${wait / 1000} 秒后自动重连"
                },
                attempt = {
                    if (connectionJob?.isActive != true) {
                        connect(preserveUpdateState = true, automatic = true)
                    }
                    connectionJob?.join()
                }
            )
        }
    }

    /** Called on the main thread by the service, including after process recreation. */
    fun maintainBackgroundConnection(networkChanged: Boolean = false) {
        if (authUser == null) return
        if (networkChanged || connected && client?.isAlive() != true) ConnectionDiagnostics.event("maintenance_recovery", JSONObject()
            .put("networkChanged", networkChanged).put("connected", connected).put("foreground", inForeground)
            .put("connectionJobActive", connectionJob?.isActive == true), ConnectionDiagnostics.networkSnapshot(getApplication()))
        if (!reconnectOnForeground) return
        if (networkChanged || connected && client?.isAlive() != true) {
            ConnectionDiagnostics.event("connection_cancel_requested", JSONObject()
                .put("source", "background_maintenance")
                .put("diagnosticId", client?.diagnosticId.orEmpty()).put("networkChanged", networkChanged)
                .put("connected", connected).put("connecting", connecting))
            reconnectJob?.cancel()
            reconnectJob = null
            recovery.reset() // Reject events from the socket tied to the previous network.
            connectionJob?.cancel()
            connectionJob = null
            handleEvent(JSONObject().put("localError", if (networkChanged) "网络已切换，正在恢复连接" else "连接已失效，正在恢复连接"))
        } else if (!connected && connectionJob?.isActive != true) {
            scheduleReconnect()
        } else if (connected) {
            client?.let { refreshThreadListInBackground(it, force = false) }
        }
    }

    fun disconnect() {
        managerPoll?.cancel()
        managerRequestGeneration++
        managerLoading = false
        closeManagerPage()
        ConnectionDiagnostics.event("user_disconnect", JSONObject().put("connected", connected).put("foreground", inForeground))
        runningConversationRecovery.remember(running.keys.toList())
        resetActions()
        flushAllAgentDeltas()
        reconnectJob?.cancel()
        reconnectJob = null
        recovery.reset()
        connectionJob?.cancel()
        synchronizationJob?.cancel()
        connecting = false
        synchronizing = false
        cancelUpdates()
        reconnectOnForeground = false
        settings.edit().putBoolean("autoReconnect", false).apply()
        client?.let { connection ->
            ConnectionKeepAliveService.release(getApplication(), connection)
            connection.close("user_disconnect")
        }
        ConnectionKeepAliveService.release(getApplication())
        client = null
        connected = false
        readyThreadIds.clear()
        running.clear()
        runningSince.clear()
        sending.clear()
        requests.clear()
        status = "已断开连接"
    }

    private fun upsert(thread: CodexThread) {
        if (threadReads.isArchived(thread.id)) return
        val index = threads.indexOfFirst { it.id == thread.id }
        val previous = threads.getOrNull(index)
        val incoming = thread.withKnownTitle(threadNames[thread.id])
        if (index < 0) threads.add(0, incoming) else threads[index] = incoming.copy(
            model = incoming.model.ifBlank { previous?.model.orEmpty() },
            cwd = incoming.cwd.ifBlank { previous?.cwd.orEmpty() },
            updatedAt = incoming.updatedAt.takeIf { it > 0L } ?: previous?.updatedAt ?: 0L)
    }

    private fun promoteThread(id: String) {
        val index = threads.indexOfFirst { it.id == id }
        if (index > 0) threads.add(0, threads.removeAt(index))
    }

    private fun applySnapshot(result: JSONObject, revision: Long? = null) {
        val thread = result.optJSONObject("thread") ?: return
        val row = parseThread(thread, result.text("model"))
        if (row.id.isBlank() || threadReads.isArchived(row.id)) return
        val applyActivity = revision == null || threadReads.accepts(row.id, revision)
        if (applyActivity && row.updatedAt > 0L) lastHydratedUpdatedAt[row.id] = row.updatedAt
        val old = messages[row.id].orEmpty()
        val history = parseMessages(thread)
        val merged = mergeHistory(history, old, latestPage = true,
            activeTurnId = if (applyActivity) row.turnId else running[row.id].orEmpty(), preferCurrent = !applyActivity)
        upsert(if (applyActivity) row else row.copy(running = row.id in running, turnId = running[row.id].orEmpty()))
        val wasRunning = row.id in running
        val previousTurnId = running[row.id]
        if (applyActivity && row.running) {
            running[row.id] = row.turnId
            runningSince.putIfAbsent(row.id, System.currentTimeMillis())
        } else if (applyActivity) {
            running.remove(row.id)
            runningSince.remove(row.id)
        }
        if (applyActivity && (wasRunning != (row.id in running) || previousTurnId != running[row.id])) threadReads.changed(row.id)
        val historyIds = history.map { it.id }.filter { it.isNotBlank() }.toSet()
        val serverOrderMismatch = merged.filter { it.id in historyIds }.map { it.id } !=
            history.filter { it.id.isNotBlank() }.map { it.id }
        recordChatDiagnostic("history.snapshot", row.id, "", JSONObject()
            .put("serverLineCount", history.size)
            .put("cachedLineCount", old.size)
            .put("mergedLineCount", merged.size)
            .put("serverOrderMismatch", serverOrderMismatch)
            .put("serverTail", diagnosticLineIds(history))
            .put("mergedTail", diagnosticLineIds(merged)))
        if (serverOrderMismatch) {
            recordChatDiagnostic("history.order_mismatch", row.id, "")
            uploadChatDiagnostic("history_order_mismatch", row.id)
        }
        messages[row.id] = merged
        if (applyActivity && activeId == row.id && !row.running) maybeGenerateThreadTitle(row.id)
        if (applyActivity) {
            runningConversationRecovery.hydrated(row.id, row.running)
            (history.lastOrNull { it.turnId.isNotBlank() }?.turnId
                ?: old.lastOrNull { it.turnId.isNotBlank() }?.turnId)
                ?.let { latestTurnIds[row.id] = it }
            if (row.running && row.turnId.isNotBlank()) latestTurnIds[row.id] = row.turnId
        }
        if (row.id !in historyCursors) historyCursors[row.id] = result.text("historyCursor")
    }

    private fun maybeGenerateThreadTitle(id: String) {
        if (!needsGeneratedThreadTitle(threads.firstOrNull { it.id == id }, threadNames[id]) || id in running ||
            threadReads.isArchived(id) || operationPending("修改对话名称", id)) return
        val firstPrompt = messages[id].orEmpty().firstOrNull { it.role == "user" && it.text.isNotBlank() }?.text.orEmpty()
        val titleClient = client
        if (firstPrompt.isBlank() || titleClient == null) return
        val titleModel = threads.firstOrNull { it.id == id }?.model?.ifBlank { model } ?: model
        val titleOptions = threadExecution[id] ?: savedExecution(id) ?: currentExecution
        viewModelScope.launch {
            try {
                threadTitleGenerator.generate(id,
                    canWrite = {
                        client === titleClient && connected && !threadReads.isArchived(id) &&
                            !operationPending("修改对话名称", id) &&
                            needsGeneratedThreadTitle(threads.firstOrNull { it.id == id }, threadNames[id])
                    },
                    createTitle = {
                        recordChatDiagnostic("title_generation_started", id, "", JSONObject().put("model", titleModel))
                        titleClient.generateThreadTitle(firstPrompt, titleModel, titleOptions)
                    }
                ) { title ->
                    titleClient.renameThread(id, title)
                    requireCurrent(titleClient)
                    if (!threadReads.isArchived(id) && !operationPending("修改对话名称", id) &&
                        (threadNames[id].isNullOrBlank() || threadNames[id] == title)) {
                        threadNames[id] = title
                        threads.firstOrNull { it.id == id }?.let { upsert(it.withKnownTitle(title)) }
                        recordChatDiagnostic("title_generation_completed", id, "", JSONObject().put("title", title))
                    }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                if (client === titleClient) {
                    recordChatDiagnostic("title_generation_failed", id, "", JSONObject()
                        .put("reason", failure.message.orEmpty().take(160)))
                    uploadChatDiagnostic("title_generation_failed", id)
                }
            }
        }
    }

    private fun diagnosticLineIds(lines: List<ChatLine>): JSONArray = JSONArray().apply {
        lines.takeLast(4).forEach { line ->
            put(JSONObject().put("id", line.id).put("turnId", line.turnId).put("role", line.role))
        }
    }

    private fun recordChatDiagnostic(step: String, threadId: String, turnId: String, detail: JSONObject = JSONObject()) {
        val row = JSONObject().put("at", System.currentTimeMillis()).put("step", step)
            .put("threadId", threadId).put("turnId", turnId).put("detail", detail)
        synchronized(chatDiagnosticTrail) {
            val events = chatDiagnosticTrail.getOrPut(threadId) { mutableListOf() }
            events += row
            if (events.size > 16) events.removeAt(0)
        }
    }

    private fun hasRecentMobileTurnRequest(threadId: String): Boolean {
        val cutoff = System.currentTimeMillis() - 30_000
        return synchronized(chatDiagnosticTrail) {
            chatDiagnosticTrail[threadId].orEmpty().any { event ->
                val step = event.text("step")
                event.optLong("at") >= cutoff && step in setOf(
                    "composer.turn.start.request", "queue.start.request")
            }
        }
    }

    private fun uploadChatDiagnostic(reason: String, threadId: String) {
        val connection = client ?: return
        if (!connected) {
            pendingChatDiagnosticReasons[threadId] = reason
            return
        }
        val now = System.currentTimeMillis()
        val previous = lastChatDiagnosticUpload[threadId] ?: 0L
        if (now - previous < 60_000) return
        lastChatDiagnosticUpload[threadId] = now
        val trace = synchronized(chatDiagnosticTrail) { chatDiagnosticTrail[threadId].orEmpty().toList() }
        val report = JSONObject().put("type", "chat_timeline_trace").put("time", now)
            .put("appVersion", BuildConfig.VERSION_NAME).put("reason", reason)
            .put("threadId", threadId).put("activeTurnId", running[threadId].orEmpty())
            .put("latestTurnId", latestTurnIds[threadId].orEmpty())
        val events = JSONArray().apply { trace.forEach { put(JSONObject(it.toString())) } }
        report.put("events", events)
        while (report.toString().toByteArray(Charsets.UTF_8).size > 3_500 && events.length() > 1) {
            events.remove(0)
        }
        viewModelScope.launch {
            runCatching { connection.reportDiagnostic(report) }
                .onFailure { android.util.Log.w("MobileDiagnostics", "Unable to upload chat timeline trace", it) }
        }
    }

    private fun flushPendingChatDiagnostics() {
        val pending = pendingChatDiagnosticReasons.toMap()
        pendingChatDiagnosticReasons.clear()
        pending.forEach { (threadId, reason) -> uploadChatDiagnostic(reason, threadId) }
    }

    private fun syncThreadTimeline(id: String, diagnosticReason: String = "") {
        val connection = client ?: return
        if (!connected || !timelineSyncing.add(id)) return
        viewModelScope.launch {
            try {
                val revision = threadReads.revision(id)
                val result = connection.readThread(id)
                if (client === connection) {
                    applySnapshot(result, revision)
                    if (diagnosticReason.isNotBlank()) uploadChatDiagnostic(diagnosticReason, id)
                }
            } catch (e: Exception) {
                if (e !is CancellationException && client === connection) {
                    reportChatError(e.message.orEmpty(), "同步历史消息失败", id)
                }
            } finally {
                timelineSyncing.remove(id)
            }
        }
    }

    private suspend fun loadThread(id: String, selectionGeneration: Int? = null) {
        fun maySelectThread() = selectionGeneration == null || selectionGeneration == threadSelectionGeneration
        if (threadReads.isArchived(id)) return
        if (maySelectThread()) settings.getString("thread.$id.nextModel", null)?.let { model = it }
        if (!drafts.containsKey(id)) drafts[id] = settings.getString("draft.$id", "").orEmpty()
        val connection = checkNotNull(client) { "SSH 已断开" }
        if (id in localEmptyThreads && id !in listedThreadIds) {
            if (id !in readyThreadIds) readyThreadIds += id
            if (maySelectThread()) activeId = id
            threadExecution[id] = savedExecution(id) ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
            if (maySelectThread()) settings.edit().putString("lastThreadId", id).apply()
            return
        }
        // Queue state is secondary to opening the conversation. Fetch it in parallel
        // so a slow queue/list request does not hold up thread/resume and the chat UI.
        refreshQueueInBackground(id, connection)
        val saved = savedExecution(id)
        val revision = threadReads.revision(id)
        var result = try {
            connection.resumeThread(id, if (hasPendingExecution(id)) null else saved)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (id !in localEmptyThreads) throw e
            // The server may not persist an empty thread until its first message.
            if (maySelectThread()) activeId = id
            threadExecution[id] = saved ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
            if (maySelectThread()) settings.edit().putString("lastThreadId", id).apply()
            return
        }
        val actual = executionOptions(result, saved ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort))
        if (client !== connection || !connected || threadReads.isArchived(id)) return
        if (saved != null && !hasPendingExecution(id) && actual != saved && threadReads.accepts(id, revision) &&
            id !in running && id !in sending && id !in queueSubmitting && !parseThread(result.getJSONObject("thread")).running) {
            result = connection.updateThreadSettings(id, saved)
        }
        if (client !== connection || !connected || threadReads.isArchived(id)) return
        if (id !in readyThreadIds) readyThreadIds += id
        applySnapshot(result, revision)
        threadExecution[id] = if (hasPendingExecution(id)) threadExecution[id] ?: savedExecution(id) ?: actual
            else executionOptions(result, saved ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort))
        if (maySelectThread()) {
            activeId = id
            model = settings.getString("thread.$id.nextModel", null)
                ?: result.text("model").ifBlank { model }
            settings.edit().putString("lastThreadId", id).apply()
            if (connected) startNativeQueueIfIdle(id)
        }
    }

    fun openThread(id: String) {
        closeManagerPage()
        if (threadReads.isArchived(id)) return
        model = settings.getString("thread.$id.nextModel", null)
            ?: threads.firstOrNull { it.id == id }?.model?.takeIf { it.isNotBlank() } ?: model
        val selectionGeneration = ++threadSelectionGeneration
        threadOpenJob?.cancel()
        threadOpenJob = null
        if (!drafts.containsKey(id)) drafts[id] = settings.getString("draft.$id", "").orEmpty()
        bindPendingSharedFiles(id)
        clearTaskStatus(id)
        if (messages.containsKey(id)) {
            activeId = id
            openingThreadId = null
            threadOpenError = ""
            settings.edit().putString("lastThreadId", id).apply()
            if (connected) retryThreadSync(id, selectionGeneration)
            return
        }
        if (!connected || client?.isAlive() != true) {
            if (threads.none { it.id == id }) return
            activeId = id
            openingThreadId = null
            threadOpenError = ""
            settings.edit().putString("lastThreadId", id).apply()
            status = "显示本地缓存；连接恢复后会同步"
            return
        }
        threadOpenJob?.cancel()
        activeId = id
        openingThreadId = id
        threadOpenError = ""
        error = ""
        status = "正在加载对话…"
        val openStartedAt = System.nanoTime()
        recordChatDiagnostic("thread_open_started", id, "", JSONObject()
            .put("cached", messages.containsKey(id)))
        threadOpenJob = viewModelScope.launch {
            try {
                loadThread(id, selectionGeneration)
                recordChatDiagnostic("thread_open_completed", id, "", JSONObject()
                    .put("elapsedMs", (System.nanoTime() - openStartedAt) / 1_000_000))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val message = e.message?.takeIf { it.isNotBlank() } ?: "加载对话失败"
                recordChatDiagnostic("thread_open_failed", id, "", JSONObject()
                    .put("elapsedMs", (System.nanoTime() - openStartedAt) / 1_000_000)
                    .put("reason", message.take(200)))
                uploadChatDiagnostic("thread_open_failed", id)
                if (openingThreadId == id && selectionGeneration == threadSelectionGeneration)
                    threadOpenError = message
            } finally {
                if (openingThreadId == id && selectionGeneration == threadSelectionGeneration) {
                    openingThreadId = null
                }
            }
        }
    }

    fun retryThreadSync(id: String) {
        retryThreadSync(id, threadSelectionGeneration)
    }

    private fun retryThreadSync(id: String, selectionGeneration: Int) {
        if (id in syncingThreadIds || openingThreadId == id) return
        val connection = client
        if (!connected || connection?.isAlive() != true) {
            recordChatDiagnostic("thread_sync_retry_reconnect", id, "")
            status = "连接已中断，正在重新连接…"
            connect(automatic = false)
            return
        }
        threadOpenJob?.cancel()
        syncingThreadIds += id
        error = ""
        status = "正在重新同步当前对话…"
        recordChatDiagnostic("thread_sync_retry_started", id, "")
        threadOpenJob = viewModelScope.launch {
            try {
                loadThread(id, selectionGeneration)
                recordChatDiagnostic("thread_sync_retry_completed", id, "")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val message = e.message?.takeIf { it.isNotBlank() } ?: "同步对话失败"
                recordChatDiagnostic("thread_sync_retry_failed", id, "", JSONObject().put("reason", message.take(200)))
                reportChatError(message, "同步对话失败", id)
            } finally {
                syncingThreadIds.remove(id)
            }
        }
    }

    fun newThread() {
        if (operationPending("新建对话", null)) return
        val selection = ++threadSelectionGeneration
        val options = ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
        val selectedModel = model
        operation("新建对话", null) { connection ->
            val result = connection.startThread(options, selectedModel, workspaceDynamicTools())
            requireCurrent(connection)
            applySnapshot(result)
            val id = result.getJSONObject("thread").getString("id")
            if (id !in readyThreadIds) readyThreadIds += id
            localEmptyThreads += id
            localThreadIds += id
            settings.edit().putBoolean("thread.$id.localThread", true)
                .putBoolean("thread.$id.workspaceTools", true)
                .putBoolean("thread.$id.localEmpty", true)
                .putString("thread.$id.title", "新对话")
                .putString("thread.$id.model", selectedModel)
                .putString("thread.$id.nextModel", selectedModel)
                .putString("thread.$id.cwd", options.cwd).apply()
            rememberExecution(id, executionOptions(result, options))
            if (selection == threadSelectionGeneration) {
                activeId = id
                bindPendingSharedFiles(id)
                settings.edit().putString("lastThreadId", id).apply()
            }
        }
    }

    fun renameActiveThread(name: String) {
        val id = activeId ?: return
        val cleaned = name.trim().take(120)
        if (cleaned.isBlank() || cleaned == activeThread?.title) return
        operation("修改对话名称", id) { connection ->
            connection.renameThread(id, cleaned)
            requireCurrent(connection)
            threadNames[id] = cleaned
            threads.firstOrNull { it.id == id }?.let { upsert(it.withKnownTitle(cleaned)) }
        }
    }

    fun back() {
        threadSelectionGeneration++
        threadOpenJob?.cancel()
        threadOpenJob = null
        openingThreadId = null
        threadOpenError = ""
        activeId = null
        error = ""
    }

    fun editGlobalInstructions(text: String) {
        globalInstructionsDraft = text
        globalInstructionsMessage = ""
    }

    fun loadGlobalInstructions() {
        if (globalInstructionsBusy) return
        val connection = client ?: run { globalInstructionsError = "SSH 已断开，请重新连接"; return }
        globalInstructionsBusy = true
        globalInstructionsError = ""
        globalInstructionsMessage = ""
        globalInstructionsDocument = null
        actions.launch {
            try {
                val document = connection.readGlobalInstructions()
                check(client === connection && connected) { "SSH 连接已变更，请重新读取" }
                globalInstructionsDocument = document
                globalInstructionsDraft = document.content
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                globalInstructionsError = "读取失败：" + (e.message ?: "未知错误")
            } finally { if (client === connection) globalInstructionsBusy = false }
        }
    }

    fun saveGlobalInstructions() {
        if (globalInstructionsBusy) return
        val connection = client ?: run { globalInstructionsError = "SSH 已断开，请重新连接后保存"; return }
        val original = globalInstructionsDocument ?: return
        val text = globalInstructionsDraft
        globalInstructionsBusy = true
        globalInstructionsError = ""
        globalInstructionsMessage = ""
        actions.launch {
            try {
                check(client === connection && connected) { "SSH 连接已变更，请重新读取" }
                val actual = connection.saveGlobalInstructions(original, text)
                check(client === connection && connected) { "SSH 连接已变更，请重新读取以确认保存结果" }
                globalInstructionsDocument = actual
                if (globalInstructionsDraft == text) globalInstructionsDraft = actual.content
                globalInstructionsMessage = "已保存到服务器。请新建对话使用更新后的指令。"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                globalInstructionsError = "保存失败：" + (e.message ?: "未知错误")
            } finally { if (client === connection) globalInstructionsBusy = false }
        }
    }

    fun browseWorkspace(path: String = currentExecution.cwd) {
        val connection = client ?: run { workspaceError = "SSH 已断开，请重新连接后浏览"; return }
        val generation = ++workspaceReadGeneration
        workspaceReadJob?.cancel()
        workspaceBusy = true
        workspaceError = ""
        workspaceReadJob = actions.launch {
            try {
                val listing = connection.listDirectory(path)
                requireCurrent(connection)
                if (generation == workspaceReadGeneration) workspaceListing = listing
            }
            catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == workspaceReadGeneration) workspaceError = "无法读取工作区：" + (e.message ?: "未知错误")
            }
            finally { if (generation == workspaceReadGeneration) workspaceBusy = false }
        }
    }

    fun showWorkspaceError(message: String) {
        workspaceError = message
        projectFilesError = message
    }

    fun clearWorkspaceError() {
        workspaceError = ""
    }

    fun createWorkspaceFolder(name: String, done: (String) -> Unit = {}) {
        val connection = client ?: return
        val parent = workspaceListing?.path ?: currentExecution.cwd
        if (workspaceCreating) return
        workspaceCreating = true
        workspaceError = ""
        val generation = workspaceReadGeneration
        actions.launch {
            try {
                val created = connection.createDirectory(parent, name.trim())
                requireCurrent(connection)
                if (generation == workspaceReadGeneration) {
                    workspaceReadGeneration++
                    workspaceReadJob?.cancel()
                    workspaceBusy = false
                    workspaceListing = created
                }
                done(created.path)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                workspaceError = "新建项目失败：" + (e.message ?: "未知错误")
            } finally { if (client === connection) workspaceCreating = false }
        }
    }

    fun saveExecution(options: ExecutionOptions, done: () -> Unit) {
        val connection = client ?: run { workspaceError = "SSH 已断开，请重新连接后保存"; return }
        val id = activeId
        val key = id ?: "__defaults__"
        if (key in executionSaving) return
        executionSaving += key
        workspaceError = ""
        actions.launch {
            try {
                options.params() // Validate before contacting the server.
                workspaceStatus = "正在校验所选目录…"
                val path = connection.resolveDirectory(options.cwd)
                val selected = options.copy(cwd = path)
                check(client === connection && connected) { "SSH 连接已变更，请重试" }
                if (id == null) {
                    cwd = path
                    defaultMode = selected.mode
                    defaultReasoningEffort = selected.effort
                    settings.edit().putString("cwd", path).putString("executionMode", defaultMode.name)
                        .putString("reasoningEffort", defaultReasoningEffort).apply()
                    workspaceStatus = "已保存新对话的默认设置"
                } else {
                    check(!threadReads.isArchived(id)) { "该会话已归档，请选择其他会话" }
                    markExecutionPending(id, selected)
                    // Running turns retain their execution boundary. The next turn/queue start applies this choice.
                    workspaceStatus = "已保存，将在下一次发送或排队任务启动时生效"
                }
                done()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                workspaceError = "保存失败：" + (e.message ?: "未知错误")
            } finally { if (client === connection) executionSaving.remove(key) }
        }
    }

    fun reportChatError(value: String, stage: String, id: String? = activeId, turnId: String = "", eventId: String = "") {
        if (value.isBlank()) return
        if (id.isNullOrBlank()) { error = "$stage：$value"; return }
        val current = messages[id].orEmpty()
        if (current.any { it.role == "error" && it.stage == stage && it.turnId == turnId && it.text == value }) return
        messages[id] = upsertChat(current, chatFailure(current, value, stage, turnId, eventId))
    }

    fun importImages(images: List<IncomingImage>) {
        val id = activeId ?: return
        check(images.isNotEmpty()) { "请选择图片" }
        val current = imageAttachments[id].orEmpty()
        check(current.size + images.size <= 10) { "一次最多添加 10 张图片" }
        check(images.sumOf { it.bytes.size.toLong() } <= 30L * 1024 * 1024) { "本次所选图片总大小需小于 30 MB" }
        val additions = images.map { image ->
            check(image.bytes.isNotEmpty() && image.bytes.size <= 10 * 1024 * 1024) { "每张图片需小于 10 MB" }
            check(image.mimeType.startsWith("image/")) { "请选择图片文件" }
            val encoded = Base64.encodeToString(image.bytes, Base64.NO_WRAP)
            ImageAttachment("data:${image.mimeType};base64,$encoded", image.label.take(80))
        }
        val estimatedTotalBytes = (current + additions).sumOf { attachment ->
            attachment.dataUrl.substringAfter(',', "").length * 3L / 4L
        }
        check(estimatedTotalBytes <= 30L * 1024 * 1024) { "本次图片总大小需小于 30 MB" }
        imageAttachments[id] = current + additions
        videoAttachments.remove(id)
        error = ""
    }

    fun importVideo(file: File, label: String) {
        val id = activeId ?: return
        check(file.isFile && file.length() in 1..SshCodexClient.MAX_CHAT_VIDEO_BYTES) { "视频文件无效或超过 4 GB" }
        check(label.substringAfterLast('.', "").lowercase() in SshCodexClient.VIDEO_EXTENSIONS) { "暂不支持该视频格式" }
        videoAttachments[id] = VideoAttachment(file, label.take(100), file.length())
        imageAttachments.remove(id)
        error = ""
    }

    fun removeVideo() { activeId?.let(videoAttachments::remove) }

    fun importSharedFile(file: File, label: String, mimeType: String) {
        check(file.isFile && file.length() in 1..SshCodexClient.MAX_SHARED_FILE_BYTES) { "共享文件无效或超过 512 MB" }
        val id = activeId ?: PENDING_SHARED_FILES
        val current = sharedFileAttachments[id].orEmpty()
        check(current.size < 20) { "一次最多添加 20 个文件" }
        check(current.sumOf { it.sizeBytes } + file.length() <= SshCodexClient.MAX_SHARED_FILE_BYTES) { "一次分享的文件总大小不能超过 512 MB" }
        sharedFileAttachments[id] = current + SharedFileAttachment(file, label.take(180), file.length(), mimeType)
        persistSharedFiles()
        error = ""
    }

    fun removeSharedFile(index: Int) {
        val id = activeId ?: PENDING_SHARED_FILES
        val rows = sharedFileAttachments[id].orEmpty()
        rows.getOrNull(index)?.file?.let { file ->
            if (submittingComposers.values.none { pending -> pending.files.any { it.file == file } }) file.delete()
        }
        sharedFileAttachments[id] = rows.filterIndexed { position, _ -> position != index }
        persistSharedFiles()
    }

    fun sharedFilesFor(id: String): List<SharedFileAttachment> = sharedFileAttachments[id].orEmpty()

    private fun bindPendingSharedFiles(id: String) {
        val pending = sharedFileAttachments.remove(PENDING_SHARED_FILES).orEmpty()
        if (pending.isNotEmpty()) {
            sharedFileAttachments[id] = sharedFileAttachments[id].orEmpty() + pending
            persistSharedFiles()
        }
        val pendingContext = contextReferences.remove(PENDING_SHARED_FILES).orEmpty()
        if (pendingContext.isNotEmpty()) {
            contextReferences[id] = contextReferences[id].orEmpty() + pendingContext
            persistContextReferences()
        }
    }

    fun contextFor(id: String): List<ContextReference> = contextReferences[id].orEmpty()

    fun addContextReference(label: String, prompt: String) {
        val id = activeId ?: PENDING_SHARED_FILES
        val current = contextReferences[id].orEmpty()
        check(current.size < 20) { "一次最多添加 20 项上下文" }
        contextReferences[id] = current + ContextReference(java.util.UUID.randomUUID().toString(),
            label.take(180).ifBlank { "上下文" }, prompt.take(24_000))
        persistContextReferences()
    }

    fun addWorkspaceFileContext(path: String, label: String) {
        addContextReference(label, "服务器工作区文件：$path\n请阅读该文件，并按本次任务需要进行修改。")
    }

    fun removeContextReference(referenceId: String) {
        val id = activeId ?: PENDING_SHARED_FILES
        contextReferences[id] = contextReferences[id].orEmpty().filterNot { it.id == referenceId }
        persistContextReferences()
    }

    fun importSharedText(text: String, title: String = "") {
        val value = text.trim().take(20_000)
        if (value.isBlank()) return
        val url = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE).find(value)?.value?.trimEnd('.', ',', ')', ']')
        val label = title.takeIf { it.isNotBlank() }?.take(160)
            ?: url?.substringAfter("//")?.substringBefore('/')?.take(120)
            ?: "分享的文字"
        val prompt = if (url != null) "网页上下文：$label\nURL：$url\n请尝试读取网页内容；若无法访问，再使用分享附带的文字。\n$value"
            else "分享的文字上下文：\n$value"
        addContextReference(label, prompt)
    }

    private fun restoreContextReferences() {
        val root = runCatching { JSONObject(settings.getString("contextReferences", "{}").orEmpty()) }.getOrNull() ?: return
        root.keys().forEach { threadId ->
            val rows = root.optJSONArray(threadId) ?: return@forEach
            contextReferences[threadId] = buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.optJSONObject(index) ?: continue
                    val prompt = row.optString("prompt").take(24_000)
                    if (prompt.isNotBlank()) add(ContextReference(row.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        row.optString("label", "上下文"), prompt))
                }
            }.take(20)
        }
    }

    private fun persistContextReferences() {
        val root = JSONObject().apply {
            contextReferences.forEach { (threadId, rows) ->
                put(threadId, JSONArray().apply { rows.take(20).forEach { row -> put(JSONObject()
                    .put("id", row.id).put("label", row.label).put("prompt", row.prompt)) } })
            }
        }
        settings.edit().putString("contextReferences", root.toString()).apply()
    }

    private fun restoreSharedFiles() {
        val root = runCatching { JSONObject(settings.getString("sharedFiles", "{}").orEmpty()) }.getOrNull() ?: return
        val allowed = File(getApplication<Application>().cacheDir, "shared-files").canonicalPath + "/"
        root.keys().forEach { threadId ->
            val rows = root.optJSONArray(threadId) ?: return@forEach
            val restored = buildList {
                for (index in 0 until rows.length()) {
                    val row = rows.optJSONObject(index) ?: continue
                    val file = runCatching { File(row.getString("path")).canonicalFile }.getOrNull() ?: continue
                    if (!file.path.startsWith(allowed) || !file.isFile || file.length() !in 1..SshCodexClient.MAX_SHARED_FILE_BYTES) continue
                    add(SharedFileAttachment(file, row.optString("label", file.name), file.length(),
                        row.optString("mimeType", "application/octet-stream")))
                }
            }
            if (restored.isNotEmpty()) sharedFileAttachments[threadId] = restored
        }
    }

    private fun persistSharedFiles() {
        val root = JSONObject().apply {
            sharedFileAttachments.forEach { (threadId, rows) ->
                put(threadId, JSONArray().apply {
                    rows.filter { it.file.isFile }.forEach { file -> put(JSONObject()
                        .put("path", file.file.absolutePath).put("label", file.label).put("mimeType", file.mimeType)) }
                })
            }
        }
        settings.edit().putString("sharedFiles", root.toString()).apply()
    }

    suspend fun cacheWorkspaceFile(path: String, baseDirectory: String): File {
        val connection = client ?: error("SSH 已断开，无法读取工作区文件")
        val (destination, name) = withContext(Dispatchers.IO) {
            val directory = File(getApplication<Application>().cacheDir, "workspace-files").apply { mkdirs() }
            val label = path.substringAfterLast('/').substringAfterLast('\\').ifBlank { "workspace-file" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
            val file = File(directory, java.util.UUID.randomUUID().toString() + "-" + label)
            file to connection.downloadWorkspaceFile(path, baseDirectory, file)
        }
        downloadedWorkspaceFileName = name
        downloadedWorkspaceFile = destination
        return destination
    }

    fun browseProjectFiles(path: String = currentExecution.cwd) {
        loadProjectFiles(path)
    }

    fun loadGitDiff(path: String = currentExecution.cwd) {
        val connection = client ?: return
        val generation = ++gitDiffGeneration
        gitDiffJob?.cancel()
        gitDiffBusy = true
        gitDiffError = ""
        if (gitDiffPath != path) { gitDiff = ""; gitDiffLoaded = false }
        gitDiffPath = path
        gitDiffJob = actions.launch {
            try {
                val diff = connection.readGitDiff(path)
                requireCurrent(connection)
                if (generation == gitDiffGeneration) { gitDiff = diff; gitDiffLoaded = true }
            }
            catch (e: Exception) { if (e !is CancellationException && generation == gitDiffGeneration) gitDiffError = e.message.orEmpty() }
            finally { if (generation == gitDiffGeneration) gitDiffBusy = false }
        }
    }

    fun loadProjectFiles(path: String = currentExecution.cwd) {
        val connection = client ?: run { projectFilesError = "SSH 已断开，请重新连接后浏览"; return }
        val generation = ++projectFilesGeneration
        projectFilesJob?.cancel()
        fileBrowserPath = path
        projectFilesBusy = true
        projectFilesError = ""
        projectFilesJob = actions.launch {
            try {
                val listing = connection.listDirectory(path)
                requireCurrent(connection)
                if (generation == projectFilesGeneration) {
                    projectFilesListing = listing
                    fileBrowserPath = listing.path
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (generation == projectFilesGeneration) projectFilesError = e.message.orEmpty()
            } finally { if (generation == projectFilesGeneration) projectFilesBusy = false }
        }
    }

    fun clearDownloadedWorkspaceFile() {
        downloadedWorkspaceFile?.delete()
        downloadedWorkspaceFile = null
        downloadedWorkspaceFileName = ""
    }

    fun removeImage(index: Int? = null) {
        val id = activeId ?: return
        if (index == null) imageAttachments.remove(id)
        else {
            val remaining = imageAttachments[id].orEmpty().filterIndexed { itemIndex, _ -> itemIndex != index }
            if (remaining.isEmpty()) imageAttachments.remove(id) else imageAttachments[id] = remaining
        }
    }

    /** UI-only lookup. Reuse a verified file within this connection, without another SFTP read. */
    internal fun cachedChatImage(path: String, baseDirectory: String): File? {
        if (chatImageFileOwner !== client) {
            chatImageFiles.clear()
            chatImageFileOwner = client
        }
        val key = workspacePreviewTarget(path, baseDirectory)?.source ?: path
        return chatImageFiles[key]?.takeIf { it.isFile && it.length() > 0L }
    }

    suspend fun cacheWorkspaceImage(path: String, baseDirectory: String): String = withContext(Dispatchers.IO) {
        val connection = client ?: error("SSH 已断开，无法读取服务器图片")
        val folder = File(getApplication<Application>().cacheDir, "markdown-images").apply { mkdirs() }
        val file = connection.cacheWorkspaceImage(path, baseDirectory, folder)
        withContext(Dispatchers.Main.immediate) {
            if (client === connection) {
                cachedChatImage(path, baseDirectory) // Discard any previous connection's entries.
                val key = workspacePreviewTarget(path, baseDirectory)?.source ?: path
                chatImageFiles[key] = file
                while (chatImageFiles.size > 64) chatImageFiles.remove(chatImageFiles.keys.first())
            }
        }
        rememberMediaCache(path, baseDirectory, file)
        file.toURI().toString()
    }

    suspend fun cacheWorkspaceVideo(path: String, baseDirectory: String): File = withContext(Dispatchers.IO) {
        val connection = client ?: error("SSH 已断开，无法读取服务器视频")
        val server = mediaServerIdentity(host, port.toIntOrNull() ?: 22, username)
        val key = VideoDownloadFiles.key(server, baseDirectory, path)
        val download = workspaceVideoJobs[key] ?: run {
            val created = viewModelScope.async(Dispatchers.IO) {
                VideoDownloadFiles.cache(getApplication(), key, path, baseDirectory, connection)
            }
            val existing = workspaceVideoJobs.putIfAbsent(key, created)
            if (existing != null) {
                created.cancel()
                existing
            } else {
                created.invokeOnCompletion { workspaceVideoJobs.remove(key, created) }
                created
            }
        }
        download.await().also { rememberMediaCache(path, baseDirectory, it) }
    }

    fun refresh() = operation("刷新对话", null) { connection ->
        val selectedId = activeId
        val revisions = threadReads.snapshot()
        val rows = connection.listThreads()
        if (client !== connection || !connected) return@operation
        replaceThreads(rows, revisions = revisions)
        updateRunningThreads(rows, revisions)
        runningConversationRecovery.retainVisible(threads.mapTo(mutableSetOf()) { it.id })
        scheduleThreadPreload(connection, rows, skipHydration = setOfNotNull(selectedId))
        selectedId?.takeIf { it in listedThreadIds }?.let {
            val revision = threadReads.revision(it)
            val result = connection.readThread(it)
            requireCurrent(connection)
            applySnapshot(result, revision)
        }
    }

    private fun replaceThreads(rows: List<CodexThread>, partial: Boolean = false, revisions: Map<String, Long>) {
        val previousUpdatedAt = threads.associate { it.id to it.updatedAt }
        val mergedRows = rows.filterNot { threadReads.isArchived(it.id) }.map { row ->
            val incoming = row.withKnownTitle(threadNames[row.id])
                .copy(updatedAt = row.updatedAt.takeIf { it > 0L } ?: previousUpdatedAt[row.id] ?: 0L)
            if (threadReads.accepts(row.id, revisions[row.id] ?: 0L)) incoming
            else incoming.copy(running = row.id in running, turnId = running[row.id].orEmpty())
        }
        val serverIds = mergedRows.mapTo(mutableSetOf()) { it.id }
        listedThreadIds = if (partial) listedThreadIds + serverIds else serverIds
        val retainedRows = threads.filter { it.id !in serverIds && !threadReads.isArchived(it.id) &&
            (partial || !threadReads.accepts(it.id, revisions[it.id] ?: 0L)) }
        val prefs = settings.all
        val localIds = prefs.keys.asSequence()
            .filter { it.startsWith("thread.") && it.endsWith(".localThread") }
            .filter { prefs[it] == true }
            .map { it.removePrefix("thread.").removeSuffix(".localThread") }
            .filterNot { threadReads.isArchived(it) }
            .toSet()
        localThreadIds.clear()
        localThreadIds.addAll(localIds - serverIds)
        localEmptyThreads.clear()
        localEmptyThreads.addAll(localIds.filter { it !in serverIds && settings.getBoolean("thread.$it.localEmpty", false) })
        localIds.filter { it in serverIds }.forEach { id ->
            settings.edit().remove("thread.$id.localThread").remove("thread.$id.localEmpty").apply()
        }
        val localRows = localThreadIds.asSequence().map { id ->
            CodexThread(id, settings.getString("thread.$id.title", "新对话").orEmpty(),
                settings.getString("thread.$id.model", "").orEmpty(), cwd = settings.getString("thread.$id.cwd", cwd).orEmpty(),
                titleIsFallback = true).withKnownTitle(threadNames[id])
        }.toList()
        threads.clear()
        threads.addAll((mergedRows + retainedRows + localRows).distinctBy { it.id })
    }

    fun onForeground() {
        inForeground = true
        ConnectionDiagnostics.event("app_foreground", JSONObject().put("connected", connected)
            .put("connecting", connecting).put("serviceActive", ConnectionKeepAliveService.isActive()),
            ConnectionDiagnostics.networkSnapshot(getApplication()))
        runningConversationRecovery.remember(settings.getStringSet("sync.runningAtLeaveThreadIds", emptySet()).orEmpty().toList())
        foregroundStartedAt = System.nanoTime()
        foregroundGeneration++
        if (connectionJob?.isActive == true) return
        if (!connected) {
            val retained = ConnectionKeepAliveService.currentClient()
            if (retained != null) {
                client = retained
                retained.setServerMessageHandler { event ->
                    viewModelScope.launch { if (client === retained) handleEvent(event) }
                }
                connected = true
                connecting = false
                status = "已通过 SSH 连接到 ${host.trim()}"
                synchronizeInBackground(retained, restoreSubscription = true)
                flushPendingChatDiagnostics()
                checkForUpdate()
                return
            }
        }
        val connection = client
        if (connected && (connection == null || !connection.isAlive())) {
            ConnectionDiagnostics.event("connection_lost", JSONObject()
                .put("diagnosticId", connection?.diagnosticId.orEmpty()).put("wasConnected", true)
                .put("foreground", true).put("serviceActive", ConnectionKeepAliveService.isActive())
                .put("reason", "connection_not_alive"), ConnectionDiagnostics.networkSnapshot(getApplication()))
            synchronizationJob?.cancel()
            synchronizing = false
            connection?.let {
                ConnectionKeepAliveService.clear(it)
                it.close("foreground_detected_dead_client")
            }
            client = null
            connected = false
            sending.clear()
            requests.clear()
            status = "正在后台恢复连接，可继续查看和编辑"
        } else if (connected && connection != null) {
            // Returning from a picker or a brief app switch should not refresh every page
            // or lock the UI. Keep the existing subscription and reconcile in the background.
            if (lastForegroundSyncAt == Long.MIN_VALUE || connectionTime() - lastForegroundSyncAt >= 15_000) {
                synchronizeInBackground(connection)
            }
            checkForUpdate()
            return
        }
        if (reconnectOnForeground) {
            if (recovery.delayMillis(connectionTime()) > 0) scheduleReconnect()
            else connect(preserveUpdateState = true, automatic = true)
        }
    }

    fun recordScreenFrame(screen: String) {
        val elapsed = (System.nanoTime() - foregroundStartedAt) / 1_000_000
        val currentClient = client
        val screenName = screen.substringBefore(':')
        android.util.Log.d("AndriConnection", "[${currentClient?.diagnosticId ?: "cache"}] screen=$screenName " +
            "frame-ready=${elapsed}ms connected=$connected threads=${threads.size}")
        if (connected && currentClient != null) {
            currentClient.recordConnectionTiming("screen-$screenName", elapsed,
                JSONObject().put("threadCount", threads.size))
            if (uploadedConnectionTimingId != currentClient.diagnosticId) {
                uploadedConnectionTimingId = currentClient.diagnosticId
                val report = currentClient.connectionTimingReport()
                viewModelScope.launch {
                    runCatching { currentClient.reportDiagnostic(report) }
                        .onFailure {
                            if (uploadedConnectionTimingId == currentClient.diagnosticId) uploadedConnectionTimingId = null
                            android.util.Log.w("MobileDiagnostics", "Unable to upload connection timing", it)
                        }
                }
            }
        }
    }

    fun onBackground() {
        inForeground = false
        ConnectionDiagnostics.event("app_background", JSONObject().put("connected", connected)
            .put("connecting", connecting).put("serviceActive", ConnectionKeepAliveService.isActive()),
            ConnectionDiagnostics.networkSnapshot(getApplication()))
        val runningAtLeave = running.keys.toSet()
        settings.edit().putStringSet("sync.runningAtLeaveThreadIds", runningAtLeave).apply()
        runningConversationRecovery.remember(runningAtLeave)
        client?.takeIf { connected && it.isAlive() }?.let { refreshThreadListInBackground(it) }
        if (!ConnectionKeepAliveService.isActive()) {
            reconnectJob?.cancel()
            reconnectJob = null
        }
        // The process session and foreground service continue recovery after the UI stops.
    }

    /** Drop the pre-update socket before Android replaces the running package. */
    fun prepareForPackageReplacement() {
        val previous = client ?: return
        if (!connected) return
        reconnectOnForeground = true
        settings.edit().putBoolean("autoReconnect", true).apply()
        reconnectJob?.cancel()
        reconnectJob = null
        recovery.reset()
        synchronizationJob?.cancel()
        synchronizationJob = null
        synchronizing = false
        client = null
        connected = false
        connecting = false
        ConnectionKeepAliveService.release(getApplication(), previous)
        previous.close("package_replacement")
        status = "正在更新，返回后自动重连…"
    }

    fun openHistory() {
        historyDialog = true
        refreshHistory()
    }

    private fun runHistoryAction(timeoutMillis: Long = 180_000, action: suspend (SshCodexClient) -> Unit) {
        if (authUser == null || selectedProfile == null) {
            historyError = "请先登录并选择服务器。"
            return
        }
        if (historyBusy) return
        val validPort = port.toIntOrNull()
        if (privateKey.isBlank() || validPort == null) {
            historyError = "请先导入 SSH 私钥并填写有效连接配置"
            return
        }
        historyBusy = true
        historyProgress = null
        historyError = ""
        historyMessage = "正在通过独立 SSH 读取版本，不需要连接 Codex…"
        val profile = selectedProfile ?: run { historyError = "服务器配置已失效，请重新登录。"; return }
        val connection = SshCodexClient(host.trim(), validPort, username.trim(), privateKey, passphrase,
            expectedHostKeyFingerprint = profile.hostKeyFingerprint,
            workspaceRoot = profile.workspaceRoot) {}
        historyClient = connection
        historyJob = viewModelScope.launch {
            try {
                awaitConnectionAttempt(abort = connection::close) { connection.connectSshOnly() }
                kotlinx.coroutines.withTimeout(timeoutMillis) { action(connection) }
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                historyProgress = historyProgress?.copy(stage = "下载已暂停", bytesPerSecond = 0)
                historyError = if (e is TimeoutCancellationException) "版本操作超时，请检查网络后重试" else e.message ?: "版本操作失败"
                historyMessage = ""
            } finally {
                if (historyClient === connection) {
                    historyClient = null
                    historyBusy = false
                }
                viewModelScope.launch(Dispatchers.IO) { connection.close() }
            }
        }
    }

    fun refreshHistory() = runHistoryAction { connection ->
        historyReleases = connection.readReleaseHistory()
        historyMessage = "共 " + historyReleases.size + " 个可下载版本"
    }

    fun downloadHistory(info: UpdateInfo) = if (historyExportBusy) Unit else runHistoryAction(timeoutMillis = 30L * 60 * 1000) { connection ->
        historicalDownload?.takeUnless { it.info.samePackage(info) }?.file?.delete()
        historicalDownload = null
        historyMessage = "正在下载 " + info.versionName + "…"
        historicalDownload = downloadHistoricalRelease(
            File(getApplication<Application>().cacheDir, "updates"), info,
            readHistory = { connection.readReleaseHistory() },
            download = { release, file ->
                connection.downloadUpdate(release, file) { progress ->
                    withContext(Dispatchers.Main.immediate) { historyProgress = progress }
                }
            },
            verify = { file, release -> verifyDownloadedUpdate(file, release, allowHistorical = true) }
        )
        historyProgress = historyProgress?.copy(stage = "下载完成", bytesPerSecond = 0)
        historyMessage = info.versionName + " 下载完成，已验证包名、版本、大小、SHA-256 和签名"
    }

    fun installHistory(install: (File) -> Unit) {
        if (historyBusy) return
        val downloaded = historicalDownload ?: return
        historyBusy = true
        historyError = ""
        historyJob = viewModelScope.launch {
            try {
                // A verified local historical package remains usable when the server is unavailable.
                verifyDownloadedUpdate(downloaded.file, downloaded.info, allowHistorical = true)
                install(downloaded.file)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                historyError = e.message ?: "无法打开历史包"
            } finally { historyBusy = false }
        }
    }

    fun dismissHistory() {
        historyProgress = historyProgress?.copy(stage = "下载已暂停", bytesPerSecond = 0)
        historyJob?.cancel()
        historyJob = null
        historyClient?.let { connection -> viewModelScope.launch(Dispatchers.IO) { connection.close() } }
        historyClient = null
        historyBusy = false
        historyDialog = false
    }

    internal fun exportHistory(uri: Uri, downloaded: DownloadedUpdate) {
        if (historyExportBusy) return
        historyExportBusy = true
        historyExportMessage = "正在保存安装包，可关闭窗口继续使用"
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    downloaded.file.inputStream().use { input ->
                        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
                            ?: error("无法保存到所选位置")
                    }
                }
                historyExportMessage = "安装包已保存到所选位置"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                historyExportMessage = "保存失败：" + e.message
            } finally { historyExportBusy = false }
        }
    }

    fun openUpdates() {
        updateInfo?.let(::markUpdateReminded)
        updateDialog = true
        checkForUpdate(manual = true)
    }

    private suspend fun readLiveUpdate(connection: SshCodexClient): UpdateInfo? {
        val info = connection.readUpdateInfo(UPDATE_MANIFEST)
        check(client === connection && connected) { "连接已变更，请重新检查更新" }
        if (info == null) {
            clearUpdateFile()
            updateInfo = null
            updateMessage = "当前服务器没有发布更新"
            return null
        }
        if (info.versionCode <= BuildConfig.VERSION_CODE) {
            clearUpdateFile()
            updateInfo = null
            updateMessage = "当前已是最新版本 " + BuildConfig.VERSION_NAME
            return null
        }
        if (downloadedUpdate?.info?.samePackage(info) == false) clearUpdateFile()
        updateInfo = info
        restoreCachedUpdate(info)
        if (updateDialog) markUpdateReminded(info)
        updateMessage = "发现新版本 " + info.versionName
        return info
    }

    /** Restore a verified package left in app-private cache after process recreation. */
    private suspend fun restoreCachedUpdate(info: UpdateInfo) {
        if (downloadedUpdate?.info?.samePackage(info) == true && downloadedUpdate?.file?.isFile == true) return
        val file = File(getApplication<Application>().cacheDir, "updates/update-${info.versionCode}-${info.sha256}.apk")
        if (!file.isFile) return
        try {
            verifyDownloadedUpdate(file, info)
            downloadedUpdate = DownloadedUpdate(info, file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            file.delete()
        }
    }

    private fun failUpdate(prefix: String, error: Exception) {
        downloadedUpdate = null
        updateInfo = null
        updateMessage = "无法确认最新更新，请重新检查"
        updateError = prefix + (error.message ?: "未知错误")
    }

    fun checkForUpdate(manual: Boolean = false) {
        val connection = client ?: return
        if (updateChecking || updateBusy) return
        updateChecking = true
        if (manual) updateMessage = "正在确认最新版本…"
        checkJob = viewModelScope.launch {
            try {
                readLiveUpdate(connection)
                updateError = ""
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (client === connection && connected) {
                    failUpdate("更新检查失败：", e)
                }
            } finally { if (client === connection) updateChecking = false }
        }
    }

    fun downloadUpdate() {
        val connection = client ?: return
        if (!connected || updateBusy || updateChecking) return
        updateBusy = true
        updateError = ""
        updateProgress = MediaTransferProgress("正在确认下载版本")
        updateJob = viewModelScope.launch {
            try {
                downloadedUpdate = downloadCurrentUpdate(
                    File(getApplication<Application>().cacheDir, "updates"),
                    readLatest = { readLiveUpdate(connection) },
                    download = { info, file ->
                        connection.downloadUpdate(info, file) { progress ->
                            withContext(Dispatchers.Main.immediate) { updateProgress = progress }
                        }
                    },
                    verify = { file, info -> verifyDownloadedUpdate(file, info) }
                )
                updateProgress = updateProgress?.copy(stage = if (downloadedUpdate != null) "下载完成" else "版本已更新", bytesPerSecond = 0)
                if (downloadedUpdate == null && updateInfo != null) updateMessage = "下载期间版本已更新，请下载最新版本 " + updateInfo!!.versionName
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (client === connection) {
                    updateProgress = updateProgress?.copy(stage = "下载已暂停", bytesPerSecond = 0)
                    failUpdate("更新下载失败：", e)
                    if (e !is InvalidUpdateTransfer) updateMessage = "重新检查后可继续未完成的下载"
                }
            } finally { if (client === connection) updateBusy = false }
        }
    }

    fun prepareUpdateInstall(install: (File) -> Unit) {
        val downloaded = downloadedUpdate ?: return
        val connection = client ?: return
        if (!connected || updateBusy || updateChecking) return
        updateBusy = true
        updateError = ""
        updateJob = viewModelScope.launch {
            try {
                val installed = installCurrentUpdate(downloaded,
                    readLatest = { readLiveUpdate(connection) },
                    verify = { file, info -> verifyDownloadedUpdate(file, info) }, install = install)
                if (!installed && updateInfo != null) updateMessage = "版本已更新，请先下载 " + updateInfo!!.versionName
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (client === connection) failUpdate("更新安装检查失败：", e)
            } finally { if (client === connection) updateBusy = false }
        }
    }

    private suspend fun verifyDownloadedUpdate(file: File, info: UpdateInfo, allowHistorical: Boolean = false) {
        withContext(Dispatchers.IO) {
            check(file.length() == info.sizeBytes) { "更新包下载不完整" }
            check(sha256(file).equals(info.sha256, ignoreCase = true)) { "更新包校验失败" }
            verifyUpdateApk(getApplication(), file, info, allowHistorical)
        }
    }

    fun dismissUpdate() { updateDialog = false }

    fun reportInstallError(value: String) { updateError = value }

    private fun cancelUpdates(preserveState: Boolean = false) {
        updateJob?.cancel()
        updateProgress = if (preserveState) updateProgress?.copy(stage = "下载已暂停", bytesPerSecond = 0) else null
        checkJob?.cancel()
        updateBusy = false
        updateChecking = false
        if (!preserveState) {
            updateDialog = false
            updateInfo = null
            updateError = ""
            updateMessage = ""
            // Keep a completed package in cache. It is content-addressed by the
            // release SHA-256 and will be verified before it can be installed or
            // reused on the next connection/process.
            downloadedUpdate = null
        }
    }

    fun clearUpdateFile() { downloadedUpdate?.file?.delete(); downloadedUpdate = null }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun loadOlder() {
        val id = activeId ?: return
        val cursor = historyCursors[id].orEmpty()
        if (cursor.isBlank()) return
        operation("加载历史", id) { connection ->
            val page = connection.listTurns(id, cursor)
            requireCurrent(connection)
            if (threadReads.isArchived(id)) return@operation
            val history = parseMessages(JSONObject().put("turns", chronologicalTurns(page)))
            messages[id] = mergeHistory(history, messages[id].orEmpty())
            historyCursors[id] = page.text("nextCursor")
        }
    }

    private fun operation(stage: String = "操作", targetId: String? = activeId, block: suspend (SshCodexClient) -> Unit) {
        val key = "$stage:${targetId.orEmpty()}"
        if (key in operations) return
        if (!connected) {
            error = "连接恢复后可执行此操作；现在可以查看对话和编辑草稿"
            return
        }
        val connection = client ?: return
        val token = Any()
        operations[key] = token
        error = ""
        actions.launch {
            try { block(connection) }
            catch (e: Exception) {
                if (e is CancellationException) throw e
                if (client === connection) reportChatError(e.message ?: "未知错误", stage + "失败", targetId)
            } finally { if (operations[key] === token) operations.remove(key) }
        }
    }

    fun send() {
        val id = activeId ?: return
        val rawPrompt = drafts[id].orEmpty().trim()
        val prompt = rawPrompt
        val attachments = imageAttachments[id].orEmpty()
        val video = videoAttachments[id]
        val sharedFiles = sharedFileAttachments[id].orEmpty()
        val references = contextReferences[id].orEmpty()
        val connection = client ?: return
        if (!canSendToThread(id) || (rawPrompt.isBlank() && attachments.isEmpty() && video == null && sharedFiles.isEmpty() && references.isEmpty()) || id in sending || id in queueSubmitting) return
        if (id in running) { enqueueDraft(); return }
        val selectedModel = model
        sending += id
        mobileTurnStartedDuringSend.remove(id)
        error = ""
        val options = threadExecution[id] ?: savedExecution(id) ?: currentExecution
        val submission = captureComposer(id)
        actions.launch {
            var failureStage = "发送消息失败"
            var workspaceMailboxPrefix: String? = null
            try {
                val baseDirectory = options.cwd
                if (attachments.isNotEmpty()) failureStage = "上传图片失败"
                val remoteImages = connection.uploadImages(attachments.map { ImageUpload(it.dataUrl, it.label) }, baseDirectory)
                failureStage = "发送消息失败"
                val videoPath = video?.let { connection.uploadWorkspaceVideo(it.file, it.label, baseDirectory) }
                val remoteFiles = sharedFiles.map { file ->
                    connection.uploadSharedFile(file.file, file.label, baseDirectory)
                }
                val fallback = when {
                    attachments.isNotEmpty() -> "请查看我发送的${attachments.size}张图片。"
                    video != null -> "请查看这个视频。"
                    sharedFiles.isNotEmpty() -> "请阅读我分享的文件并按内容处理。"
                    else -> "请根据我选定的上下文完成任务。"
                }
                val composedPrompt = listOf(prompt.ifBlank { fallback }, videoPath?.let { "视频附件（原画质文件）：$it" },
                    remoteImages.takeIf { it.isNotEmpty() }?.let { paths ->
                        "手机图片（已保存至项目 codex/inbox；按顺序编号，@1、@2 等引用对应图片）：\n" +
                            paths.mapIndexed { index, path -> "@${index + 1}：$path" }.joinToString("\n")
                    },
                    remoteFiles.takeIf { it.isNotEmpty() }?.let { "手机分享的文件（位于项目 codex/inbox）：\n" + it.joinToString("\n") },
                    references.takeIf { it.isNotEmpty() }?.joinToString("\n\n") { "【上下文：${it.label}】\n${it.prompt}" })
                    .filterNotNull().filter(String::isNotBlank).joinToString("\n")
                recordChatDiagnostic("composer.turn.start.request", id, "", JSONObject()
                    .put("imageCount", attachments.size).put("hasVideo", video != null)
                    .put("sharedFileCount", sharedFiles.size).put("contextCount", references.size))
                if (!hasNativeWorkspaceTools(id)) workspaceMailboxPrefix = runCatching {
                    connection.prepareWorkspaceActionMailbox(baseDirectory, java.util.UUID.randomUUID().toString())
                }.onFailure { failure ->
                    recordChatDiagnostic("workspace_control.mailbox_unavailable", id, "",
                        JSONObject().put("reason", failure.message.orEmpty().take(120)))
                }.getOrNull()
                if (workspaceMailboxPrefix != null)
                    watchWorkspaceActions(id, connection, baseDirectory, workspaceMailboxPrefix)
                startingComposers += id
                val startRevision = threadReads.revision(id)
                val turnId = connection.sendTurn(id, selectedModel, composedPrompt, options = options,
                    localImagePaths = remoteImages,
                    additionalContext = workspaceApplicationContext(id, baseDirectory, workspaceMailboxPrefix))
                requireCurrent(connection)
                executionApplied(id, options)
                recordChatDiagnostic("composer.turn.start.accepted", id, turnId)
                TaskRecoveryScheduler.enqueue(getApplication(), id, baseDirectory)
                confirmStartedTurn(id, turnId, startRevision)
                promoteThread(id)
                clearComposerAfterAcceptance(id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (id in mobileTurnStartedDuringSend) {
                    recordChatDiagnostic("composer.turn.start.response_missing_but_confirmed", id, running[id].orEmpty(),
                        JSONObject().put("reason", e.message.orEmpty().take(160)))
                    clearComposerAfterAcceptance(id)
                } else {
                    reportChatError(e.message ?: "未知错误", failureStage, id)
                }
            } finally {
                releaseComposer(id, submission)
                if (client === connection) {
                    sending.remove(id)
                    mobileTurnStartedDuringSend.remove(id)
                    startingComposers.remove(id)
                    if (id !in running) {
                        workspaceControlJobs.remove(id)?.cancel()
                        workspaceMailboxPrefix?.let { mailbox ->
                            actions.launch { runCatching { connection.removeWorkspaceActionMailbox(options.cwd, mailbox) } }
                        }
                        startNativeQueueIfIdle(id)
                    }
                }
            }
        }
    }

    private fun confirmStartedTurn(id: String, turnId: String, startRevision: Long) {
        // The turn/start response is authoritative acceptance. A concurrent history/status
        // read can advance the revision while this RPC is in flight, so do not lose the
        // accepted turn merely because that read made the original revision stale. A
        // terminal event still wins if this short turn completed before the RPC returned.
        if (turnId.isBlank()) return
        val currentTurnId = running[id].orEmpty()
        if (!turnAcceptanceState.accept(id, turnId, currentTurnId)) {
            recordChatDiagnostic("composer.turn.accepted_while_other_turn_active", id, turnId,
                JSONObject().put("activeTurnId", currentTurnId).put("startRevision", startRevision)
                    .put("currentRevision", threadReads.revision(id)))
            return
        }
        val revisionAccepted = threadReads.accepts(id, startRevision)
        threadReads.changed(id)
        running[id] = turnId
        runningSince.putIfAbsent(id, System.currentTimeMillis())
        activity.remove(id)
        if (turnId.isNotBlank()) latestTurnIds[id] = turnId
        recordChatDiagnostic("composer.turn.visible_as_running", id, turnId,
            JSONObject().put("revisionAccepted", revisionAccepted))
    }

    private fun clearComposerAfterAcceptance(id: String) {
        val submitted = submittingComposers[id] ?: return
        drafts[id] = acceptedDraftText(drafts[id].orEmpty(), draftRevisions[id] ?: 0, submitted.revision)
        settings.edit().putString("draft.$id", drafts[id]).apply()
        localEmptyThreads.remove(id)
        settings.edit().remove("thread.$id.localEmpty").apply()
        imageAttachments[id] = unsentItems(imageAttachments[id].orEmpty(), submitted.images)
        if (videoAttachments[id] === submitted.video) videoAttachments.remove(id)
        sharedFileAttachments[id] = unsentItems(sharedFileAttachments[id].orEmpty(), submitted.files)
        persistSharedFiles()
        contextReferences[id] = unsentItems(contextReferences[id].orEmpty(), submitted.references)
        persistContextReferences()
    }

    private fun captureComposer(id: String): ComposerSubmission = ComposerSubmission(
        draftRevisions[id] ?: 0, imageAttachments[id].orEmpty().toList(), videoAttachments[id],
        sharedFileAttachments[id].orEmpty().toList(), contextReferences[id].orEmpty().toList()
    ).also { submittingComposers[id] = it }

    private fun releaseComposer(id: String, submitted: ComposerSubmission) {
        if (submittingComposers[id] === submitted) submittingComposers.remove(id)
        submitted.files.filter { old -> sharedFileAttachments.values.none { files -> files.any { it.file == old.file } } }
            .forEach { old ->
                if (submittingComposers.values.none { pending -> pending.files.any { it.file == old.file } }) old.file.delete()
            }
    }

    fun updateDraft(id: String, value: String) {
        draftRevisions[id] = (draftRevisions[id] ?: 0) + 1
        drafts[id] = value
        settings.edit().putString("draft.$id", value).apply()
    }

    fun enqueueDraft() {
        val id = activeId ?: return
        val raw = drafts[id].orEmpty().trim()
        val attachments = imageAttachments[id].orEmpty()
        val video = videoAttachments[id]
        val sharedFiles = sharedFileAttachments[id].orEmpty()
        val references = contextReferences[id].orEmpty()
        val connection = client ?: return
        if (!canSendToThread(id) || id !in running || (raw.isBlank() && attachments.isEmpty() && video == null && sharedFiles.isEmpty() && references.isEmpty()) || id in sending) return
        sending += id
        val selectedModel = model
        val options = currentExecution
        val submission = captureComposer(id)
        actions.launch {
            var failureStage = "加入排队失败"
            var workspaceMailboxPrefix: String? = null
            var workspaceMailboxPersisted = false
            try {
                val baseDirectory = options.cwd
                if (attachments.isNotEmpty()) failureStage = "上传图片失败"
                val remoteImages = connection.uploadImages(attachments.map { ImageUpload(it.dataUrl, it.label) }, baseDirectory)
                failureStage = "加入排队失败"
                val videoPath = video?.let { connection.uploadWorkspaceVideo(it.file, it.label, baseDirectory) }
                val remoteFiles = sharedFiles.map { file ->
                    connection.uploadSharedFile(file.file, file.label, baseDirectory)
                }
                if (!hasNativeWorkspaceTools(id)) workspaceMailboxPrefix = runCatching {
                    connection.prepareWorkspaceActionMailbox(baseDirectory, java.util.UUID.randomUUID().toString())
                }.onFailure { failure ->
                    recordChatDiagnostic("workspace_control.mailbox_unavailable", id, "",
                        JSONObject().put("reason", failure.message.orEmpty().take(120)))
                }.getOrNull()
                val fallback = when {
                    attachments.isNotEmpty() -> "请查看我发送的${attachments.size}张图片。"
                    video != null -> "请查看这个视频。"
                    sharedFiles.isNotEmpty() -> "请阅读我分享的文件并按内容处理。"
                    else -> "请根据我选定的上下文完成任务。"
                }
                val userPrompt = listOf(raw.ifBlank { fallback }, videoPath?.let { "视频附件（原画质文件）：$it" },
                    remoteImages.takeIf { it.isNotEmpty() }?.let { paths ->
                        "手机图片（已保存至项目 codex/inbox；按顺序编号，@1、@2 等引用对应图片）：\n" +
                            paths.mapIndexed { index, path -> "@${index + 1}：$path" }.joinToString("\n")
                    },
                    remoteFiles.takeIf { it.isNotEmpty() }?.let { "手机分享的文件（位于项目 codex/inbox）：\n" + it.joinToString("\n") },
                    references.takeIf { it.isNotEmpty() }?.joinToString("\n\n") { "【上下文：${it.label}】\n${it.prompt}" })
                    .filterNotNull().filter(String::isNotBlank).joinToString("\n")
                val queuedPrompt = queuedPromptWithWorkspaceContext(userPrompt,
                    workspaceApplicationContext(id, baseDirectory, workspaceMailboxPrefix)
                        .optJSONObject("andri-mobile-workspace")?.text("value").orEmpty())
                recordChatDiagnostic("composer.queue.add.request", id, "", JSONObject()
                    .put("imageCount", attachments.size).put("hasVideo", video != null)
                    .put("sharedFileCount", sharedFiles.size).put("contextCount", references.size))
                val added = withQueue(id, connection) {
                    connection.addQueuedSubmission(id, queuedPrompt, localImagePaths = remoteImages)
                }
                requireCurrent(connection)
                settings.edit().putString("queue.${added.id}.execution", options.params().put("effort", options.effort).put("model", selectedModel).toString()).apply()
                workspaceMailboxPrefix?.let { prefix ->
                    settings.edit().putString("queue.${added.id}.workspaceMailbox", prefix).apply()
                    workspaceMailboxPersisted = true
                }
                allowQueueAutoStart(id, added.id)
                recordChatDiagnostic("composer.queue.add.accepted", id, "", JSONObject()
                    .put("queuedSubmissionId", added.id).put("clientUserMessageId", added.clientUserMessageId))
                val updated = queuedTasks[id].orEmpty().filterNot { it.id == added.id } +
                    QueuedTask(added.id, added.clientUserMessageId, added.text, autoStartAllowed = true)
                queuedTasks[id] = updated
                clearComposerAfterAcceptance(id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reportChatError(e.message ?: "未知错误", failureStage, id)
            } finally {
                releaseComposer(id, submission)
                if (client === connection) {
                    sending.remove(id)
                    if (!workspaceMailboxPersisted) workspaceMailboxPrefix?.let { mailbox ->
                        actions.launch { runCatching { connection.removeWorkspaceActionMailbox(options.cwd, mailbox) } }
                    }
                    if (id !in running) startNativeQueueIfIdle(id)
                }
            }
        }
    }

    fun removeQueuedTask(taskId: String) {
        val id = activeId ?: return
        val connection = client ?: return
        if (taskId in removingQueuedTasks) return
        removingQueuedTasks += taskId
        actions.launch {
            try {
                withQueue(id, connection) {
                    connection.deleteQueuedSubmission(id, taskId)
                    requireCurrent(connection)
                    val workspaceMailbox = settings.getString("queue.$taskId.workspaceMailbox", null)
                    val execution = settings.getString("queue.$taskId.execution", null)?.let(::JSONObject)
                    val fallback = threadExecution[id] ?: savedExecution(id) ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
                    val mailboxProject = execution?.let { executionOptions(it, fallback).cwd } ?: fallback.cwd
                    workspaceMailbox?.let { mailbox ->
                        runCatching { connection.removeWorkspaceActionMailbox(mailboxProject, mailbox) }
                    }
                    settings.edit().remove("queue.$taskId.workspaceMailbox").apply()
                    consumeQueueAutoStart(id, taskId)
                    settings.edit().remove("queue.$taskId.execution").apply()
                    refreshQueue(id, connection)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reportChatError(e.message ?: "Codex 原生队列删除失败", "移除排队消息失败", id)
            } finally {
                if (client === connection) {
                    removingQueuedTasks.remove(taskId)
                    if (id !in running) startNativeQueueIfIdle(id)
                }
            }
        }
    }

    private suspend fun <T> withQueue(id: String, connection: SshCodexClient, block: suspend () -> T): T =
        queueLocks.getOrPut(id) { Mutex() }.withLock {
            requireCurrent(connection)
            if (id !in queueSubmitting) queueSubmitting += id
            try { block() }
            finally { if (client === connection) queueSubmitting.remove(id) }
        }

    private suspend fun prepareQueuedExecution(id: String, taskId: String, connection: SshCodexClient): ExecutionOptions {
        val stored = settings.getString("queue.$taskId.execution", null)?.let(::JSONObject)
        val fallback = threadExecution[id] ?: savedExecution(id) ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
        val options = if (stored != null) executionOptions(stored, fallback) else fallback
        val selectedModel = stored?.text("model")?.takeIf { it.isNotBlank() }
            ?: settings.getString("thread.$id.nextModel", null) ?: threads.firstOrNull { it.id == id }?.model ?: model
        connection.updateThreadSettings(id, options, selectedModel)
        requireCurrent(connection)
        executionApplied(id, options)
        return options
    }

    private suspend fun refreshQueue(id: String, connection: SshCodexClient) {
        val rows = connection.listQueuedSubmissions(id)
        if (client !== connection) return
        queuedTasks[id] = rows.map { QueuedTask(it.id, it.clientUserMessageId, it.text,
            autoStartAllowed = it.id in autoStartQueueIds(id)) }
    }

    private fun refreshQueueInBackground(id: String, connection: SshCodexClient) {
        viewModelScope.launch {
            runCatching { refreshQueue(id, connection) }
                .onFailure { if (it !is CancellationException) reportChatError(it.message.orEmpty(), "读取 Codex 排队消息失败", id) }
        }
    }

    private fun startNativeQueueIfIdle(id: String) {
        if (!canSendToThread(id) || id in running || id in sending || id in queueSubmitting) return
        val connection = client ?: return
        queueSubmitting += id
        actions.launch {
            try {
                withQueue(id, connection) {
                    val queued = connection.listQueuedSubmissions(id)
                    requireCurrent(connection)
                    if (id in running || id in sending) return@withQueue
                    queuedTasks[id] = queued.map { QueuedTask(it.id, it.clientUserMessageId, it.text,
                        autoStartAllowed = it.id in autoStartQueueIds(id)) }
                    val next = queued.firstOrNull() ?: return@withQueue
                    if (next.id !in autoStartQueueIds(id)) {
                        recordChatDiagnostic("queue.held_for_confirmation", id, "", JSONObject()
                            .put("queuedSubmissionId", next.id).put("clientUserMessageId", next.clientUserMessageId))
                        uploadChatDiagnostic("unrecognized_queued_submission", id)
                        return@withQueue
                    }
                    val options = prepareQueuedExecution(id, next.id, connection)
                    check(id !in running && id !in sending) { "当前对话正在提交或执行任务，请稍后启动队列" }
                    settings.getString("queue.${next.id}.workspaceMailbox", null)?.let { mailbox ->
                        watchWorkspaceActions(id, connection, options.cwd, mailbox, next.id)
                    }
                    recordChatDiagnostic("queue.start.request", id, "", JSONObject()
                        .put("queuedSubmissionId", next.id).put("clientUserMessageId", next.clientUserMessageId))
                    val startRevision = threadReads.revision(id)
                    val turnId = connection.startQueuedSubmission(id, next.id)
                    requireCurrent(connection)
                    check(turnId.isNotBlank()) { "Codex 没有返回排队任务的回合 ID" }
                    confirmStartedTurn(id, turnId, startRevision)
                    TaskRecoveryScheduler.enqueue(getApplication(), id, threads.firstOrNull { it.id == id }?.cwd ?: cwd)
                    consumeQueueAutoStart(id, next.id)
                    settings.edit().remove("queue.${next.id}.execution").apply()
                    recordChatDiagnostic("queue.start.accepted", id, "", JSONObject().put("queuedSubmissionId", next.id))
                    refreshQueue(id, connection)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reportChatError(e.message ?: "Codex 无法启动排队消息", "启动原生队列失败", id)
            } finally { if (client === connection) queueSubmitting.remove(id) }
        }
    }

    fun startQueuedTask(taskId: String) {
        val id = activeId ?: return
        val connection = client ?: return
        if (!canSendToThread(id) || id in running || id in sending || id in queueSubmitting) return
        queueSubmitting += id
        actions.launch {
            try {
                withQueue(id, connection) {
                    val queue = connection.listQueuedSubmissions(id)
                    requireCurrent(connection)
                    check(id !in running && id !in sending) { "当前对话正在执行或提交任务" }
                    check(queue.firstOrNull()?.id == taskId) { "请先处理排在前面的消息，保持队列顺序" }
                    val options = prepareQueuedExecution(id, taskId, connection)
                    check(id !in running && id !in sending) { "当前对话正在执行或提交任务" }
                    settings.getString("queue.$taskId.workspaceMailbox", null)?.let { mailbox ->
                        watchWorkspaceActions(id, connection, options.cwd, mailbox, taskId)
                    }
                    recordChatDiagnostic("queue.start.manual.request", id, "", JSONObject()
                        .put("queuedSubmissionId", taskId)
                        .put("clientUserMessageId", queue.first().clientUserMessageId))
                    val startRevision = threadReads.revision(id)
                    val turnId = connection.startQueuedSubmission(id, taskId)
                    requireCurrent(connection)
                    check(turnId.isNotBlank()) { "Codex 没有返回排队任务的回合 ID" }
                    confirmStartedTurn(id, turnId, startRevision)
                    TaskRecoveryScheduler.enqueue(getApplication(), id, threads.firstOrNull { it.id == id }?.cwd ?: cwd)
                    consumeQueueAutoStart(id, taskId)
                    settings.edit().remove("queue.$taskId.execution").apply()
                    recordChatDiagnostic("queue.start.manual.accepted", id, turnId,
                        JSONObject().put("queuedSubmissionId", taskId))
                    refreshQueue(id, connection)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reportChatError(e.message ?: "Codex 无法启动排队消息", "启动排队消息失败", id)
            } finally { if (client === connection) queueSubmitting.remove(id) }
        }
    }

    fun stop() {
        val id = activeId ?: return
        operation("停止任务", id) { connection ->
            if (running[id].isNullOrBlank()) {
                val revision = threadReads.revision(id)
                val result = connection.readThread(id)
                requireCurrent(connection)
                applySnapshot(result, revision)
            }
            val turnId = running[id].orEmpty()
            check(turnId.isNotBlank()) { "没有找到运行中的回合，请刷新" }
            connection.interrupt(id, turnId)
        }
    }

    private fun flushAgentDeltas(threadId: String, cancelTimer: Boolean = true) {
        val flushJob = agentDeltaFlushJobs.remove(threadId)
        if (cancelTimer) flushJob?.cancel()
        val pending = bufferedAgentDeltas.remove(threadId) ?: return
        var changed = false
        pending.forEach { (itemId, delta) ->
            if (delta.text.isEmpty()) return@forEach
            val current = messages[threadId].orEmpty()
            val updated = applyChatNotification(current, "item/agentMessage/delta", JSONObject()
                .put("itemId", itemId).put("turnId", delta.turnId).put("delta", delta.text.toString()).apply {
                    delta.origin?.let { put("andriOrigin", it) }
                })
            if (updated !== current) {
                messages[threadId] = updated
                changed = true
            }
        }
        if (changed) promoteThread(threadId)
    }

    private fun flushAllAgentDeltas() {
        (bufferedAgentDeltas.keys + agentDeltaFlushJobs.keys).toSet().forEach(::flushAgentDeltas)
    }

    private fun handleEvent(event: JSONObject) {
        if (event.has("localError")) {
            ConnectionDiagnostics.event("connection_lost", JSONObject()
                .put("diagnosticId", client?.diagnosticId.orEmpty()).put("wasConnected", connected)
                .put("foreground", inForeground).put("serviceActive", ConnectionKeepAliveService.isActive())
                .put("reason", connectionErrorCategory(IllegalStateException(event.text("localError")))),
                ConnectionDiagnostics.networkSnapshot(getApplication()))
            runningConversationRecovery.remember(running.keys.toList())
            resetActions()
            flushAllAgentDeltas()
            if (!reconnectOnForeground) (running.keys.toList() + listOfNotNull(activeId)).distinct().forEach { target ->
                reportChatError(event.text("localError"), "SSH 连接中断", target, running[target].orEmpty(), "connectionError:$target")
            }
            cancelUpdates()
            synchronizationJob?.cancel()
            synchronizing = false
            connecting = false
            client?.let { ConnectionKeepAliveService.clear(it) }
            client?.close("server_transport_error")
            client = null
            connected = false
            readyThreadIds.clear()
            running.clear()
            runningSince.clear()
            sending.clear()
            requests.clear()
            status = "SSH 已断开，正在自动恢复连接"
            error = if (reconnectOnForeground) "" else event.text("localError")
            scheduleReconnect()
            return
        }
        val method = event.text("method")
        val params = event.optJSONObject("params") ?: JSONObject()
        val id = params.text("threadId")
        if (method == "thread/tokenUsage/updated") recordModelTokenUsage(params)
        if (method == "item/tool/call" && event.has("id")) {
            val connection = client ?: return
            if (threadReads.isArchived(id) || !hasNativeWorkspaceTools(id)) {
                viewModelScope.launch {
                    runCatching { connection.rejectUnsupportedRequest(event.get("id"), method) }
                }
            } else {
                viewModelScope.launch {
                    val result = runCatching { handleWorkspaceDynamicTool(params) }
                        .getOrElse { error -> dynamicWorkspaceToolResult(false, error.message ?: "工作区操作失败") }
                    runCatching { connection.respondToServerRequest(event.get("id"), result) }
                        .onFailure { reportChatError(it.message.orEmpty(), "回复工作区工具失败", id) }
                }
            }
            return
        }
        if (threadReads.isArchived(id)) return
        val eventTurnId = params.text("turnId").ifBlank {
            if (method == "turn/started" || method == "turn/completed")
                params.optJSONObject("turn")?.text("id").orEmpty()
            else ""
        }
        if (method == "turn/completed") turnAcceptanceState.rememberCompleted(id, eventTurnId)
        val eventItemId = params.text("itemId").ifBlank { params.optJSONObject("item")?.text("id").orEmpty() }
        if (method != "item/agentMessage/delta" && id.isNotBlank()) flushAgentDeltas(id)
        if (id.isNotBlank() && method != "item/agentMessage/delta" &&
            (method.startsWith("item/") || method.startsWith("turn/") || method == "error" ||
                method == "thread/status/changed" || method == "thread/queue/changed")) {
            recordChatDiagnostic("server.notification", id, eventTurnId, JSONObject()
                .put("method", method).put("itemId", eventItemId)
                .put("activeTurnId", running[id].orEmpty())
                .put("latestTurnId", latestTurnIds[id].orEmpty()))
        }
        val turnScoped = method.startsWith("item/") || method.startsWith("turn/") || method == "error"
        val newestTurnId = latestTurnIds[id]
        val activeTurnId = running[id].orEmpty()
        if (id.isNotBlank() && turnScoped && newestTurnId == null &&
            !(method == "turn/started" && hasRecentMobileTurnRequest(id))) {
            recordChatDiagnostic("unverified_turn_notification", id, eventTurnId, JSONObject()
                .put("method", method).put("itemId", eventItemId))
            syncThreadTimeline(id, "unverified_turn_notification")
            return
        }
        if (id.isNotBlank() && method == "turn/started" && eventTurnId.isNotBlank() &&
            activeTurnId.isNotBlank() && activeTurnId != eventTurnId) {
            recordChatDiagnostic("stale_turn_started", id, eventTurnId, JSONObject().put("activeTurnId", activeTurnId))
            uploadChatDiagnostic("stale_turn_started", id)
            return
        }
        if (id.isNotBlank() && method == "turn/started" && eventTurnId.isNotBlank() &&
            newestTurnId != null && newestTurnId != eventTurnId && !hasRecentMobileTurnRequest(id)) {
            recordChatDiagnostic("unexpected_turn_started", id, eventTurnId, JSONObject()
                .put("latestTurnId", newestTurnId).put("activeTurnId", activeTurnId))
            syncThreadTimeline(id, "unexpected_turn_started")
            return
        }
        // A delayed notification from an earlier turn used to be appended at the
        // bottom of the chat. Re-read the server's ordered history so the item is
        // retained in its original turn without letting stale state affect this one.
        if (id.isNotBlank() && turnScoped && eventTurnId.isNotBlank() &&
            newestTurnId != null && newestTurnId != eventTurnId && method != "turn/started") {
            recordChatDiagnostic("stale_turn_notification", id, eventTurnId, JSONObject()
                .put("method", method).put("itemId", eventItemId)
                .put("activeTurnId", activeTurnId).put("latestTurnId", newestTurnId))
            if (method.startsWith("item/")) syncThreadTimeline(id, "stale_turn_notification")
            else uploadChatDiagnostic("stale_turn_notification", id)
            return
        }
        if (id.isNotBlank() && method in setOf("turn/started", "turn/completed", "thread/status/changed")) {
            threadReads.changed(id)
        }
        if (event.has("id")) {
            when (method) {
                "item/commandExecution/requestApproval", "item/fileChange/requestApproval",
                "item/permissions/requestApproval", "item/tool/requestUserInput",
                "execCommandApproval", "applyPatchApproval" -> {
                    if (requests.none { sameChatRequest(it, event) }) requests += event
                    if (id.isNotBlank()) {
                        val requestLine = requestChatLine(event)
                        val fallbackTurnId = running[id].orEmpty().ifBlank { threads.firstOrNull { it.id == id }?.turnId.orEmpty() }
                        messages[id] = upsertChatRequest(messages[id].orEmpty(),
                            anchorChatRequest(requestLine, messages[id].orEmpty(), fallbackTurnId))
                    }
                }
                "mcpServer/elicitation/request" -> {
                    reportChatError("MCP 表单暂不支持，已拒绝本次请求", "表单请求未处理", id)
                    val connection = client ?: return
                    viewModelScope.launch {
                        runCatching { connection.respondToServerRequest(event.get("id"), JSONObject().put("action", "decline")) }
                            .onFailure { reportChatError(it.message.orEmpty(), "拒绝表单失败", id) }
                    }
                }
                "currentTime/read" -> {
                    val connection = client ?: return
                    viewModelScope.launch {
                        runCatching { connection.respondToServerRequest(event.get("id"),
                            JSONObject().put("currentTimeAt", System.currentTimeMillis() / 1000)) }
                            .onFailure { reportChatError(it.message.orEmpty(), "回复时间请求失败", id) }
                    }
                }
                else -> replyUnsupported(event, "当前客户端暂不支持服务器请求：" + method)
            }
            return
        }
        if (method == "item/agentMessage/delta" && id.isNotBlank() && eventItemId.isNotBlank()) {
            val pending = bufferedAgentDeltas.getOrPut(id) { linkedMapOf() }
            val delta = pending[eventItemId]
            if (delta == null) pending[eventItemId] = BufferedAgentDelta(eventTurnId, StringBuilder(params.text("delta")), params.optJSONObject("andriOrigin"))
            else {
                delta.text.append(params.text("delta"))
                params.optJSONObject("andriOrigin")?.let { delta.origin = it }
            }
            if (agentDeltaFlushJobs[id]?.isActive != true) {
                agentDeltaFlushJobs[id] = viewModelScope.launch {
                    delay(32)
                    flushAgentDeltas(id, cancelTimer = false)
                }
            }
            return
        }
        if (id.isNotBlank()) {
            val current = messages[id].orEmpty()
            val updated = applyChatNotification(current, method, params)
            if (updated != current) messages[id] = updated
            if (method in setOf("item/started", "item/completed", "item/agentMessage/delta")) {
                val item = params.optJSONObject("item")
                promoteThread(id)
            }
        }
        when (method) {
            "serverRequest/resolved" -> {
                val requestId = params.opt("requestId")?.toString().orEmpty()
                requests.firstOrNull { it.get("id").toString() == requestId }?.let { request ->
                    val threadId = request.optJSONObject("params")?.text("threadId").orEmpty()
                    if (threadId.isNotBlank()) {
                        val line = requestChatLine(request)
                        val previous = messages[threadId].orEmpty().firstOrNull { it.id == line.id }
                        messages[threadId] = upsertChat(messages[threadId].orEmpty(),
                            anchorChatRequest(previous ?: line, messages[threadId].orEmpty()).copy(
                                status = if (previous?.status == "answered") "answered" else "resolved"))
                    }
                }
                requests.removeAll { it.get("id").toString() == requestId }
                requestAnswers.remove(requestId)
                requestErrors.remove(requestId)
                if (visibleRequestId == requestId) visibleRequestId = null
            }
            "thread/started" -> params.optJSONObject("thread")?.let { upsert(parseThread(it)) }
            "thread/name/updated" -> {
                val name = params.text("threadName")
                if (name.isBlank()) return
                threadNames[id] = name.take(120)
                threads.firstOrNull { it.id == id }?.let { upsert(it.withKnownTitle(name)) }
            }
            "thread/settings/updated" -> params.optJSONObject("threadSettings")?.let { updated ->
                val fallback = threadExecution[id] ?: savedExecution(id) ?: ExecutionOptions(cwd, defaultMode, defaultReasoningEffort)
                if (!hasPendingExecution(id)) threadExecution[id] = executionOptions(updated, fallback)
            }
            "thread/status/changed" -> if (params.optJSONObject("status")?.text("type") == "active") {
                runningConversationRecovery.remember(listOf(id))
                if (id !in running) {
                    running[id] = ""
                    runningSince.putIfAbsent(id, System.currentTimeMillis())
                    syncThreadTimeline(id)
                }
            } else if (running[id].isNullOrBlank()) {
                running.remove(id)
                runningSince.remove(id)
            }
            "thread/queue/changed" -> if (id.isNotBlank()) {
                client?.let { connection -> viewModelScope.launch {
                    runCatching { refreshQueue(id, connection) }
                        .onFailure { if (it !is CancellationException) reportChatError(it.message.orEmpty(), "同步 Codex 队列失败", id) }
                } }
            }
            "turn/started" -> {
                runningConversationRecovery.remember(listOf(id))
                val turnId = params.optJSONObject("turn")?.text("id").orEmpty().ifBlank { eventTurnId }
                val hasRequest = hasRecentMobileTurnRequest(id)
                recordChatDiagnostic("turn.started", id, turnId)
                if (id in startingComposers && hasRequest) {
                    mobileTurnStartedDuringSend += id
                    recordChatDiagnostic("composer.turn.start.confirmed_by_event", id, turnId)
                    clearComposerAfterAcceptance(id)
                }
                running[id] = turnId
                runningSince.putIfAbsent(id, System.currentTimeMillis())
                if (turnId.isNotBlank()) latestTurnIds[id] = turnId
                TaskRecoveryScheduler.enqueue(getApplication(), id, threads.firstOrNull { it.id == id }?.cwd ?: cwd)
                if (!hasRequest) uploadChatDiagnostic("turn_started_without_mobile_request", id)
                promoteThread(id)
                clearTaskStatus(id)
            }
            "turn/completed" -> {
                val stage = activity[id]
                recordChatDiagnostic("turn.completed", id, params.optJSONObject("turn")?.text("id").orEmpty(),
                    JSONObject().put("status", params.optJSONObject("turn")?.text("status").orEmpty()))
                running.remove(id)
                runningSince.remove(id)
                activity.remove(id)
                val turn = params.optJSONObject("turn")
                val failed = turn?.text("status") == "failed"
                val status = turn?.text("status").orEmpty()
                val completedTurnId = turn?.text("id").orEmpty()
                TaskRecoveryScheduler.enqueue(getApplication(), id, threads.firstOrNull { it.id == id }?.cwd ?: cwd, delaySeconds = 0)
                val automated = params.optJSONObject("andriOrigin")?.text("kind").orEmpty().startsWith("monitor_") ||
                    messages[id].orEmpty().any { it.turnId == completedTurnId && it.isMonitorActivity }
                if (status == "completed" && !automated) maybeGenerateThreadTitle(id)
                if (!automated && status in setOf("completed", "failed", "interrupted", "cancelled")) {
                    val threadTitle = threads.firstOrNull { it.id == id }?.title ?: "Andri 任务"
                    val detail = turn?.optJSONObject("error")?.text("message").orEmpty().take(180)
                    val notification = TaskNotifications.complete(getApplication(), id, completedTurnId, status,
                        threadTitle, projectFor(id), detail)
                    if (!notification.sent) {
                        val diagnosticClient = client
                        if (diagnosticClient?.isAlive() == true) viewModelScope.launch {
                            runCatching {
                                diagnosticClient.reportDiagnostic(JSONObject()
                                    .put("type", "task_notification_failed")
                                    .put("time", System.currentTimeMillis())
                                    .put("stage", notification.stage)
                                    .put("reason", notification.reason.take(300))
                                    .put("appVersion", BuildConfig.VERSION_NAME)
                                    .put("androidApi", android.os.Build.VERSION.SDK_INT))
                            }.onFailure {
                                android.util.Log.w("MobileDiagnostics", "Unable to upload notification diagnostic", it)
                                error = "任务通知发送失败（${notification.stage}）；诊断回传也失败：${it.message ?: "SSH/SFTP 不可用"}"
                            }
                        } else error = "任务通知发送失败（${notification.stage}）：${notification.reason}；当前没有可用的 SSH 连接回传诊断。"
                    }
                }
                if (failed) reportChatError(
                    turn?.optJSONObject("error")?.text("message").orEmpty().ifBlank { "Andri 任务失败" },
                    "任务执行失败" + if (stage.isNullOrBlank()) "" else " · " + stage.take(60), id, turn?.text("id").orEmpty(), "turnError:" + turn?.text("id").orEmpty())
                if (id.isNotBlank()) startNativeQueueIfIdle(id)
            }
            "item/started", "item/completed" -> params.optJSONObject("item")?.let { item ->
                if (item.text("type") !in listOf("userMessage", "agentMessage")) {
                    toolItems[item.text("id")] = item
                    activity[id] = if (method == "item/started") {
                        item.text("command").ifBlank { "正在执行：" + item.text("type") }.take(180)
                    } else "工具执行完成，等待 Andri 继续…"
                }
            }
            "error" -> {
                val turnId = params.text("turnId")
                val retry = params.optBoolean("willRetry")
                reportChatError(params.optJSONObject("error")?.text("message").orEmpty().ifBlank { params.text("message") },
                    if (retry) "请求异常，正在重试" else "任务执行异常", id, turnId,
                    if (retry || turnId.isBlank()) "" else "turnError:$turnId")
            }
        }
    }

    private fun replyUnsupported(event: JSONObject, explanation: String) {
        val target = event.optJSONObject("params")?.text("threadId")
        reportChatError(explanation, "请求暂不支持", target)
        val connection = client ?: return
        viewModelScope.launch {
            runCatching { connection.rejectUnsupportedRequest(event.get("id"), event.text("method")) }
                .onFailure { reportChatError(it.message.orEmpty(), "回复请求失败", target) }
        }
    }

    private suspend fun handleWorkspaceDynamicTool(params: JSONObject): JSONObject {
        val threadId = params.text("threadId")
        val project = executionFor(threadId).cwd
        val arguments = params.optJSONObject("arguments") ?: JSONObject()
        return when (params.text("tool")) {
            "workspace_get_state" -> {
                val state = workspaceApplicationContext(threadId, project, null, includeActionInstructions = false)
                    .optJSONObject("andri-mobile-workspace")?.text("value").orEmpty()
                dynamicWorkspaceToolResult(true, state.ifBlank { "工作区尚无打开的页面。" })
            }
            "workspace_open" -> {
                val requested = arguments.text("target").trim()
                require(requested.isNotBlank()) { "请提供要打开的文件路径、目录或网页地址。" }
                val target = workspacePreviewTarget(requested, project)
                    ?: error("无法在工作区中打开：$requested")
                val requestId = java.util.UUID.randomUUID().toString()
                val completion = CompletableDeferred<Boolean>()
                workspaceOpenCompletions[requestId] = completion
                workspaceOpenRequests = workspaceOpenRequests + WorkspaceOpenRequest(
                    requestId, threadId, target.navigationLink, target.linkBase)
                val opened = try { kotlinx.coroutines.withTimeout(30_000) { completion.await() } }
                finally {
                    workspaceOpenCompletions.remove(requestId)
                    workspaceOpenRequests = workspaceOpenRequests.filterNot { it.id == requestId }
                }
                if (opened) dynamicWorkspaceToolResult(true, "已在手机工作区的新标签中打开：${target.displayName}")
                else dynamicWorkspaceToolResult(false, "手机工作区没有打开该页面。")
            }
            "workspace_browser" -> {
                val action = arguments.text("action").trim()
                require(action in setOf("inspect", "screenshot", "click", "fill", "press", "scroll", "refresh", "back")) { "不支持的浏览器操作。" }
                if (action == "click") require(arguments.text("selector").isNotBlank() || arguments.text("text").isNotBlank()) { "click 需要 selector 或 text。" }
                if (action == "fill") require(arguments.text("selector").isNotBlank() && arguments.has("value")) { "fill 需要 selector 和 value。" }
                if (action == "press") require(arguments.text("selector").isNotBlank() && arguments.text("key").isNotBlank()) { "press 需要 selector 和 key。" }
                val requestId = java.util.UUID.randomUUID().toString()
                val completion = CompletableDeferred<JSONObject>()
                workspaceBrowserCompletions[requestId] = completion
                workspaceBrowserRequests = workspaceBrowserRequests + WorkspaceBrowserRequest(requestId, threadId, action, arguments,
                    project = project)
                try { kotlinx.coroutines.withTimeout(60_000) { completion.await() } }
                finally {
                    workspaceBrowserCompletions.remove(requestId)
                    workspaceBrowserRequests = workspaceBrowserRequests.filterNot { it.id == requestId }
                }
            }
            else -> dynamicWorkspaceToolResult(false, "未知的手机工作区工具：${params.text("tool")}")
        }
    }

    private fun dynamicWorkspaceToolResult(success: Boolean, text: String): JSONObject = JSONObject()
        .put("success", success)
        .put("contentItems", JSONArray().put(JSONObject().put("type", "inputText").put("text", text)))

    fun respond(request: JSONObject, approved: Boolean, answers: Map<String, String> = emptyMap()) {
        val requestId = request.get("id").toString()
        if (requestId in respondingRequests || requests.none { sameChatRequest(it, request) }) return
        val connection = client ?: return
        respondingRequests += requestId
        requestErrors.remove(requestId)
        actions.launch {
            val outcome = submitServerRequest(requestId, respondingRequests, requestErrors) {
                val method = request.text("method")
                val result = when (method) {
                    "item/tool/requestUserInput" -> requestAnswersResult(
                        request.optJSONObject("params")?.optJSONArray("questions"), answers)
                    "item/permissions/requestApproval" -> JSONObject().put("scope", "turn")
                        .put("permissions", if (approved) request.getJSONObject("params").getJSONObject("permissions") else JSONObject())
                    "execCommandApproval", "applyPatchApproval" -> JSONObject().put("decision", if (approved) "approved" else "denied")
                    else -> JSONObject().put("decision", if (approved) "accept" else "decline")
                }
                connection.respondToServerRequest(request.get("id"), result)
                requireCurrent(connection)
                val threadId = request.optJSONObject("params")?.text("threadId").orEmpty()
                if (threadId.isNotBlank()) {
                    val line = requestChatLine(request)
                    val summary = if (method == "item/tool/requestUserInput") {
                        val questions = request.optJSONObject("params")?.optJSONArray("questions") ?: JSONArray()
                        (0 until questions.length()).mapNotNull { i -> questions.optJSONObject(i)?.let { question ->
                            question.text("question") + "\n" + if (question.optBoolean("isSecret")) "已提交保密回答" else answers[question.text("id")].orEmpty()
                        } }.joinToString("\n\n")
                    } else line.text
                    messages[threadId] = upsertChat(messages[threadId].orEmpty(),
                        anchorChatRequest(line, messages[threadId].orEmpty()).copy(text = summary,
                        answers = if (method == "item/tool/requestUserInput") line.questions.mapIndexed { index, question ->
                            if (question.secret) "已提交保密回答" else answers[lineQuestionId(request, index)].orEmpty()
                        } else emptyList(),
                        status = if (method == "item/tool/requestUserInput") "answered" else if (approved) "approved" else "declined"))
                }
                requests.removeAll { sameChatRequest(it, request) }
                requestAnswers.remove(requestId)
                requestErrors.remove(requestId)
                if (visibleRequestId == requestId) visibleRequestId = null
            }
            outcome.exceptionOrNull()?.let { error ->
                reportChatError(error.message.orEmpty(), "回复审批失败", request.optJSONObject("params")?.text("threadId"))
            }
        }
    }

    private fun lineQuestionId(request: JSONObject, index: Int): String =
        request.optJSONObject("params")?.optJSONArray("questions")?.optJSONObject(index)?.text("id").orEmpty()

    fun sendQuestionAnswers(line: ChatLine, answers: List<String>, skip: Boolean = false) {
        val id = activeId ?: return
        val connection = client ?: return
        if (!canSendToThread(id) || id in sending || id in queueSubmitting || line.id in answeredQuestionItems ||
            answers.size != line.questions.size || (!skip && answers.any { it.isBlank() })) return
        val current = messages[id].orEmpty()
        val index = current.indexOfFirst { it.id == line.id }
        if (index < 0 || current.drop(index + 1).any { it.role == "user" }) return
        val prompt = if (skip) "先根据现有信息出一版草稿；尚未确定的问题请明确标注，不要替我作出关键决定。\n" + line.questions.joinToString("\n") { it.title }
            else line.questions.zip(answers).joinToString("\n\n") { (question, answer) -> question.title + "\n我的选择：" + answer }
        val selectedModel = model
        val options = currentExecution
        sending += id
        actions.launch {
            try {
                val turnId = running[id]
                if (!turnId.isNullOrBlank()) connection.steerTurn(id, turnId, prompt)
                else {
                    check(id !in running) { "正在同步任务状态，请稍后提交" }
                    val startRevision = threadReads.revision(id)
                    val startedTurnId = connection.sendTurn(id, selectedModel, prompt, options = options)
                    requireCurrent(connection)
                    confirmStartedTurn(id, startedTurnId, startRevision)
                    executionApplied(id, options)
                }
                requireCurrent(connection)
                answeredQuestionItems += line.id
                questionAnswerDrafts.remove(line.id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reportChatError(e.message.orEmpty(), "提交选择失败", id)
            } finally { if (client === connection) sending.remove(id) }
        }
    }

    override fun onCleared() {
        ConnectionDiagnostics.event("connection_session_cleared", JSONObject()
            .put("diagnosticId", client?.diagnosticId.orEmpty()).put("connected", connected)
            .put("connecting", connecting).put("connectionJobActive", connectionJob?.isActive == true))
        settings.unregisterOnSharedPreferenceChangeListener(taskStatusListener)
        flushAllAgentDeltas()
        historyJob?.cancel()
        historyClient?.let { connection -> kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { connection.close() } }
        reconnectJob?.cancel()
        connectionJob?.cancel()
        synchronizationJob?.cancel()
        threadPreloads.cancel()
        runningThreadDiscovery.cancel()
        client?.setServerMessageHandler { }
    }
}

internal fun upsertChat(current: List<ChatLine>, line: ChatLine): List<ChatLine> {
    val index = current.indexOfFirst { it.id == line.id && it.id.isNotBlank() }
    return current.toMutableList().apply { if (index < 0) add(line) else set(index, line) }
}

internal fun mergeHistory(
    history: List<ChatLine>,
    current: List<ChatLine>,
    latestPage: Boolean = false,
    activeTurnId: String = "",
    preferCurrent: Boolean = false
): List<ChatLine> {
    if (history.isEmpty()) return current
    if ((history + current).any { it.role == "error" }) {
        val merged = mergeHistory(
            history.filter { it.role != "error" }, current.filter { it.role != "error" }, latestPage, activeTurnId, preferCurrent
        ).toMutableList()
        val failures = (history + current).filter { it.role == "error" }.associateBy { it.id }.values
        failures.toList().asReversed().forEach { failure ->
            val anchor = merged.indexOfLast { it.id == failure.afterId && failure.afterId.isNotBlank() }
            val turn = merged.indexOfLast { it.turnId == failure.turnId && failure.turnId.isNotBlank() }
            merged.add(if (anchor >= 0) anchor + 1 else if (turn >= 0) turn + 1 else merged.size, failure)
        }
        return merged
    }
    // A reconnect page is small, but `current` can contain a long locally loaded
    // conversation. Index IDs once so each incoming line does not rescan that
    // entire window. The old implementation made this path quadratic as history
    // grew, especially while restoring a long conversation.
    val historyIds = history.mapTo(HashSet(history.size)) { it.id }
    val currentById = current.asReversed().associateBy { it.id }
    val firstOverlap = current.indexOfFirst { it.id in historyIds }
    val prefix = if (firstOverlap < 0) emptyList() else current.take(firstOverlap)
    val merged = history.map { saved ->
        currentById[saved.id]?.let { live ->
            // History is authoritative after reconnect. Preserve a genuinely longer
            // live prefix; equal text must take the saved completed status.
            retainChatItemDetails(when {
                preferCurrent -> live
                live.text.startsWith(saved.text) && live.text != saved.text -> live
                else -> saved
            }, live)
        } ?: saved
    }
    val remaining = current.drop(if (firstOverlap < 0) 0 else firstOverlap)
        .filter { live -> live.id !in historyIds }
    if (!latestPage) {
        val knownTurns = merged.mapNotNullTo(HashSet()) { it.turnId.takeIf(String::isNotBlank) }
        val (sameTurn, laterRows) = remaining.partition { it.turnId in knownTurns }
        return restoreQuestionPositions(prefix + insertMissingChatRows(merged, sameTurn, current) + laterRows, current)
    }

    // A latest-page response can omit older cached turns. Appending every
    // unmatched cached line after the page moves old messages to the bottom.
    // Reinsert lines into a turn already present in the page, keep an active
    // turn at the end, and retain other omitted turns before the page.
    val omittedOlderLines = mutableListOf<ChatLine>()
    val liveTail = mutableListOf<ChatLine>()
    val additionsByTurn = LinkedHashMap<String, MutableList<ChatLine>>()
    val mergedTurnIds = merged.mapNotNullTo(HashSet()) { it.turnId.takeIf(String::isNotBlank) }
    remaining.forEach { line ->
        val turnId = line.turnId
        when {
            turnId in mergedTurnIds ->
                additionsByTurn.getOrPut(turnId) { mutableListOf() }.add(line)
            line.streaming || line.turnId.isBlank() || line.turnId == activeTurnId ||
                line.status in setOf("inProgress", "pending", "waiting") -> liveTail.add(line)
            else -> omittedOlderLines.add(line)
        }
    }
    val orderedHistory = insertMissingChatRows(merged, additionsByTurn.values.flatten(), current)
    return restoreQuestionPositions(prefix + omittedOlderLines + orderedHistory + liveTail, current)
}

internal fun chatFailure(current: List<ChatLine>, details: String, stage: String, turnId: String = "", eventId: String = ""): ChatLine {
    val anchor = current.lastOrNull { it.role != "error" && (turnId.isBlank() || it.turnId == turnId) }
        ?: current.lastOrNull { it.role != "error" }
    return ChatLine("error", details, eventId.ifBlank { "localError:" + java.util.UUID.randomUUID() }, turnId, stage, anchor?.id.orEmpty())
}
