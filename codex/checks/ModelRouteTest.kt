package com.codexserver.mobile

import org.junit.Assert.*
import org.junit.Test

class ModelRouteTest {
    @Test fun commandsAndResults() {
        assertEquals("sudo -n /usr/local/sbin/codex-model-route relay", modelRouteCommand("relay"))
        assertThrows(IllegalArgumentException::class.java) { modelRouteCommand("relay; id") }
        assertEquals("direct", parseModelRoute(RemoteCommandOutput("route=direct\ntunnel=inactive\n", "", 0)))
        assertEquals("relay", parseModelRoute(RemoteCommandOutput("route=relay\ntunnel=active\n", "", 0)))
        assertThrows(IllegalStateException::class.java) { parseModelRoute(RemoteCommandOutput("route=direct", "failed", 1)) }
        assertThrows(IllegalStateException::class.java) { parseModelRoute(RemoteCommandOutput("unexpected", "", 0)) }
        assertThrows(IllegalStateException::class.java) { parseModelRoute(RemoteCommandOutput("route=direct\nroute=relay", "", 0)) }
    }
}
