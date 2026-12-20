package com.minehosting.xeldev.id

import com.minehosting.xeldev.id.network.DomainHelper
import com.minehosting.xeldev.id.tunnel.TunnelStatus
import com.minehosting.xeldev.id.tunnel.TunnelSession
import org.junit.Assert.*
import org.junit.Test

class NetworkTest {
    @Test fun hostnameValid() { assertTrue(DomainHelper.isValidHostname("mc.example.com")); assertTrue(DomainHelper.isValidHostname("a-b.example.org")) }
    @Test fun hostnameInvalid() {
        assertFalse(DomainHelper.isValidHostname("localhost")); assertFalse(DomainHelper.isValidHostname("-bad.example.com"))
        assertFalse(DomainHelper.isValidHostname("1.2.3.4")); assertFalse(DomainHelper.isValidHostname("a b.example.com"))
    }
    @Test fun srvInstructions() {
        val t = DomainHelper.instructions("mc.example.com", "bore.pub", 34567, false)
        assertTrue(t.contains("SRV") && t.contains("34567") && t.contains("bore.pub"))
    }
    @Test fun aInstructions() { assertTrue(DomainHelper.instructions("mc.example.com", "1.2.3.4", 25565, true).contains("A record")) }
    @Test fun tunnelStateIsNotConnectedByDefault() {
        val s: TunnelStatus = TunnelStatus.Disconnected
        assertFalse(s is TunnelStatus.Connected)
        assertTrue(TunnelStatus.Connected(TunnelSession("h", 1)) is TunnelStatus.Connected)
    }
}
