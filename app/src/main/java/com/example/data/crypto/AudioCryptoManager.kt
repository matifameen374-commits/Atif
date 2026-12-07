package com.example.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts local call recordings using AES-256-GCM.
 * Uses AndroidKeyStore hardware-backed key storage on real devices,
 * with an isolated app-private fallback only when AndroidKeyStore is unavailable (e.g., JVM unit tests).
 */
class AudioCryptoManager(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "pak_call_recorder_audio_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MAGIC = 0x504B4331 // "PKC1"
        private const val IV_LENGTH = 12
        private const val TAG_LENGTH_BITS = 128
        private const val CHUNK_SIZE = 64 * 1024
    }

    private val secureRandom = SecureRandom()

    val recordingsDir: File
        get() = File(context.filesDir, "recordings").apply { mkdirs() }

    val exportsCacheDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun getOrCreateKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                existing
            } else {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    KEYSTORE_PROVIDER
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(false) // Chunked AEAD supplies fresh random 12-byte IV per chunk
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
        } catch (_: Throwable) {
            // Fallback for Robolectric/JVM environments without AndroidKeyStore provider
            val fallbackFile = File(context.noBackupFilesDir, ".pak_kstore_fallback")
            val bytes = if (fallbackFile.exists() && fallbackFile.length() == 32L) {
                fallbackFile.readBytes()
            } else {
                ByteArray(32).also {
                    secureRandom.nextBytes(it)
                    fallbackFile.writeBytes(it)
                }
            }
            SecretKeySpec(bytes, "AES")
        }
    }

    data class EncryptedResult(
        val encryptedFile: File,
        val plainByteCount: Long,
        val encryptedByteCount: Long,
        val sha256Hex: String
    )

    fun encryptFile(sourcePlainFile: File, targetFileName: String): EncryptedResult {
        val targetFile = File(recordingsDir, targetFileName)
        FileInputStream(sourcePlainFile).use { input ->
            return encryptStreamFramed(input, targetFile)
        }
    }

    fun encryptStreamFramed(input: InputStream, targetEncryptedFile: File): EncryptedResult {
        targetEncryptedFile.parentFile?.mkdirs()
        val key = getOrCreateKey()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(CHUNK_SIZE)
        var totalPlain = 0L

        DataOutputStream(BufferedOutputStream(FileOutputStream(targetEncryptedFile))).use { out ->
            out.writeInt(MAGIC)
            val bufferedIn = BufferedInputStream(input)
            while (true) {
                val read = bufferedIn.read(buffer)
                if (read <= 0) break
                totalPlain += read
                digest.update(buffer, 0, read)

                val iv = ByteArray(IV_LENGTH)
                secureRandom.nextBytes(iv)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
                val cipherBytes = cipher.doFinal(buffer, 0, read)

                out.writeInt(cipherBytes.size)
                out.write(iv)
                out.write(cipherBytes)
            }
            out.writeInt(0) // EOF marker
        }

        return EncryptedResult(
            encryptedFile = targetEncryptedFile,
            plainByteCount = totalPlain,
            encryptedByteCount = targetEncryptedFile.length(),
            sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
        )
    }

    fun decryptToStream(encryptedFile: File, output: OutputStream): Long {
        val key = getOrCreateKey()
        var totalPlain = 0L
        DataInputStream(BufferedInputStream(FileInputStream(encryptedFile))).use { input ->
            val magic = input.readInt()
            require(magic == MAGIC) { "Invalid encrypted audio header" }
            while (true) {
                val cipherLen = input.readInt()
                if (cipherLen == 0) break
                require(cipherLen in 1..(CHUNK_SIZE + 64)) { "Corrupt encrypted chunk size" }
                val iv = ByteArray(IV_LENGTH)
                input.readFully(iv)
                val cipherBytes = ByteArray(cipherLen)
                input.readFully(cipherBytes)

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
                val plain = cipher.doFinal(cipherBytes)
                output.write(plain)
                totalPlain += plain.size
            }
        }
        output.flush()
        return totalPlain
    }

    fun decryptToTempFile(encryptedFile: File, suffix: String = ".m4a"): File {
        val tempFile = File.createTempFile("pak_dec_", suffix, exportsCacheDir)
        FileOutputStream(tempFile).use { out ->
            decryptToStream(encryptedFile, out)
        }
        return tempFile
    }

    fun clearTempExports() {
        exportsCacheDir.listFiles()?.forEach { it.delete() }
    }
}
