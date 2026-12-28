package com.codexserver.mobile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.net.URI
import java.net.URL

internal data class AuthUser(val id: String, val username: String, val role: String) {
    val isOwner: Boolean get() = role == "owner"
}

internal data class ManagedMember(val id: String, val username: String, val status: String) {
    val enabled: Boolean get() = status == "active"
}

internal data class ServerProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val username: String,
    val workspaceRoot: String,
    val hostKeyFingerprint: String,
    val ownerManaged: Boolean
)

internal data class AuthResult(
    val user: AuthUser,
    val profiles: List<ServerProfile>,
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresIn: Int
)

internal data class WorkbookItem(val id: String, val kind: String, val data: JSONObject,
    val revision: Int, val createdAt: Long, val updatedAt: Long, val deleted: Boolean)

internal class AuthHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

internal class AuthApi(context: Context) {
    private val appContext = context.applicationContext
    private val secrets = SecureStore(appContext, "auth")
    private val baseUrl = BuildConfig.AUTH_BASE_URL.trim().trimEnd('/')
    private val pinnedSslSocketFactory: SSLSocketFactory by lazy { createPinnedSslSocketFactory() }

    val configured: Boolean
        get() = runCatching {
            val uri = URI(baseUrl)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null
        }.getOrDefault(false)

    fun currentAccountId(): String = secrets.get("accountId")
    fun hasRefreshToken(): Boolean = secrets.get("refreshToken").isNotBlank()

    fun clearLocalTokens() {
        secrets.remove("accessToken")
        secrets.remove("refreshToken")
    }

    suspend fun login(username: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val response = request("POST", "/v1/auth/login", body = JSONObject()
            .put("username", username).put("password", password))
        storeResult(parseResult(response))
    }

    suspend fun restore(): AuthResult = withContext(Dispatchers.IO) {
        val refresh = secrets.get("refreshToken")
        check(refresh.isNotBlank()) { "请登录账号" }
        val response = request("POST", "/v1/auth/refresh", body = JSONObject().put("refreshToken", refresh))
        storeResult(parseResult(response))
    }

    suspend fun refresh(): AuthResult = restore()

    suspend fun logout() = withContext(Dispatchers.IO) {
        if ((secrets.get("accessToken").isNotBlank() || secrets.get("refreshToken").isNotBlank()) && configured) runCatching {
            request("POST", "/v1/auth/logout", accessToken = usableAccessToken(), body = JSONObject())
        }
        secrets.remove("accessToken")
        secrets.remove("refreshToken")
    }

    suspend fun addProfile(profile: ServerProfile): ServerProfile = withContext(Dispatchers.IO) {
        val response = request("POST", "/v1/profiles", usableAccessToken(), JSONObject()
            .put("name", profile.name).put("host", profile.host).put("port", profile.port)
            .put("username", profile.username).put("workspaceRoot", profile.workspaceRoot)
            .put("hostKeyFingerprint", profile.hostKeyFingerprint))
        profileFrom(response.getJSONObject("profile"))
    }

    suspend fun deleteProfile(profileId: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/v1/profiles/${profileId.safePathSegment()}", usableAccessToken())
    }

    suspend fun registerMemberSshKey(publicKey: String): String = withContext(Dispatchers.IO) {
        request("POST", "/v1/me/ssh-keys", usableAccessToken(), JSONObject().put("publicKey", publicKey))
            .getJSONObject("key").getString("fingerprint")
    }

    suspend fun isMemberSshKeyProvisioned(fingerprint: String): Boolean = withContext(Dispatchers.IO) {
        val rows = request("GET", "/v1/me/ssh-keys", usableAccessToken()).optJSONArray("keys") ?: JSONArray()
        (0 until rows.length()).asSequence().mapNotNull { rows.optJSONObject(it) }
            .firstOrNull { it.optString("fingerprint") == fingerprint }?.optBoolean("provisioned") == true
    }

    suspend fun createMember(username: String, password: String): AuthUser = withContext(Dispatchers.IO) {
        val response = request("POST", "/v1/admin/users", usableAccessToken(), JSONObject()
            .put("username", username).put("password", password))
        userFrom(response.getJSONObject("user"))
    }

