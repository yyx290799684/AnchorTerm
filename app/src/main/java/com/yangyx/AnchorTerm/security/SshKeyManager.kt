package com.yangyx.AnchorTerm.security

import android.util.Base64
import com.yangyx.AnchorTerm.model.KeyAlgorithm
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom

data class GeneratedKeyPair(
    val algorithm: KeyAlgorithm,
    val bitSize: Int,
    val privateKeyOpenSsh: String,
    val publicKeyOpenSsh: String,
    val fingerprintSha256: String,
    val hasPassphrase: Boolean
)

data class ParsedKeyInfo(
    val algorithm: String,
    val bitSize: Int,
    val fingerprintSha256: String,
    val publicKeyOpenSsh: String,
    val isEncrypted: Boolean
)

object SshKeyManager {

    fun generateKeyPair(
        algorithm: KeyAlgorithm,
        comment: String = "anchorterm@android",
        passphrase: String = ""
    ): GeneratedKeyPair {
        val jsch = JSch()
        return when (algorithm) {
            KeyAlgorithm.ED25519 -> generateEd25519(comment, passphrase, jsch)
            KeyAlgorithm.ECDSA -> generateWithJsch(jsch, KeyPair.ECDSA, 256, algorithm, comment, passphrase)
            KeyAlgorithm.RSA_2048 -> generateWithJsch(jsch, KeyPair.RSA, 2048, algorithm, comment, passphrase)
            KeyAlgorithm.RSA_4096 -> generateWithJsch(jsch, KeyPair.RSA, 4096, algorithm, comment, passphrase)
        }
    }

    private fun generateWithJsch(
        jsch: JSch,
        type: Int,
        bits: Int,
        algorithm: KeyAlgorithm,
        comment: String,
        passphrase: String
    ): GeneratedKeyPair {
        val kp = KeyPair.genKeyPair(jsch, type, bits)
        try {
            val privOut = ByteArrayOutputStream()
            if (passphrase.isNotEmpty()) {
                kp.writePrivateKey(privOut, passphrase.toByteArray(Charsets.UTF_8))
            } else {
                kp.writePrivateKey(privOut)
            }
            val pubOut = ByteArrayOutputStream()
            kp.writePublicKey(pubOut, comment)
            val publicKeyStr = pubOut.toString(Charsets.UTF_8.name()).trim()
            val fingerprint = computeOpenSshPublicKeySha256(publicKeyStr)
                ?: kp.getFingerPrint()
            return GeneratedKeyPair(
                algorithm = algorithm,
                bitSize = bits,
                privateKeyOpenSsh = privOut.toString(Charsets.UTF_8.name()),
                publicKeyOpenSsh = publicKeyStr,
                fingerprintSha256 = fingerprint,
                hasPassphrase = passphrase.isNotEmpty()
            )
        } finally {
            kp.dispose()
        }
    }

    private fun generateEd25519(
        comment: String,
        passphrase: String,
        jsch: JSch
    ): GeneratedKeyPair {
        // Pure BouncyCastle Ed25519 generation works across API 24-37 without JDK EdDSA dependency.
        val generator = Ed25519KeyPairGenerator()
        generator.init(Ed25519KeyGenerationParameters(SecureRandom()))
        val pair = generator.generateKeyPair()
        val priv = pair.private as Ed25519PrivateKeyParameters
        val pub = pair.public as Ed25519PublicKeyParameters

        val pubBlob = encodeOpenSshEd25519PublicBlob(pub.encoded)
        val pubLine = "ssh-ed25519 ${Base64.encodeToString(pubBlob, Base64.NO_WRAP)} $comment"
        val rawOpenSshPriv = encodeOpenSshEd25519PrivateKey(pub.encoded, priv.encoded, comment)

        val finalPriv = if (passphrase.isNotEmpty()) {
            // Re-encrypt OpenSSH private key with passphrase via JSch when supported.
            runCatching {
                val kp = KeyPair.load(jsch, rawOpenSshPriv.toByteArray(Charsets.UTF_8), pubLine.toByteArray(Charsets.UTF_8))
                try {
                    val out = ByteArrayOutputStream()
                    kp.writePrivateKey(out, passphrase.toByteArray(Charsets.UTF_8))
                    out.toString(Charsets.UTF_8.name())
                } finally {
                    kp.dispose()
                }
            }.getOrDefault(rawOpenSshPriv)
        } else {
            rawOpenSshPriv
        }

        val sha256 = sha256Fingerprint(pubBlob)
        return GeneratedKeyPair(
            algorithm = KeyAlgorithm.ED25519,
            bitSize = 256,
            privateKeyOpenSsh = finalPriv,
            publicKeyOpenSsh = pubLine,
            fingerprintSha256 = sha256,
            hasPassphrase = passphrase.isNotEmpty()
        )
    }

