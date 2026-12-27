package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.math.BigInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyAdbTransportTest {
    @Test fun transportChoiceDoesNotRequirePairingOnEveryAndroid11Tv() {
        assertFalse(LocalAdbShellBridge.canUsePairedFallback(28, false, false))
        assertTrue(LocalAdbShellBridge.canUsePairedFallback(30, false, false))
        assertFalse(LocalAdbShellBridge.canUsePairedFallback(30, true, false))
        assertFalse(LocalAdbShellBridge.canUsePairedFallback(30, false, true))
        assertTrue(LocalAdbShellBridge.canUsePairedFallback(34, false, false))
    }

    @Test fun sendsTerminatedPublicKeyThenWaitsForConsentAndVerifiesShell() = exercise(grant = true)
    @Test fun unansweredConsentHasSpecificTimeoutAndNoAccess() = exercise(grant = false)

    private fun exercise(grant: Boolean) {
        val loopback = InetAddress.getByName("127.0.0.1")
        val bridge = LocalAdbShellBridge(InstrumentationRegistry.getInstrumentation().targetContext)
        val workers = Executors.newFixedThreadPool(2)
        val receivedKey = CountDownLatch(1)
        val consent = CountDownLatch(1)
        try {
            ServerSocket(0, 1, loopback).use { server ->
                server.soTimeout = 5000
                val daemon = workers.submit {
                    server.accept().use { wire ->
                        wire.soTimeout = 5000
                        assertEquals(CNXN, wire.receive().command)
                        val challenge = "Android 9 authorization fixture".toByteArray()
                        val token = MessageDigest.getInstance("SHA-1").digest(challenge)
                        wire.send(AUTH, 1, 0, token)
                        val signed = wire.receive()
                        assertEquals(AUTH, signed.command)
                        assertEquals(2, signed.arg0)
                        wire.send(AUTH, 1, 0, token)
                        val offered = wire.receive()
                        assertEquals(AUTH, offered.command)
                        assertEquals(3, offered.arg0)
                        assertEquals(0, offered.payload.last().toInt())
                        val encoded = offered.payload.decodeToString().substringBefore(' ')
                        val binary = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                        val key = ByteBuffer.wrap(binary).order(LITTLE_ENDIAN)
                        assertEquals(64, key.int)
                        key.int // Montgomery parameter is irrelevant to signature verification here.
                        val modulus = ByteArray(256).also(key::get).reversedArray()
                        key.position(520)
                        val rsa = KeyFactory.getInstance("RSA").generatePublic(
                            RSAPublicKeySpec(BigInteger(1, modulus), BigInteger.valueOf(key.int.toLong())))
                        assertTrue(Signature.getInstance("SHA1withRSA").run {
                            initVerify(rsa)
                            update(challenge)
                            verify(signed.payload)
                        })
                        receivedKey.countDown()
                        if (!grant) {
                            assertEquals(-1, wire.getInputStream().read())
                        } else {
                            assertTrue(consent.await(5, TimeUnit.SECONDS))
                            wire.send(CNXN, 0x01000001, 4096, "device::features=shell_v2\u0000".toByteArray())
                            for ((command, output, exit) in listOf(
                                Triple("id -u", "2000\n", 0), Triple("echo RFTV_ADB_READY", "RFTV_ADB_READY\n", 0),
                                Triple("am kill-all", "", 0), Triple("am kill-all", "permission denied\n", 1),
                                Triple("am kill-all", "Error: unsupported\n", 0))) {
                                val open = wire.receive()
                                assertEquals(OPEN, open.command)
                                assertEquals("shell,v2,raw:$command\u0000", open.payload.decodeToString())
                                val host = open.arg0
                                wire.send(OKAY, 1, host)
                                val bytes = output.toByteArray()
                                val shell = ByteBuffer.allocate(11 + bytes.size).order(LITTLE_ENDIAN)
                                    .put(1).putInt(bytes.size).put(bytes).put(3).putInt(1).put(exit.toByte()).array()
                                wire.send(WRTE, 1, host, shell)
                                assertEquals(OKAY, wire.receive().command)
                                assertEquals(CLSE, wire.receive().command)
                                wire.send(CLSE, 1, host)
                            }
                        }
                    }
                }
                val result = workers.submit<Throwable?> {
                    runCatching {
                        bridge.connectLegacySocket(Socket(loopback, server.localPort), 3000, if (grant) 5000 else 600)
                    }.exceptionOrNull()
                }
                assertTrue("Daemon must receive valid signature and public key", receivedKey.await(8, TimeUnit.SECONDS))
                assertFalse("Access before TV consent", bridge.isConnected)
                assertFalse("RAM cleanup cannot send a command before consent", bridge.clearCachedProcesses())
                consent.countDown()
                val failure = result.get(10, TimeUnit.SECONDS)
                if (grant) {
                    assertNull(failure?.stackTraceToString(), failure)
                    assertEquals(2000, bridge.connectedUid)
                    assertTrue("Only verified successful cached-process cleanup is accepted", bridge.clearCachedProcesses())
                    assertFalse("Nonzero shell exit is not success", bridge.clearCachedProcesses())
                    assertFalse("Unexpected shell error with zero exit is not success", bridge.clearCachedProcesses())
                } else {
                    assertTrue(failure?.stackTraceToString(), failure?.message?.startsWith("Разреши отладку на ТВ") == true)
                    assertFalse(bridge.isConnected)
                }
                daemon.get(6, TimeUnit.SECONDS)
            }
        } finally {
            consent.countDown()
            bridge.disconnect()
            workers.shutdownNow()
        }
    }

    private data class Frame(val command: Int, val arg0: Int, val payload: ByteArray)
    private fun Socket.receive(): Frame {
        val input = java.io.DataInputStream(getInputStream())
        val header = ByteBuffer.wrap(ByteArray(24).also(input::readFully)).order(LITTLE_ENDIAN)
        val command = header.int
        val arg0 = header.int
        header.int
        val size = header.int
        assertTrue(size in 0..4096)
        val checksum = header.int
        assertEquals(command.inv(), header.int)
        val payload = ByteArray(size).also(input::readFully)
        assertEquals(checksum, payload.sumOf { it.toInt() and 255 })
        return Frame(command, arg0, payload)
    }

    private fun Socket.send(command: Int, arg0: Int, arg1: Int, payload: ByteArray = byteArrayOf()) {
        getOutputStream().write(ByteBuffer.allocate(24 + payload.size).order(LITTLE_ENDIAN)
            .putInt(command).putInt(arg0).putInt(arg1).putInt(payload.size)
            .putInt(payload.sumOf { it.toInt() and 255 }).putInt(command.inv()).put(payload).array())
    }

    private companion object {
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val WRTE = 0x45545257
        const val CLSE = 0x45534c43
    }
}
