package com.igprod.solaris.core.dsm

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket

/** The VPN sweep's knock and ping, against servers on this machine. */
class VpnSweepTest {

    private val loopback = InetAddress.getLoopbackAddress().hostAddress!!

    @Test
    fun knockKeepsOnlyThePortsThatAccept() {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { open ->
            // A port freed again: nothing listens there now.
            val closed = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { it.localPort }
            val answered = VpnSweep.knock(listOf(loopback to open.localPort, loopback to closed))
            assertEquals(setOf(loopback to open.localPort), answered)
        }
    }

    @Test
    fun dsmPingPageIsAFind() = serving("""{"boot_done":true,"success":true}""") { port ->
        assertEquals(FoundNas("", "", loopback, port), VpnSweep.probe(loopback, listOf(port), setOf(port)))
    }

    @Test
    fun anotherWebServerIsNoNas() = serving("<html><body>Router</body></html>") { port ->
        assertNull(VpnSweep.probe(loopback, listOf(port), setOf(port)))
    }

    @Test
    fun aPortThatDidNotAnswerIsNotAsked() = serving("""{"boot_done":true,"success":true}""") { port ->
        assertNull(VpnSweep.probe(loopback, listOf(port), emptySet()))
    }

    private fun serving(answer: String, check: (port: Int) -> Unit) {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val body = answer.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            check(server.address.port)
        } finally {
            server.stop(0)
        }
    }
}
