package dev.straza.approver.shared.net

import dev.straza.approver.shared.protocol.SpkiPin
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.cert.CertPathValidator
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * SPKI certificate pinning. Uses only `javax.net.ssl` and `java.security`
 * (no `android.*`), so the same code runs in host tests.
 *
 * Pinned (private CA or self-signed strazad): a chain is trusted only when
 * its leaf, or a certificate in it that the leaf validates up to, carries the
 * key the QR code pins. The system trust store is not consulted. Unpinned
 * (public certificate): ordinary system trust.
 *
 * Hostname verification stays enabled in both modes. The pin already proves
 * which key is on the other end, and the default verifier costs nothing.
 */
object SpkiPinning {

    /**
     * Thrown when the chain is well-formed but carries the wrong key. A
     * distinct type, so the client can tell this apart from every other TLS
     * failure by type and route the user to re-enrollment.
     */
    class PinMismatchException : CertificateException("server key does not match the pinned key")

    /** Builds a socket factory that enforces [pin], or system trust when [pin] is null. */
    fun socketFactory(pin: SpkiPin?): SSLSocketFactory {
        val trustManagers: Array<TrustManager> = if (pin == null) {
            systemTrustManagers()
        } else {
            arrayOf(PinnedTrustManager(setOf(pin)))
        }
        return SSLContext.getInstance("TLS")
            .apply { init(null, trustManagers, null) }
            .socketFactory
    }

    /** SHA-256 over the certificate's SubjectPublicKeyInfo, which is what the pin names. */
    fun spkiSha256(certificate: X509Certificate): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(certificate.publicKey.encoded)

    private fun systemTrustManagers(): Array<TrustManager> =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as java.security.KeyStore?) }
            .trustManagers

    /**
     * PinnedTrustManager trusts a chain whose leaf key matches one of [pins],
     * or whose leaf validates by PKIX up to a later certificate in the chain
     * whose key does, with that certificate as the only anchor. Pinning a
     * private CA lets an operator rotate leaf certificates without
     * re-enrolling every phone.
     */
    internal class PinnedTrustManager(private val pins: Set<SpkiPin>) : X509TrustManager {

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            if (chain.isNullOrEmpty()) throw CertificateException("empty certificate chain")

            // An expired leaf is rejected even when its key matches the pin.
            val leaf = chain.first()
            leaf.checkValidity()
            if (isPinned(leaf)) return

            for (i in 1 until chain.size) {
                if (isPinned(chain[i]) && chainsTo(chain.take(i), chain[i])) return
            }
            // A pin failure has no bypass. The message carries no key
            // material or host detail.
            throw PinMismatchException()
        }

        private fun isPinned(certificate: X509Certificate): Boolean {
            val hash = spkiSha256(certificate)
            return pins.any { it.matches(hash) }
        }

        private fun chainsTo(path: List<X509Certificate>, anchor: X509Certificate): Boolean = try {
            val parameters = PKIXParameters(setOf(TrustAnchor(anchor, null))).apply {
                // A private CA publishes no CRL or OCSP responder.
                isRevocationEnabled = false
            }
            CertPathValidator.getInstance("PKIX")
                .validate(CertificateFactory.getInstance("X.509").generateCertPath(path), parameters)
            true
        } catch (_: GeneralSecurityException) {
            false
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            // The app is never a TLS server.
            throw CertificateException("client authentication is not supported")
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
