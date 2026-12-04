package dev.straza.approver.shared.net

import dev.straza.approver.shared.protocol.SpkiPin
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.security.DevicePublicKey
import dev.straza.approver.shared.security.KeySecurityLevel
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

/**
 * Every request body this app sends is single-use: an enroll code, a signed
 * decision, a refresh challenge. When the answer is lost after the server has
 * read the request, the client must report the server unreachable and must
 * not send the body a second time.
 */
class LostAnswerTest {

    @Test
    fun `a request whose answer is lost is sent once and reported unreachable`() = runTest {
        AnswerlessServer().use { server ->
            val client = StrazaClient(listOf(server.url), server.pin, AppBuild("0.0.0-test", 1), timeoutMillis = 5_000)
            val key = DevicePublicKey(ByteArray(91), KeySecurityLevel.SOFTWARE)
            val sign: suspend (ByteArray) -> ByteArray = { ByteArray(64) }
            val now = System.currentTimeMillis() / 1000
            val calls: List<Pair<String, suspend () -> ApiResult<*>>> = listOf(
                "enroll" to { client.enroll("code", "d", key) },
                "decide" to { client.decide("token", "req", Verdict.APPROVE, "challenge", now, sign = sign) },
                "renewal" to { client.renewToken("device", sign) },
                "push route" to { client.registerPush("token", PushKind.FCM, "fcm-token") },
                "push removal" to { client.unregisterPush("token", PushKind.FCM, "fcm-token") },
            )
            for ((name, call) in calls) {
                val before = server.requests.get()
                val result = call()
                assertIs<ApiResult.Unreachable>(result, "$name: a lost answer must read as unreachable, got $result")
                assertEquals(1, server.requests.get() - before, "$name: the body must be sent exactly once")
            }
        }
    }
}

/** A TLS server that reads each request in full, counts it, and closes the connection without answering. */
private class AnswerlessServer : AutoCloseable {

    val requests = AtomicInteger()
    val pin: SpkiPin
    private val socket: SSLServerSocket

    init {
        val password = UUID.randomUUID().toString().toCharArray()
        val store = selfSigned(password)
        val cert = store.getCertificate("server")
        pin = SpkiPin.parse(
            "sha256/" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)),
        )!!
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, password) }
        val context = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
        socket = context.serverSocketFactory.createServerSocket(0, 50, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        thread(isDaemon = true, name = "answerless-server") {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { connection ->
                        connection.soTimeout = 5_000
                        if (readRequest(connection.getInputStream())) requests.incrementAndGet()
                    }
                } catch (_: IOException) {
                    // A failed handshake or a closed listener: nothing was received.
                }
            }
        }
    }

    val url: String get() = "https://127.0.0.1:${socket.localPort}"

    override fun close() = socket.close()

    /** Reads one request head and its Content-Length body. False when the peer sent nothing. */
    private fun readRequest(input: InputStream): Boolean {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val b = input.read()
            if (b < 0) return false
            head.append(b.toChar())
        }
        val length = head.lines()
            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()?.toInt() ?: 0
        input.readNBytes(length)
        return true
    }

    private fun selfSigned(password: CharArray): KeyStore {
        val dir = Files.createTempDirectory("answerless-server").toFile()
        try {
            val file = File(dir, "server.p12")
            val process = ProcessBuilder(
                File(System.getProperty("java.home"), "bin/keytool").absolutePath, "-genkeypair",
                "-alias", "server", "-dname", "CN=localhost",
                "-keyalg", "EC", "-groupname", "secp256r1", "-sigalg", "SHA256withECDSA",
                "-ext", "SAN=dns:localhost,ip:127.0.0.1", "-validity", "1",
                "-keystore", file.absolutePath, "-storetype", "PKCS12",
                "-storepass", String(password), "-keypass", String(password),
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            check(process.waitFor() == 0) { "keytool failed:\n$output" }
            return KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, password) } }
        } finally {
            dir.deleteRecursively()
        }
    }
}
