package com.osstudio.tahir.engine

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin Zero-Dependency Permanent PKCS12 Release Keystore Generator.
 * Produces a 100% standard RSA-2048 X.509 v3 self-signed Keystore compatible with apksigner & Play Store.
 */
object OsKeystoreGenerator {

    fun generatePermanentKeystoreBase64(
        alias: String = "os_key",
        password: String = "osstudio1234",
        commonName: String = "OsStudio",
        orgName: String = "DeveloperTahir"
    ): Result<Pair<String, ByteArray>> = runCatching {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()

        val certBytes = buildSelfSignedX509Der(pair.public.encoded, pair.private, commonName, orgName)
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certBytes))

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(alias, pair.private, password.toCharArray(), arrayOf(cert))

        val baos = ByteArrayOutputStream()
        ks.store(baos, password.toCharArray())
        val rawBytes = baos.toByteArray()
        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        Pair(b64, rawBytes)
    }

    private fun buildSelfSignedX509Der(
        spkiBytes: ByteArray,
        privateKey: java.security.PrivateKey,
        cn: String,
        org: String
    ): ByteArray {
        val sha256WithRsaOid = derSeq(derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)), derNull())
        val serial = derInteger(BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE))
        val name = derSeq(
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 3)), derUtf8(cn))),
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 10)), derUtf8(org)))
        )

        val now = Date()
        val future = Date(now.time + 25L * 365L * 24L * 3600L * 1000L)
        val validity = derSeq(derGeneralizedTime(now), derGeneralizedTime(future))

        // Version [0] EXPLICIT INTEGER 2 (v3)
        val version = derExplicit(0, derInteger(BigInteger.valueOf(2)))
        val tbsCert = derSeq(version, serial, sha256WithRsaOid, name, validity, name, spkiBytes)

        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(privateKey)
        sig.update(tbsCert)
        val sigBytes = sig.sign()

        return derSeq(tbsCert, sha256WithRsaOid, derBitString(sigBytes))
    }

    private fun derLength(len: Int): ByteArray {
        if (len < 128) return byteArrayOf(len.toByte())
        val out = ByteArrayOutputStream()
        var n = len
        val bytes = mutableListOf<Byte>()
        while (n > 0) {
            bytes.add(0, (n and 0xFF).toByte())
            n = n ushr 8
        }
        out.write((0x80 or bytes.size))
        bytes.forEach { out.write(it.toInt()) }
        return out.toByteArray()
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        out.write(derLength(content.size))
        out.write(content)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        items.forEach { out.write(it) }
        return derTag(0x30, out.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        items.forEach { out.write(it) }
        return derTag(0x31, out.toByteArray())
    }

    private fun derExplicit(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derInteger(v: BigInteger): ByteArray = derTag(0x02, v.toByteArray())
    private fun derUtf8(s: String): ByteArray = derTag(0x0C, s.toByteArray(Charsets.UTF_8))

    private fun derBitString(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0)
        out.write(bytes)
        return derTag(0x03, out.toByteArray())
    }

    private fun derGeneralizedTime(date: Date): ByteArray {
        val sdf = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return derTag(0x18, sdf.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = mutableListOf<Int>()
            stack.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                stack.add(0, (v and 0x7F) or 0x80)
                v = v ushr 7
            }
            stack.forEach { out.write(it) }
        }
        return derTag(0x06, out.toByteArray())
    }
}
