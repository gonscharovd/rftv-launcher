@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package com.rftv.launcher

import com.flyfishxu.kadb.cert.AndroidPubkey
import com.flyfishxu.kadb.cert.CertUtils
import com.flyfishxu.kadb.core.AdbConnection
import com.flyfishxu.kadb.core.AdbMessage
import com.flyfishxu.kadb.core.AdbProtocol
import com.flyfishxu.kadb.core.AdbReader
import com.flyfishxu.kadb.core.AdbWriter
import com.flyfishxu.kadb.shell.AdbShellStream
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.interfaces.RSAPublicKey
import okio.ByteString.Companion.toByteString
import okio.sink
import okio.source

/** Legacy negotiation with the pinned Kadb 1.2.1 codecs, identity and shell streams. */
internal class LegacyAdbTransport private constructor(
    private val socket: Socket,
    private val connection: AdbConnection
) : AutoCloseable {
    data class Result(val exitCode: Int, val output: String?)

    fun shell(command: String): Result = AdbShellStream(connection.open("shell,v2,raw:$command")).use {
        val reply = it.readAll()
        Result(reply.exitCode, reply.allOutput)
    }

    override fun close() {
        socket.close()
        connection.close()
    }

    companion object {
        /** Takes ownership of an already-connected socket on the local device. */
        @JvmStatic
        fun authorize(socket: Socket, responseMs: Int, consentMs: Int): LegacyAdbTransport {
            var handedOff = false
            try {
                val identity = CertUtils.loadKeyPair()
                    ?: throw LocalAdbShellBridge.ConnectionFailure("Не удалось прочитать ключ ADB")
                socket.soTimeout = responseMs
                val reader = AdbReader(socket.source())
                val writer = AdbWriter(socket.sink())
                writer.writeConnect()
                var response: AdbMessage = receive(reader, "ТВ не ответил на подключение ADB")
                if (response.command == AdbProtocol.CMD_AUTH) {
                    requireToken(response)
                    writer.writeAuth(AdbProtocol.AUTH_TYPE_SIGNATURE, identity.signPayload(response))
                    response = receive(reader, "ТВ не ответил на проверку ключа ADB")
                    if (response.command == AdbProtocol.CMD_AUTH) {
                        requireToken(response)
                        // Android 9 adbd expects this string to end in NUL. Kadb 1.2.1 omits it.
                        val key = AndroidPubkey.encode(identity.publicKey as RSAPublicKey)
                        val payload = "${key.toByteString().base64()} RFTV@AndroidTV\u0000"
                        writer.writeAuth(AdbProtocol.AUTH_TYPE_RSA_PUBLIC, payload.toByteArray(Charsets.US_ASCII))
                        socket.soTimeout = consentMs
                        response = receive(reader, "Разреши отладку на ТВ. Если запроса нет, проверь настройки отладки")
                    }
                }
                if (response.command != AdbProtocol.CMD_CNXN || response.arg1 <= 0)
                    throw LocalAdbShellBridge.ConnectionFailure("ТВ не подтвердил авторизацию ADB")
                val features = response.payload.toString(Charsets.UTF_8).trimEnd('\u0000')
                    .substringAfter("::", "").split(';').firstOrNull { it.startsWith("features=") }
                    ?.substringAfter('=')?.split(',')?.toSet().orEmpty()
                if ("shell_v2" !in features)
                    throw LocalAdbShellBridge.ConnectionFailure("Прошивка не поддерживает проверяемые команды ADB")
                socket.soTimeout = responseMs
                val transport = LegacyAdbTransport(socket, AdbConnection(
                    reader, writer, socket, features, response.arg0, response.arg1.coerceAtMost(4096)))
                handedOff = true
                return transport
            } finally {
                if (!handedOff) socket.close()
            }
        }

        private fun requireToken(message: AdbMessage) {
            if (message.arg0 != AdbProtocol.AUTH_TYPE_TOKEN || message.payloadLength != 20)
                throw IOException("Unexpected ADB authorization frame")
        }

        private fun receive(reader: AdbReader, timeout: String): AdbMessage {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            return try {
                reader.readMessage()
            } catch (_: SocketTimeoutException) {
                throw LocalAdbShellBridge.ConnectionFailure(timeout)
            }
        }
    }
}
