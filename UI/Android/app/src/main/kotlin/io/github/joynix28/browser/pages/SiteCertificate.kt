// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** What a site shows to prove that it is the one that its address names, and how the connection to it is encrypted. */
class SiteCertificate(val certificates: List<Certificate>, val protocol: String, val cipher: String) {
    /** One certificate. The first is that of the site, and each of the others vouches for the one before it. */
    class Certificate(
        val name: String,
        val organization: String?,
        val issuer: String,
        val issuerOrganization: String?,
        val issuerCountry: String?,
        val names: List<String>,
        val validFrom: Instant,
        val validUntil: Instant,
        val serialNumber: String,
        val key: String,
        val signature: String,
        val sha256: String,
        val sha1: String,
    )

    companion object {
        private const val TIMEOUT_IN_MILLISECONDS = 10_000

        /**
         * Connects to a site, and returns what it shows. The system checks the certificate, as the engine did for the page.
         *
         * NB: This is a connection of its own. A site can have several certificates, and show another one here.
         */
        suspend fun fetch(host: String, port: Int, dispatcher: CoroutineDispatcher = Dispatchers.IO): Result<SiteCertificate> =
            withContext(dispatcher) {
                try {
                    Socket().use { connection ->
                        connection.connect(InetSocketAddress(host, port), TIMEOUT_IN_MILLISECONDS)
                        connection.soTimeout = TIMEOUT_IN_MILLISECONDS
                        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                        (factory.createSocket(connection, host, port, true) as SSLSocket).use(::read)
                    }
                } catch (error: IOException) {
                    Result.failure(error)
                }
            }

        private fun read(socket: SSLSocket): Result<SiteCertificate> {
            socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            socket.startHandshake()
            val session = socket.session
            val certificates = session.peerCertificates.filterIsInstance<X509Certificate>().map(::describe)
            return Result.success(SiteCertificate(certificates, session.protocol, session.cipherSuite))
        }

        fun describe(certificate: X509Certificate): Certificate {
            val subject = partsOf(certificate.subjectX500Principal.name)
            val issuer = partsOf(certificate.issuerX500Principal.name)
            val names = certificate.subjectAlternativeNames.orEmpty().mapNotNull { it.getOrNull(1) as? String }
            return Certificate(
                name = subject["CN"] ?: names.firstOrNull() ?: subject["OU"] ?: subject["O"].orEmpty(),
                organization = subject["O"],
                issuer = issuer["CN"] ?: issuer["OU"] ?: issuer["O"].orEmpty(),
                issuerOrganization = issuer["O"],
                issuerCountry = issuer["C"],
                names = names,
                validFrom = certificate.notBefore.toInstant(),
                validUntil = certificate.notAfter.toInstant(),
                serialNumber = certificate.serialNumber.toByteArray().toHex(),
                key = describe(certificate.publicKey),
                signature = certificate.sigAlgName,
                sha256 = MessageDigest.getInstance("SHA-256").digest(certificate.encoded).toHex(),
                sha1 = MessageDigest.getInstance("SHA-1").digest(certificate.encoded).toHex(),
            )
        }

        private fun describe(key: PublicKey): String = when (key) {
            is RSAPublicKey -> "RSA ${key.modulus.bitLength()}"
            is ECPublicKey -> "ECDSA P-${key.params.order.bitLength()}"
            else -> key.algorithm
        }

        /** The parts of a name such as `CN=example.com,O=Example\, Inc.`, by their keys, as RFC 2253 writes them. */
        internal fun partsOf(name: String): Map<String, String> {
            val parts = mutableListOf(StringBuilder())
            var isEscaped = false
            var isQuoted = false
            for (character in name) {
                when {
                    isEscaped -> {
                        parts.last().append(character)
                        isEscaped = false
                    }
                    character == '\\' -> isEscaped = true
                    character == '"' -> isQuoted = !isQuoted
                    (character == ',' || character == '+') && !isQuoted -> parts += StringBuilder()
                    else -> parts.last().append(character)
                }
            }
            return parts.map(StringBuilder::toString).filter { '=' in it }
                .associate { it.substringBefore('=').trim().uppercase() to it.substringAfter('=').trim() }
        }

        private fun ByteArray.toHex(): String = joinToString(":") { "%02X".format(it) }
    }
}
