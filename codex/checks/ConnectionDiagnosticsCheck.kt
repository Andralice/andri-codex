package com.codexserver.mobile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.SocketTimeoutException

class ConnectionDiagnosticsCheck {
    @Test fun categoriesNeverReturnExceptionText() {
        assertEquals("timeout", connectionErrorCategory(SocketTimeoutException("secret host timed out")))
        assertEquals("network_changed", connectionErrorCategory(IllegalStateException("网络已切换，正在恢复连接")))
        assertEquals("websocket_closed", connectionErrorCategory(IllegalStateException("SSH/Codex 通道已关闭 (1006) connection reset")))
        assertEquals("other", connectionErrorCategory(IllegalStateException("private server detail")))
    }
}