    fun inspectImportedPrivateKey(privateKeyPem: String, passphrase: String? = null): Result<ParsedKeyInfo> {
        return runCatching {
            val trimmed = privateKeyPem.trim()
            require(trimmed.contains("PRIVATE KEY")) { "Not a valid OpenSSH or PEM private key" }
            val jsch = JSch()
            val kp = KeyPair.load(jsch, trimmed.toByteArray(Charsets.UTF_8), null)
            try {
                val encrypted = kp.isEncrypted
                if (encrypted) {
                    if (passphrase.isNullOrEmpty()) {
                        return@runCatching ParsedKeyInfo(
                            algorithm = keyTypeName(kp.keyType),
                            bitSize = kp.keySize,
                            fingerprintSha256 = "LOCKED",
                            publicKeyOpenSsh = "",
                            isEncrypted = true
                        )
                    }
                    check(kp.decrypt(passphrase)) { "Invalid private key passphrase" }
                }
                val pubOut = ByteArrayOutputStream()
                kp.writePublicKey(pubOut, "imported@anchorterm")
                val pubLine = pubOut.toString(Charsets.UTF_8.name()).trim()
                val fp = computeOpenSshPublicKeySha256(pubLine) ?: kp.getFingerPrint()
                ParsedKeyInfo(
                    algorithm = keyTypeName(kp.keyType),
                    bitSize = kp.keySize.coerceAtLeast(256),
                    fingerprintSha256 = fp,
                    publicKeyOpenSsh = pubLine,
                    isEncrypted = encrypted
                )
            } finally {
                kp.dispose()
            }
        }
    }

    fun computeOpenSshPublicKeySha256(openSshPublicKey: String): String? {
        return runCatching {
            val parts = openSshPublicKey.trim().split(Regex("\\s+"))
            if (parts.size < 2) return null
            val blob = Base64.decode(parts[1], Base64.DEFAULT)
            sha256Fingerprint(blob)
        }.getOrNull()
    }

    fun sha256Fingerprint(publicKeyBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKeyBlob)
        return "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun md5Fingerprint(publicKeyBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(publicKeyBlob)
        return "MD5:" + digest.joinToString(":") { "%02x".format(it) }
    }

    private fun keyTypeName(type: Int): String = when (type) {
        KeyPair.ED25519 -> "ED25519"
        KeyPair.ECDSA -> "ECDSA"
        KeyPair.RSA -> "RSA"
        KeyPair.DSA -> "DSA"
        else -> "SSH"
    }

    private fun encodeOpenSshEd25519PublicBlob(pubBytes: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        val dos = DataOutputStream(bos)
        writeSshString(dos, "ssh-ed25519".toByteArray(Charsets.US_ASCII))
        writeSshString(dos, pubBytes)
        return bos.toByteArray()
    }

    private fun encodeOpenSshEd25519PrivateKey(
        pubBytes: ByteArray,
        privSeed: ByteArray,
        comment: String
    ): String {
        val pubBlob = encodeOpenSshEd25519PublicBlob(pubBytes)
        val privSection = ByteArrayOutputStream().also { bos ->
            val dos = DataOutputStream(bos)
            val checkInt = SecureRandom().nextInt()
            dos.writeInt(checkInt)
            dos.writeInt(checkInt)
            writeSshString(dos, "ssh-ed25519".toByteArray(Charsets.US_ASCII))
            writeSshString(dos, pubBytes)
            // OpenSSH Ed25519 private scalar is 64 bytes: seed (32) || public key (32)
            writeSshString(dos, privSeed + pubBytes)
            writeSshString(dos, comment.toByteArray(Charsets.UTF_8))
            var pad = 1
            while (bos.size() % 8 != 0) {
                dos.writeByte(pad++)
            }
        }.toByteArray()

        val outer = ByteArrayOutputStream().also { bos ->
            val dos = DataOutputStream(bos)
            dos.write("openssh-key-v1\u0000".toByteArray(Charsets.US_ASCII))
            writeSshString(dos, "none".toByteArray(Charsets.US_ASCII)) // ciphername
            writeSshString(dos, "none".toByteArray(Charsets.US_ASCII)) // kdfname
            writeSshString(dos, ByteArray(0))                          // kdfoptions
            dos.writeInt(1)                                            // number of keys
            writeSshString(dos, pubBlob)
            writeSshString(dos, privSection)
        }.toByteArray()

        val b64 = Base64.encodeToString(outer, Base64.NO_WRAP).chunked(70).joinToString("\n")
        return "-----BEGIN OPENSSH PRIVATE KEY-----\n$b64\n-----END OPENSSH PRIVATE KEY-----\n"
    }

    private fun writeSshString(dos: DataOutputStream, bytes: ByteArray) {
        dos.writeInt(bytes.size)
        dos.write(bytes)
    }
}
