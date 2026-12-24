package io.legado.app.ai

import androidx.core.util.AtomicFile
import splitties.init.appCtx
import java.io.File
import java.io.FileNotFoundException
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.SecureRandom
import javax.security.auth.x500.X500Principal
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

/**
 * 本地加密凭据文件。
 *
 * 每次写入生成一次性 AES-256-GCM 密钥，再用 AndroidKeyStore 中的 RSA-2048 密钥对包装，
 * 密文与包装后的密钥一起写入 [AtomicFile]；文件放在 `noBackupFilesDir`，不参与备份。
 *
 * 与上游 Reading NG 的实现保持一致，便于后续对照协议与数据格式。
 */
internal class AiEncryptedAccountFile(
    private val keyAlias: String,
    fileName: String,
    private val keySubject: String,
) {
    private val random = SecureRandom()
    private val file by lazy { AtomicFile(File(appCtx.noBackupFilesDir, fileName)) }

    fun exists(): Boolean = file.baseFile.exists()

    fun delete() {
        file.delete()
    }

    fun read(): String? {
        val envelope = try {
            file.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        rsa.init(Cipher.DECRYPT_MODE, keyStore().getKey(keyAlias, null))
        val keyLength = envelope.take(2).fold(0) { size, value -> (size shl 8) or (value.toInt() and 255) }
        val ivStart = 2 + keyLength
        val dataStart = ivStart + 12
        require(keyLength == 256 && envelope.size > dataStart)
        val key = rsa.doFinal(envelope, 2, keyLength)
        try {
            val iv = envelope.copyOfRange(ivStart, dataStart)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(keyAlias.toByteArray(Charsets.UTF_8))
            return cipher.doFinal(envelope, dataStart, envelope.size - dataStart).toString(Charsets.UTF_8)
        } finally {
            key.fill(0)
        }
    }

    fun write(value: String) {
        val key = ByteArray(32).also(random::nextBytes)
        try {
            val iv = ByteArray(12).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(keyAlias.toByteArray(Charsets.UTF_8))
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val store = keyStore()
            if (!store.containsAlias(keyAlias)) createKey()
            val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            rsa.init(Cipher.ENCRYPT_MODE, store.getCertificate(keyAlias).publicKey)
            val wrappedKey = rsa.doFinal(key)
            val output = file.startWrite()
            try {
                output.write(byteArrayOf((wrappedKey.size shr 8).toByte(), wrappedKey.size.toByte()))
                output.write(wrappedKey)
                output.write(iv)
                output.write(encrypted)
                file.finishWrite(output)
            } catch (error: Exception) {
                file.failWrite(output)
                throw error
            }
        } finally {
            key.fill(0)
        }
    }

    private fun keyStore() = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun createKey() {
        val start = Calendar.getInstance()
        val end = (start.clone() as Calendar).apply { add(Calendar.YEAR, 30) }
        val spec: java.security.spec.AlgorithmParameterSpec = if (
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M
        ) {
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_ECB)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .setKeySize(2048)
                .build()
        } else {
            @Suppress("DEPRECATION")
            android.security.KeyPairGeneratorSpec.Builder(appCtx)
                .setAlias(keyAlias)
                .setKeySize(2048)
                .setSubject(X500Principal("CN=$keySubject"))
                .setSerialNumber(BigInteger.ONE)
                .setStartDate(start.time)
                .setEndDate(end.time)
                .build()
        }
        KeyPairGenerator.getInstance("RSA", "AndroidKeyStore").apply {
            initialize(spec)
            generateKeyPair()
        }
    }
}
