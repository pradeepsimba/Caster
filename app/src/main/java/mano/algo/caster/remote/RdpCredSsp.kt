package mano.algo.caster.remote

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin CredSSP (MS-CSSP) + NTLMv2 (MS-NLMP) implementation for RDP Network Level Authentication (NLA).
 * Enables connecting to modern Windows 10/11 and xrdp hosts without disabling NLA.
 */
internal object RdpCredSsp {
    private const val NTLMSSP_SIG = "NTLMSSP\u0000"

    // NTLM Negotiate flags
    private const val NTLMSSP_NEGOTIATE_UNICODE = 0x00000001
    private const val NTLMSSP_REQUEST_TARGET = 0x00000004
    private const val NTLMSSP_NEGOTIATE_SIGN = 0x00000010
    private const val NTLMSSP_NEGOTIATE_SEAL = 0x00000020
    private const val NTLMSSP_NEGOTIATE_ALWAYS_SIGN = 0x00008000
    private const val NTLMSSP_NEGOTIATE_EXTENDED_SESSIONSECURITY = 0x00080000
    private const val NTLMSSP_NEGOTIATE_TARGET_INFO = 0x00800000
    private const val NTLMSSP_NEGOTIATE_VERSION = 0x02000000
    private const val NTLMSSP_NEGOTIATE_128 = 0x20000000
    private const val NTLMSSP_NEGOTIATE_KEY_EXCH = 0x40000000

    private val NEGOTIATE_FLAGS =
        NTLMSSP_NEGOTIATE_UNICODE or
            NTLMSSP_REQUEST_TARGET or
            NTLMSSP_NEGOTIATE_SIGN or
            NTLMSSP_NEGOTIATE_SEAL or
            NTLMSSP_NEGOTIATE_ALWAYS_SIGN or
            NTLMSSP_NEGOTIATE_EXTENDED_SESSIONSECURITY or
            NTLMSSP_NEGOTIATE_TARGET_INFO or
            NTLMSSP_NEGOTIATE_VERSION or
            NTLMSSP_NEGOTIATE_128 or
            NTLMSSP_NEGOTIATE_KEY_EXCH

    fun authenticate(
        input: InputStream,
        output: OutputStream,
        serverCert: X509Certificate,
        domain: String,
        username: String,
        password: String,
        trace: (String) -> Unit = {},
    ) {
        val pubKeyBytes = extractSubjectPublicKey(serverCert.encoded)
        val clientNonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
        trace("step1: pubKeyBytes=${pubKeyBytes.size}")

        // 1. Send TSRequest(version=6, negoTokens=[NTLMSSP_NEGOTIATE])
        val negMsg = buildNtlmNegotiate()
        writeTsRequest(output, version = 6, negoToken = negMsg)

        // 2. Read TSRequest with NTLMSSP_CHALLENGE
        trace("step2: reading challenge")
        val challengeTs = readTsRequest(input)
        val challengeToken = challengeTs.negoToken ?: error("CredSSP: missing NTLM challenge")
        trace("step2: got challenge=${challengeToken.size}")

        // 3. Build NTLMv2 AUTHENTICATE + CredSSP v6 SHA-256 pubKeyAuth binding hash
        val (authMsg, cipher) = buildNtlmAuthenticate(
            negotiate = negMsg,
            challenge = challengeToken,
            domain = domain,
            username = username,
            password = password,
        )
        val bindingHash = MessageDigest.getInstance("SHA-256").run {
            update("CredSSP Client-To-Server Binding Hash\u0000".toByteArray(Charsets.US_ASCII))
            update(clientNonce)
            update(pubKeyBytes)
            digest()
        }
        val sealedPubKey = cipher.seal(bindingHash)
        trace("step3: sending auth=${authMsg.size}, pubKeyAuth=${sealedPubKey.size}")
        writeTsRequest(output, version = 6, negoToken = authMsg, pubKeyAuth = sealedPubKey, clientNonce = clientNonce)

        // 4. Read server pubKeyAuth verification
        trace("step4: reading pubKeyAuth rsp")
        val pubKeyRsp = readTsRequest(input)
        trace("step4: errorCode=${pubKeyRsp.errorCode}")
        if (pubKeyRsp.errorCode != null && pubKeyRsp.errorCode != 0) {
            val hex = pubKeyRsp.errorCode.toUInt().toString(16).padStart(8, '0')
            error("CredSSP authentication failed (0x$hex)")
        }

        // 5. Send encrypted TSCredentials (authInfo)
        val credsDer = encodeTsCredentials(domain, username, password)
        val sealedCreds = cipher.seal(credsDer)
        trace("step5: sending authInfo=${sealedCreds.size}")
        writeTsRequest(output, version = 6, authInfo = sealedCreds)
        trace("step5: done")
    }