    suspend fun listMembers(): List<ManagedMember> = withContext(Dispatchers.IO) {
        val rows = request("GET", "/v1/admin/users", usableAccessToken()).optJSONArray("users") ?: JSONArray()
        (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.map {
            ManagedMember(it.getString("id"), it.getString("username"), it.getString("status"))
        }
    }

    suspend fun disableMember(userId: String) = withContext(Dispatchers.IO) {
        request("POST", "/v1/admin/users/${userId.safePathSegment()}/disable", usableAccessToken(), JSONObject())
    }

    suspend fun enableMember(userId: String) = withContext(Dispatchers.IO) {
        request("POST", "/v1/admin/users/${userId.safePathSegment()}/enable", usableAccessToken(), JSONObject())
    }

    suspend fun resetMemberPassword(userId: String, password: String) = withContext(Dispatchers.IO) {
        request("PUT", "/v1/admin/users/${userId.safePathSegment()}/password", usableAccessToken(),
            JSONObject().put("password", password))
    }

    suspend fun listWorkbookItems(kind: String = "", since: Long = 0L, includeDeleted: Boolean = false): Pair<List<WorkbookItem>, Long> = withContext(Dispatchers.IO) {
        require(kind.isBlank() || kind in setOf("task", "daily", "note", "review", "template"))
        val token = usableAccessToken()
        val items = mutableListOf<WorkbookItem>()
        var offset = 0
        var serverTime = System.currentTimeMillis()
        while (true) {
            val query = buildList {
                if (kind.isNotBlank()) add("kind=${java.net.URLEncoder.encode(kind, "UTF-8")}")
                if (since > 0L) add("since=$since")
                if (includeDeleted) add("includeDeleted=true")
                add("limit=2"); add("offset=$offset")
            }.joinToString("&")
            val response = request("GET", "/v1/workbook/items?$query", token)
            val rows = response.optJSONArray("items") ?: JSONArray()
            (0 until rows.length()).mapNotNullTo(items) { rows.optJSONObject(it)?.let(::workbookItemFrom) }
            serverTime = response.optLong("serverTime", serverTime)
            if (rows.length() < 2) break
            offset += rows.length()
        }
        items to serverTime
    }

    suspend fun createWorkbookItem(kind: String, data: JSONObject): WorkbookItem = withContext(Dispatchers.IO) {
        require(kind in setOf("task", "daily", "note", "review", "template"))
        request("POST", "/v1/workbook/items", usableAccessToken(), JSONObject().put("kind", kind).put("data", data))
            .getJSONObject("item").let(::workbookItemFrom)
    }

    suspend fun updateWorkbookItem(item: WorkbookItem, kind: String = item.kind, data: JSONObject = item.data): WorkbookItem = withContext(Dispatchers.IO) {
        request("PUT", "/v1/workbook/items/${item.id.safePathSegment()}", usableAccessToken(),
            JSONObject().put("kind", kind).put("data", data).put("revision", item.revision))
            .getJSONObject("item").let(::workbookItemFrom)
    }

    suspend fun archiveWorkbookItem(item: WorkbookItem): WorkbookItem = withContext(Dispatchers.IO) {
        request("DELETE", "/v1/workbook/items/${item.id.safePathSegment()}", usableAccessToken(), JSONObject().put("revision", item.revision))
            .getJSONObject("item").let(::workbookItemFrom)
    }

    suspend fun createDotBridgeGrant(profileId: String, pairingCode: String): DotBridgeGrant = withContext(Dispatchers.IO) {
        request("POST", "/v1/dot-bridge/grants", usableAccessToken(), JSONObject()
            .put("profileId", profileId).put("tokenHash", pairingCode)
            .put("scopes", JSONArray(listOf("read", "send", "navigate"))))
            .getJSONObject("grant").let(::dotBridgeGrantFrom)
    }

    suspend fun listDotBridgeGrants(): List<DotBridgeGrant> = withContext(Dispatchers.IO) {
        val rows = request("GET", "/v1/dot-bridge/grants", usableAccessToken()).optJSONArray("grants") ?: JSONArray()
        (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::dotBridgeGrantFrom) }
    }

    suspend fun revokeDotBridgeGrant(id: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/v1/dot-bridge/grants/${id.safePathSegment()}", usableAccessToken())
    }

    suspend fun claimDotBridgeCommand(grant: DotBridgeGrant): JSONObject? = withContext(Dispatchers.IO) {
        request("POST", "/v1/dot-bridge/device/claim", usableAccessToken(), JSONObject()
            .put("grantId", grant.id).put("profileId", grant.profileId)).optJSONObject("command")
    }

