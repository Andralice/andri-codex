package com.codexserver.mobile

import org.json.JSONObject

internal data class DotBridgeGrant(val id: String, val profileId: String, val expiresAt: Long)
internal fun dotBridgeGrantFrom(row: JSONObject) = DotBridgeGrant(
    row.getString("id"), row.getString("profileId"), row.getLong("expiresAt"))

internal data class DotBridgeNavigation(val id: String, val page: String, val threadId: String)
internal data class DotBridgeResult(val state: String, val result: JSONObject)

internal fun bridgeSuccess(result: JSONObject) = DotBridgeResult("succeeded", result)
internal fun bridgeRejected(message: String) = DotBridgeResult("rejected", JSONObject().put("message", message))
internal fun bridgeUnknown(message: String) = DotBridgeResult("unknown", JSONObject().put("message", message))

/** UI routing is limited to the app's own pages; there is no generic tap or shell API. */
internal fun dotBridgeNavigationMatches(request: DotBridgeNavigation, destination: String, activeThread: String?): Boolean =
    when (request.page) {
        "threads" -> destination == "empty-chat" && activeThread == null
        "chat" -> destination == "chat" && activeThread == request.threadId
        "workspace" -> destination == "workspace" && activeThread == request.threadId
        else -> false
    }
