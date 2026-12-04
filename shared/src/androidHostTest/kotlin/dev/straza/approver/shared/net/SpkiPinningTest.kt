package dev.straza.approver.shared.net

import dev.straza.approver.shared.protocol.SpkiPin
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.security.cert.CertificateExpiredException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SpkiPinningTest {

    @Test
    fun `a self-signed leaf sent beside the pinned server certificate is refused`() {
        assertRefused(pins(Pki.server), Pki.attacker, Pki.server)
    }

    @Test
    fun `a leaf the pinned CA did not issue is refused`() {
        assertRefused(pins(Pki.ca), Pki.attacker, Pki.ca)
    }

    @Test
    fun `a leaf issued by another CA under the pinned CA name is refused`() {
        assertRefused(pins(Pki.ca), Pki.impostorLeaf, Pki.ca)
    }

    @Test
    fun `a leaf signed by a non-CA certificate of the pinned CA is refused`() {
        assertRefused(pins(Pki.ca), Pki.mintedLeaf, Pki.leaf1, Pki.ca)
    }

    @Test
    fun `leaves issued by a pinned private CA are accepted across rotation`() {
        trust(pins(Pki.ca), Pki.leaf1, Pki.ca)
        trust(pins(Pki.ca), Pki.leaf2, Pki.ca)
    }

    @Test
    fun `a pinned CA is accepted through an intermediate`() {
        trust(pins(Pki.ca), Pki.intermediateLeaf, Pki.intermediate, Pki.ca)
    }

    @Test
    fun `a pinned leaf issued by a CA is accepted`() {
        trust(pins(Pki.leaf1), Pki.leaf1, Pki.ca)
    }

    @Test
    fun `a pinned self-signed leaf alone is accepted`() {
        trust(pins(Pki.server), Pki.server)
    }

    @Test
    fun `a set of pins accepts a chain for either pin and refuses any other`() {
        val pins = pins(Pki.server, Pki.ca)
        trust(pins, Pki.server)
        trust(pins, Pki.leaf1, Pki.ca)
        assertRefused(pins, Pki.attacker)
    }

    @Test
    fun `a chain without the pinned key is refused`() {
        assertRefused(pins(Pki.server), Pki.leaf1, Pki.ca)
    }

    @Test
    fun `an expired leaf under a pinned CA is refused as expired`() {
        assertFailsWith<CertificateExpiredException> { trust(pins(Pki.ca), Pki.expiredLeaf, Pki.ca) }
    }

    private fun pins(vararg certificates: X509Certificate): Set<SpkiPin> = certificates.map {
        SpkiPin.parse("sha256/" + Base64.getEncoder().encodeToString(SpkiPinning.spkiSha256(it)))!!
    }.toSet()

    private fun trust(pins: Set<SpkiPin>, vararg chain: X509Certificate) =
        SpkiPinning.PinnedTrustManager(pins).checkServerTrusted(arrayOf(*chain), "ECDHE_ECDSA")

    private fun assertRefused(pins: Set<SpkiPin>, vararg chain: X509Certificate) {
        assertFailsWith<SpkiPinning.PinMismatchException> { trust(pins, *chain) }
    }
}

/** Test certificates, made with the JDK's `keytool` because the JDK exports no API to build one. */
private object Pki {
    private val store: KeyStore = generate()

    val server = certificate("server")
    val attacker = certificate("attacker")
    val ca = certificate("ca")
    val leaf1 = certificate("leaf1")
    val leaf2 = certificate("leaf2")
    val expiredLeaf = certificate("expired-leaf")
    val mintedLeaf = certificate("minted-leaf")
    val intermediate = certificate("intermediate")
    val intermediateLeaf = certificate("intermediate-leaf")
    val impostorLeaf = certificate("impostor-leaf")

    private fun certificate(alias: String) = store.getCertificate(alias) as X509Certificate

    private fun generate(): KeyStore {
        val dir = Files.createTempDirectory("spki-pinning-test").toFile()
        try {
            val file = File(dir, "pki.p12")
            val password = UUID.randomUUID().toString()
            fun genkeypair(alias: String, dname: String, vararg options: String, validityDays: Int = 30) {
                val cmd = listOf(
                    File(System.getProperty("java.home"), "bin/keytool").absolutePath, "-genkeypair",
                    "-alias", alias,
                    "-dname", dname,
                    "-keyalg", "EC",
                    "-groupname", "secp256r1",
                    "-sigalg", "SHA256withECDSA",
                    "-validity", validityDays.toString(),
                    "-keystore", file.absolutePath,
                    "-storetype", "PKCS12",
                    "-storepass", password,
                    "-keypass", password,
                ) + options
                val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().readText()
                check(process.waitFor() == 0) { "keytool failed for $alias:\n$output" }
            }

            genkeypair("server", "CN=localhost")
            genkeypair("attacker", "CN=localhost")
            genkeypair("ca", "CN=Test CA", "-ext", "bc:c=ca:true")
            genkeypair("leaf1", "CN=localhost", "-signer", "ca")
            genkeypair("leaf2", "CN=localhost", "-signer", "ca")
            genkeypair("expired-leaf", "CN=localhost", "-signer", "ca", "-startdate", "-10d", validityDays = 1)
            genkeypair("minted-leaf", "CN=localhost", "-signer", "leaf1")
            genkeypair("intermediate", "CN=Test Intermediate", "-ext", "bc:c=ca:true", "-signer", "ca")
            genkeypair("intermediate-leaf", "CN=localhost", "-signer", "intermediate")
            genkeypair("impostor-ca", "CN=Test CA", "-ext", "bc:c=ca:true")
            genkeypair("impostor-leaf", "CN=localhost", "-signer", "impostor-ca")

            return KeyStore.getInstance("PKCS12").apply {
                file.inputStream().use { load(it, password.toCharArray()) }
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