    internal fun buildNtlmNegotiate(): ByteArray {
        val out = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        out.put(NTLMSSP_SIG.toByteArray(Charsets.US_ASCII))
        out.putInt(1) // NtLmNegotiate
        out.putInt(NEGOTIATE_FLAGS)
        out.putShort(0); out.putShort(0); out.putInt(0) // DomainNameFields
        out.putShort(0); out.putShort(0); out.putInt(0) // WorkstationFields
        out.put(byteArrayOf(6, 1, 0, 0, 0, 0, 0, 15)) // Version (Win 7 / NTLMSSP_REVISION_W2K3)
        return out.array()
    }

    internal fun buildNtlmAuthenticate(
        challenge: ByteArray,
        domain: String,
        username: String,
        password: String,
        negotiate: ByteArray? = null,
    ): Pair<ByteArray, NtlmCipher> {
        val buf = ByteBuffer.wrap(challenge).order(ByteOrder.LITTLE_ENDIAN)
        if (challenge.size < 32) error("Invalid NTLM challenge")
        buf.position(12)
        buf.short // targetNameLen
        buf.short
        buf.int // targetNameOff
        val serverFlags = buf.int
        val serverChallenge = ByteArray(8).also { buf.get(it) }
        buf.long // Reserved
        var targetInfo = ByteArray(0)
        if (challenge.size >= 48 && (serverFlags and NTLMSSP_NEGOTIATE_TARGET_INFO) != 0) {
            val tiLen = buf.short.toInt() and 0xFFFF
            buf.short
            val tiOff = buf.int
            if (tiOff + tiLen <= challenge.size) {
                targetInfo = challenge.copyOfRange(tiOff, tiOff + tiLen)
            }
        }
        val effectiveDomain = domain

        // NTLMv2 key derivation
        val ntHash = md4(password.toByteArray(Charsets.UTF_16LE))
        val userUpperDom = (username.uppercase() + effectiveDomain).toByteArray(Charsets.UTF_16LE)
        val responseKeyNT = hmacMd5(ntHash, userUpperDom)

        val clientChallenge = ByteArray(8).also { SecureRandom().nextBytes(it) }
        val serverTimestamp = extractTimestampFromTargetInfo(targetInfo)
        val computeMic = negotiate != null && serverTimestamp != null
        val effectiveTargetInfo = if (computeMic) withMicAvFlag(targetInfo) else targetInfo
        val timestamp = serverTimestamp ?: ((System.currentTimeMillis() + 11644473600000L) * 10000L)

        // Temp = RespType(1) + HiRespType(1) + Z(6) + TimeStamp(8) + ClientChallenge(8) + Z(4) + TargetInfo + Z(4)
        val temp = ByteBuffer.allocate(28 + effectiveTargetInfo.size + 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(1); put(1)
            put(ByteArray(6))
            putLong(timestamp)
            put(clientChallenge)
            putInt(0)
            put(effectiveTargetInfo)
            putInt(0)
        }.array()

        val ntProofStr = hmacMd5(responseKeyNT, serverChallenge + temp)
        val ntChallengeResponse = ntProofStr + temp
        val lmChallengeResponse = ByteArray(24) // Empty LMv2 when NTLMv2 is used with TargetInfo
        val sessionBaseKey = hmacMd5(responseKeyNT, ntProofStr)

        val randomSessionKey = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val exportedSessionKey: ByteArray
        val encryptedRandomSessionKey: ByteArray
        if ((serverFlags and NTLMSSP_NEGOTIATE_KEY_EXCH) != 0) {
            exportedSessionKey = randomSessionKey
            encryptedRandomSessionKey = Rc4(sessionBaseKey).process(randomSessionKey)
        } else {
            exportedSessionKey = sessionBaseKey
            encryptedRandomSessionKey = ByteArray(0)
        }

        val domBytes = effectiveDomain.toByteArray(Charsets.UTF_16LE)
        val userBytes = username.toByteArray(Charsets.UTF_16LE)
        val wsBytes = "CASTER".toByteArray(Charsets.UTF_16LE)

        val headerSize = 88
        var offset = headerSize
        val lmOff = offset; offset += lmChallengeResponse.size
        val ntOff = offset; offset += ntChallengeResponse.size
        val domOff = offset; offset += domBytes.size
        val userOff = offset; offset += userBytes.size
        val wsOff = offset; offset += wsBytes.size
        val keyOff = offset; offset += encryptedRandomSessionKey.size

        val msg = ByteBuffer.allocate(offset).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(NTLMSSP_SIG.toByteArray(Charsets.US_ASCII))
            putInt(3) // NtLmAuthenticate
            putSecBuf(lmChallengeResponse.size, lmOff)
            putSecBuf(ntChallengeResponse.size, ntOff)
            putSecBuf(domBytes.size, domOff)
            putSecBuf(userBytes.size, userOff)
            putSecBuf(wsBytes.size, wsOff)
            putSecBuf(encryptedRandomSessionKey.size, keyOff)
            putInt(NEGOTIATE_FLAGS and serverFlags or NTLMSSP_NEGOTIATE_UNICODE)
            put(byteArrayOf(6, 1, 0, 0, 0, 0, 0, 15))
            put(ByteArray(16)) // MIC placeholder (zeros when not computed)
            put(lmChallengeResponse)
            put(ntChallengeResponse)
            put(domBytes)
            put(userBytes)
            put(wsBytes)
            put(encryptedRandomSessionKey)
        }.array()