    suspend fun completeDotBridgeCommand(grant: DotBridgeGrant, command: JSONObject, state: String, result: JSONObject) =
        withContext(Dispatchers.IO) {
            request("POST", "/v1/dot-bridge/device/complete", usableAccessToken(), JSONObject()
                .put("grantId", grant.id).put("profileId", grant.profileId)
                .put("id", command.getString("id")).put("claimNonce", command.getString("claimNonce"))
                .put("state", state).put("result", result))
        }

    fun accessToken(): String = secrets.get("accessToken")

    private suspend fun usableAccessToken(): String {
        val token = secrets.get("accessToken")
        val expires = secrets.get("accessExpiresAt").toLongOrNull() ?: 0L
        if (token.isNotBlank() && expires > System.currentTimeMillis() + 60_000L) return token
        return restore().accessToken
    }

    private fun storeResult(result: AuthResult): AuthResult {
        secrets.put("accessToken", result.accessToken)
        secrets.put("refreshToken", result.refreshToken)
        secrets.put("accountId", result.user.id)
        secrets.put("username", result.user.username)
        secrets.put("role", result.user.role)
        secrets.put("accessStoredAt", System.currentTimeMillis().toString())
        secrets.put("accessExpiresAt", (System.currentTimeMillis() + result.accessExpiresIn * 1000L).toString())
        return result
    }

    private fun request(method: String, path: String, accessToken: String = "", body: JSONObject? = null): JSONObject {
        check(configured) { "登录服务尚未配置，请安装正式客户端或联系管理员" }
        val uri = URI(baseUrl + path)
        check(uri.scheme == "https") { "登录服务必须使用 HTTPS" }
        val connection = (URL(uri.toASCIIString()).openConnection() as HttpsURLConnection).apply {
            // The login endpoint uses a long-lived self-signed certificate pinned
            // in this APK because the server is reachable through a non-standard
            // NAT port and has no domain name. SSH host-key verification remains
            // separate and still uses the profile fingerprint.
            sslSocketFactory = pinnedSslSocketFactory
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (accessToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $accessToken")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= 128 * 1024) { "登录服务响应过大" }
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }.orEmpty()
            val value = runCatching { JSONObject(payload) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val error = value.optJSONObject("error")
                throw AuthHttpException(status,
                    error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: if (status in 300..399) "登录服务拒绝了不安全的跳转" else "登录失败（HTTP $status）")
            }
            return value
        } finally {
            connection.disconnect()
        }
    }

    private fun createPinnedSslSocketFactory(): SSLSocketFactory {
        val certificate = appContext.resources.openRawResource(R.raw.andri_auth_certificate).use {
            CertificateFactory.getInstance("X.509").generateCertificate(it)
        }
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("andri-auth", certificate)
        }
        val trustManagers = javax.net.ssl.TrustManagerFactory.getInstance(
            javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()
        ).apply { init(keyStore) }.trustManagers
        return SSLContext.getInstance("TLS").apply {
            init(null, trustManagers, SecureRandom())
        }.socketFactory
    }

    private fun parseResult(response: JSONObject): AuthResult {
        val user = userFrom(response.getJSONObject("user"))
        val profiles = response.optJSONArray("profiles") ?: JSONArray()
        return AuthResult(user, profiles.mapProfiles(), response.getString("accessToken"),
            response.getString("refreshToken"), response.optInt("accessExpiresIn", 900))
    }

    private fun JSONArray.mapProfiles(): List<ServerProfile> = buildList {
        for (index in 0 until length()) optJSONObject(index)?.let { add(profileFrom(it)) }
    }

    private fun userFrom(value: JSONObject) = AuthUser(value.getString("id"), value.getString("username"), value.getString("role"))

    private fun profileFrom(value: JSONObject) = ServerProfile(
        id = value.getString("id"), name = value.getString("name"), host = value.getString("host"),
        port = value.getInt("port"), username = value.getString("username"),
        workspaceRoot = value.getString("workspaceRoot"),
        hostKeyFingerprint = value.getString("hostKeyFingerprint"), ownerManaged = value.optBoolean("ownerManaged")
    )

    private fun workbookItemFrom(value: JSONObject) = WorkbookItem(
        id = value.getString("id"), kind = value.getString("kind"), data = value.optJSONObject("data") ?: JSONObject(),
        revision = value.getInt("revision"), createdAt = value.optLong("createdAt"),
        updatedAt = value.optLong("updatedAt"), deleted = value.optBoolean("deleted"))

    private fun String.safePathSegment(): String {
        require(matches(Regex("[a-f0-9]{32}"))) { "无效的账号或服务器标识" }
        return this
    }
}
