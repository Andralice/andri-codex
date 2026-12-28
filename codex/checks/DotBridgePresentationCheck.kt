package com.codexserver.mobile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DotBridgePresentationCheck {
    @Test fun pageAcknowledgementRequiresTheActualVisibleThreadAndPage() {
        val request = DotBridgeNavigation("1", "workspace", "a")
        assertTrue(dotBridgeNavigationMatches(request, "workspace", "a"))
        assertFalse(dotBridgeNavigationMatches(request, "workspace", "b"))
        assertFalse(dotBridgeNavigationMatches(request, "thread-loading", "a"))
        assertFalse(dotBridgeNavigationMatches(request, "chat", "a"))
        assertTrue(dotBridgeNavigationMatches(request.copy(page = "chat"), "chat", "a"))
        assertTrue(dotBridgeNavigationMatches(request.copy(page = "threads"), "empty-chat", null))
        assertFalse(dotBridgeNavigationMatches(request.copy(page = "threads"), "empty-chat", "a"))
        assertFalse(dotBridgeNavigationMatches(request.copy(page = "browser"), "browser", "a"))
    }

    @Test fun anUnknownSendResultIsNeverReportedAsSucceeded() {
        assertEquals("unknown", bridgeUnknown("not confirmed").state)
        assertEquals("rejected", bridgeRejected("not submitted").state)
        val accepted = bridgeSuccess(JSONObject().put("turnId", "t"))
        assertEquals("succeeded", accepted.state)
        assertEquals("t", accepted.result.getString("turnId"))
    }

    @Test fun pairingGrantIsBoundToItsProfile() {
        val parsed = dotBridgeGrantFrom(JSONObject().put("id", "grant")
            .put("profileId", "owner-andri").put("expiresAt", 123L))
        assertEquals("owner-andri", parsed.profileId)
        assertEquals(123L, parsed.expiresAt)
    }
}