        if (computeMic) {
            val mic = hmacMd5(exportedSessionKey, negotiate + challenge + msg)
            System.arraycopy(mic, 0, msg, 72, 16)
        }

        return msg to NtlmCipher(exportedSessionKey)
    }

    /** Sets MsvAvFlags bit 0x02 (MIC present) in TargetInfo per MS-NLMP 3.1.5.1.2. */
    private fun withMicAvFlag(targetInfo: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        var sawFlags = false
        while (i + 4 <= targetInfo.size) {
            val avId = ((targetInfo[i + 1].toInt() and 0xFF) shl 8) or (targetInfo[i].toInt() and 0xFF)
            val avLen = ((targetInfo[i + 3].toInt() and 0xFF) shl 8) or (targetInfo[i + 2].toInt() and 0xFF)
            if (avId == 0) {
                if (!sawFlags) {
                    out.write(byteArrayOf(6, 0, 4, 0, 2, 0, 0, 0))
                }
                out.write(byteArrayOf(0, 0, 0, 0))
                return out.toByteArray()
            }
            if (i + 4 + avLen > targetInfo.size) break
            out.write(targetInfo, i, 4)
            if (avId == 6 && avLen == 4) {
                sawFlags = true
                val cur = ByteBuffer.wrap(targetInfo, i + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val updated = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(cur or 0x00000002).array()
                out.write(updated)
            } else {
                out.write(targetInfo, i + 4, avLen)
            }
            i += 4 + avLen
        }
        if (!sawFlags) {
            out.write(byteArrayOf(6, 0, 4, 0, 2, 0, 0, 0))
        }
        out.write(byteArrayOf(0, 0, 0, 0))
        return out.toByteArray()
    }

    private fun extractTimestampFromTargetInfo(targetInfo: ByteArray): Long? {
        var i = 0
        while (i + 4 <= targetInfo.size) {
            val avId = ((targetInfo[i + 1].toInt() and 0xFF) shl 8) or (targetInfo[i].toInt() and 0xFF)
            val avLen = ((targetInfo[i + 3].toInt() and 0xFF) shl 8) or (targetInfo[i + 2].toInt() and 0xFF)
            i += 4
            if (avId == 0) break
            if (avId == 7 && avLen == 8 && i + 8 <= targetInfo.size) {
                return ByteBuffer.wrap(targetInfo, i, 8).order(ByteOrder.LITTLE_ENDIAN).long
            }
            i += avLen
        }
        return null
    }

    private fun ByteBuffer.putSecBuf(len: Int, offset: Int) {
        putShort(len.toShort())
        putShort(len.toShort())
        putInt(offset)
    }

    internal class NtlmCipher(exportedSessionKey: ByteArray) {
        private val clientSignKey = md5(exportedSessionKey + "session key to client-to-server signing key magic constant\u0000".toByteArray(Charsets.US_ASCII))
        private val clientSealKey = md5(exportedSessionKey + "session key to client-to-server sealing key magic constant\u0000".toByteArray(Charsets.US_ASCII))
        private val rc4 = Rc4(clientSealKey)
        private var seqNum = 0

        fun seal(plaintext: ByteArray): ByteArray {
            val seqBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(seqNum).array()
            val mac = hmacMd5(clientSignKey, seqBytes + plaintext).copyOf(8)
            // MS-NLMP 3.4.4.2: RC4 encrypts plaintext FIRST, then the 8-byte MAC checksum.
            val encData = rc4.process(plaintext)
            val encMac = rc4.process(mac)
            seqNum++
            return ByteBuffer.allocate(16 + encData.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(1) // Version
                put(encMac)
                putInt(seqNum - 1)
                put(encData)
            }.array()
        }
    }

    internal class Rc4(key: ByteArray) {
        private val s = IntArray(256) { it }
        private var i = 0
        private var j = 0

        init {
            var k = 0
            for (idx in 0 until 256) {
                k = (k + s[idx] + (key[idx % key.size].toInt() and 0xFF)) and 0xFF
                val tmp = s[idx]
                s[idx] = s[k]
                s[k] = tmp
            }
        }

        fun process(input: ByteArray): ByteArray {
            val out = ByteArray(input.size)
            for (idx in input.indices) {
                i = (i + 1) and 0xFF
                j = (j + s[i]) and 0xFF
                val tmp = s[i]
                s[i] = s[j]
                s[j] = tmp
                val k = s[(s[i] + s[j]) and 0xFF]
                out[idx] = (input[idx].toInt() xor k).toByte()
            }
            return out
        }
    }

    private data class TsResponse(
        val negoToken: ByteArray? = null,
        val pubKeyAuth: ByteArray? = null,
        val errorCode: Int? = null,
    )

    private fun writeTsRequest(
        output: OutputStream,
        version: Int,
        negoToken: ByteArray? = null,
        authInfo: ByteArray? = null,
        pubKeyAuth: ByteArray? = null,
        clientNonce: ByteArray? = null,
    ) {
        val fields = ByteArrayOutputStream()
        fields.write(derContext(0, derInteger(version)))
        if (negoToken != null) {
            val negoDataItem = derSequence(derContext(0, derOctetString(negoToken)))
            fields.write(derContext(1, derSequence(negoDataItem)))
        }
        if (authInfo != null) {
            fields.write(derContext(2, derOctetString(authInfo)))
        }
        if (pubKeyAuth != null) {
            fields.write(derContext(3, derOctetString(pubKeyAuth)))
        }
        if (clientNonce != null) {
            fields.write(derContext(5, derOctetString(clientNonce)))
        }
        output.write(derSequence(fields.toByteArray()))
        output.flush()
    }

    private fun readTsRequest(input: InputStream): TsResponse {
        val tag = input.read()
        if (tag < 0) throw EOFException("CredSSP stream closed")
        if (tag != 0x30) error("Expected DER SEQUENCE for TSRequest, got 0x${tag.toString(16)}")
        val len = readDerLength(input)
        val body = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = input.read(body, off, len - off)
            if (n < 0) throw EOFException("Unexpected EOF in TSRequest")
            off += n
        }

        var negoToken: ByteArray? = null
        var pubKeyAuth: ByteArray? = null
        var errorCode: Int? = null

        var p = 0
        while (p < body.size) {
            val fTag = body[p++].toInt() and 0xFF
            val (fLen, nextP) = readDerLengthFromArray(body, p)
            p = nextP
            val fVal = body.copyOfRange(p, p + fLen)
            p += fLen

            when (fTag) {
                0xA1 -> negoToken = extractFirstNegoToken(fVal)
                0xA3 -> pubKeyAuth = unwrapOctetString(fVal)
                0xA4 -> errorCode = unwrapInteger(fVal)
            }
        }
        return TsResponse(negoToken, pubKeyAuth, errorCode)
    }

    private fun extractFirstNegoToken(negoDataDer: ByteArray): ByteArray? {
        // SEQUENCE OF SEQUENCE { [0] OCTET STRING }
        var p = 0
        if (p >= negoDataDer.size || negoDataDer[p++] != 0x30.toByte()) return null
        val (_, p1) = readDerLengthFromArray(negoDataDer, p); p = p1
        if (p >= negoDataDer.size || negoDataDer[p++] != 0x30.toByte()) return null
        val (_, p2) = readDerLengthFromArray(negoDataDer, p); p = p2
        if (p >= negoDataDer.size || (negoDataDer[p++].toInt() and 0xFF) != 0xA0) return null
        val (len3, p3) = readDerLengthFromArray(negoDataDer, p)
        return unwrapOctetString(negoDataDer.copyOfRange(p3, p3 + len3))
    }

    private fun unwrapOctetString(der: ByteArray): ByteArray {
        if (der.isEmpty() || der[0] != 0x04.toByte()) return der
        val (len, start) = readDerLengthFromArray(der, 1)
        return der.copyOfRange(start, (start + len).coerceAtMost(der.size))
    }

    private fun unwrapInteger(der: ByteArray): Int {
        if (der.size < 3 || der[0] != 0x02.toByte()) return 0
        val (len, start) = readDerLengthFromArray(der, 1)
        var res = 0
        for (i in 0 until len) {
            res = (res shl 8) or (der[start + i].toInt() and 0xFF)
        }
        return res
    }

    private fun encodeTsCredentials(domain: String, username: String, password: String): ByteArray {
        val passCreds = derSequence(
            derContext(0, derOctetString(domain.toByteArray(Charsets.UTF_16LE))) +
                derContext(1, derOctetString(username.toByteArray(Charsets.UTF_16LE))) +
                derContext(2, derOctetString(password.toByteArray(Charsets.UTF_16LE))),
        )
        return derSequence(
            derContext(0, derInteger(1)) +
                derContext(1, derOctetString(passCreds)),
        )
    }

    /**
     * Extracts the inner SubjectPublicKey BIT STRING payload from a DER-encoded X.509 certificate
     * (per MS-CSSP section 2.2.1.2).
     */
    internal fun extractSubjectPublicKey(certDer: ByteArray): ByteArray {
        // Certificate -> TBSCertificate -> [0] version?, serial, sigAlg, issuer, validity, subject, subjectPublicKeyInfo
        var p = 0
        if (certDer[p++] != 0x30.toByte()) return ByteArray(0)
        val (_, certStart) = readDerLengthFromArray(certDer, p); p = certStart
        if (certDer[p++] != 0x30.toByte()) return ByteArray(0) // TBSCertificate
        val (tbsLen, tbsStart) = readDerLengthFromArray(certDer, p)
        val tbsEnd = tbsStart + tbsLen
        p = tbsStart

        var idx = 0
        while (p < tbsEnd) {
            val tag = certDer[p++].toInt() and 0xFF
            val (len, next) = readDerLengthFromArray(certDer, p)
            if (idx == 0 && tag == 0xA0) {
                p = next + len // explicit [0] version
                continue
            }
            if (idx == 5) {
                // SubjectPublicKeyInfo: SEQUENCE { AlgorithmIdentifier, BIT STRING }
                var sp = next
                if (certDer[sp++] != 0x30.toByte()) break
                val (algLen, algStart) = readDerLengthFromArray(certDer, sp)
                sp = algStart + algLen
                if (certDer[sp++] != 0x03.toByte()) break // BIT STRING
                val (bitLen, bitStart) = readDerLengthFromArray(certDer, sp)
                // First byte of BIT STRING is unused bits (0x00)
                return certDer.copyOfRange(bitStart + 1, bitStart + bitLen)
            }
            p = next + len
            idx++
        }
        return ByteArray(0)
    }

    private fun readDerLength(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw EOFException()
        if (b < 0x80) return b
        val numBytes = b and 0x7F
        var len = 0
        repeat(numBytes) {
            val v = input.read()
            if (v < 0) throw EOFException()
            len = (len shl 8) or v
        }
        return len
    }

    private fun readDerLengthFromArray(arr: ByteArray, pos: Int): Pair<Int, Int> {
        val b = arr[pos].toInt() and 0xFF
        if (b < 0x80) return b to (pos + 1)
        val numBytes = b and 0x7F
        var len = 0
        for (i in 1..numBytes) {
            len = (len shl 8) or (arr[pos + i].toInt() and 0xFF)
        }
        return len to (pos + 1 + numBytes)
    }

    private fun derLength(len: Int): ByteArray = when {
        len < 128 -> byteArrayOf(len.toByte())
        len < 256 -> byteArrayOf(0x81.toByte(), len.toByte())
        else -> byteArrayOf(0x82.toByte(), (len ushr 8).toByte(), (len and 0xFF).toByte())
    }

    private fun derSequence(content: ByteArray): ByteArray = byteArrayOf(0x30) + derLength(content.size) + content
    private fun derContext(tag: Int, content: ByteArray): ByteArray = byteArrayOf((0xA0 or tag).toByte()) + derLength(content.size) + content
    private fun derOctetString(content: ByteArray): ByteArray = byteArrayOf(0x04) + derLength(content.size) + content
    private fun derInteger(v: Int): ByteArray = byteArrayOf(0x02, 0x01, v.toByte())

    private fun md5(data: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(data)

    private fun hmacMd5(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacMD5").apply { init(SecretKeySpec(key, "HmacMD5")) }.doFinal(data)

    /** Pure-Kotlin RFC 1320 MD4 digest (needed for NTLM password hashing on Android). */
    internal fun md4(input: ByteArray): ByteArray {
        val bitLen = input.size.toLong() * 8L
        val padLen = ((55 - input.size) and 63) + 1
        val padded = ByteArray(input.size + padLen + 8)
        System.arraycopy(input, 0, padded, 0, input.size)
        padded[input.size] = 0x80.toByte()
        ByteBuffer.wrap(padded, padded.size - 8, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(bitLen)

        var a = 0x67452301
        var b = 0xEFCDAB89.toInt()
        var c = 0x98BADCFE.toInt()
        var d = 0x10325476
        val x = IntArray(16)

        var off = 0
        while (off < padded.size) {
            val bb = ByteBuffer.wrap(padded, off, 64).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 16) x[i] = bb.int
            val aa = a; val bb0 = b; val cc = c; val dd = d

            val r1 = intArrayOf(3, 7, 11, 19)
            for (i in 0 until 16) {
                val s = r1[i % 4]
                when (i % 4) {
                    0 -> a = Integer.rotateLeft(a + ((b and c) or (b.inv() and d)) + x[i], s)
                    1 -> d = Integer.rotateLeft(d + ((a and b) or (a.inv() and c)) + x[i], s)
                    2 -> c = Integer.rotateLeft(c + ((d and a) or (d.inv() and b)) + x[i], s)
                    3 -> b = Integer.rotateLeft(b + ((c and d) or (c.inv() and a)) + x[i], s)
                }
            }
            val r2 = intArrayOf(3, 5, 9, 13)
            for (i in 0 until 16) {
                val k = (i % 4) * 4 + (i / 4)
                val s = r2[i % 4]
                val g = { u: Int, v: Int, w: Int -> (u and v) or (u and w) or (v and w) }
                when (i % 4) {
                    0 -> a = Integer.rotateLeft(a + g(b, c, d) + x[k] + 0x5A827999, s)
                    1 -> d = Integer.rotateLeft(d + g(a, b, c) + x[k] + 0x5A827999, s)
                    2 -> c = Integer.rotateLeft(c + g(d, a, b) + x[k] + 0x5A827999, s)
                    3 -> b = Integer.rotateLeft(b + g(c, d, a) + x[k] + 0x5A827999, s)
                }
            }
            val r3Idx = intArrayOf(0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15)
            val r3 = intArrayOf(3, 9, 11, 15)
            for (i in 0 until 16) {
                val k = r3Idx[i]
                val s = r3[i % 4]
                when (i % 4) {
                    0 -> a = Integer.rotateLeft(a + (b xor c xor d) + x[k] + 0x6ED9EBA1, s)
                    1 -> d = Integer.rotateLeft(d + (a xor b xor c) + x[k] + 0x6ED9EBA1, s)
                    2 -> c = Integer.rotateLeft(c + (d xor a xor b) + x[k] + 0x6ED9EBA1, s)
                    3 -> b = Integer.rotateLeft(b + (c xor d xor a) + x[k] + 0x6ED9EBA1, s)
                }
            }

            a += aa; b += bb0; c += cc; d += dd
            off += 64
        }

        return ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(a); putInt(b); putInt(c); putInt(d)
        }.array()
    }
}
