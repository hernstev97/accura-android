package app.kiumu.accura.data.kern

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class EncryptedBackupContainer(
    val format: String = BackupCrypto.ENCRYPTED_BACKUP_FORMAT,
    val kdf: String = BackupCrypto.KDF_ALGORITHM,
    val iterations: Int = BackupCrypto.DEFAULT_ITERATIONS,
    val cipher: String = BackupCrypto.CIPHER_ALGORITHM,
    val salt: String,
    val iv: String,
    val ciphertext: String,
)

sealed class BackupCryptoException : IllegalArgumentException() {
    class EmptyPassword : BackupCryptoException()
    class PasswordTooShort(val minLength: Int) : BackupCryptoException()
    class InvalidContainer : BackupCryptoException()
    class AuthenticationFailed : BackupCryptoException()
}

/**
 * Passwort-basierte Sicherungsverschlüsselung ausschließlich über Android/JVM-Standard-Kryptografie
 * (`PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding` 256-Bit, zufälliges 128-Bit-Salt & 96-Bit-IV).
 * Keine eigene Kryptografie, keine Protokollierung von Passwörtern oder Klartexten.
 */
object BackupCrypto {

    const val ENCRYPTED_BACKUP_FORMAT = "accura-encrypted-backup-v1"
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    const val DEFAULT_ITERATIONS = 210_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 2_000_000
    const val KEY_LENGTH_BITS = 256
    const val SALT_LENGTH_BYTES = 16
    const val IV_LENGTH_BYTES = 12
    const val GCM_TAG_LENGTH_BITS = 128
    const val MIN_PASSWORD_LENGTH = 8

    private val secureRandom = SecureRandom()

    private val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    /**
     * Erkennt ohne Absturz, ob ein eingelesener Text ein verschlüsselter accura-Container ist.
     */
    fun isEncryptedBackup(raw: String): Boolean {
        val trimmed = raw.trimStart()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            val obj = Json.parseToJsonElement(trimmed).jsonObject
            obj["format"]?.jsonPrimitive?.content == ENCRYPTED_BACKUP_FORMAT
        }.getOrDefault(false)
    }

    fun encrypt(
        plaintext: String,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): Result<String> = runCatching {
        if (password.isEmpty() || password.all { it.isWhitespace() }) {
            throw BackupCryptoException.EmptyPassword()
        }
        if (password.size < MIN_PASSWORD_LENGTH) {
            throw BackupCryptoException.PasswordTooShort(MIN_PASSWORD_LENGTH)
        }
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw BackupCryptoException.InvalidContainer()
        }

        val salt = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val passwordCopy = password.copyOf()
        val keyBytes = deriveKey(passwordCopy, salt, iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aadBytes(ENCRYPTED_BACKUP_FORMAT, KDF_ALGORITHM, iterations, CIPHER_ALGORITHM))
            val encryptedBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

            val encoder = Base64.getEncoder()
            val container = EncryptedBackupContainer(
                format = ENCRYPTED_BACKUP_FORMAT,
                kdf = KDF_ALGORITHM,
                iterations = iterations,
                cipher = CIPHER_ALGORITHM,
                salt = encoder.encodeToString(salt),
                iv = encoder.encodeToString(iv),
                ciphertext = encoder.encodeToString(encryptedBytes),
            )
            json.encodeToString(EncryptedBackupContainer.serializer(), container)
        } finally {
            Arrays.fill(passwordCopy, '\u0000')
            Arrays.fill(keyBytes, 0)
        }
    }

    fun decrypt(
        containerJson: String,
        password: CharArray,
    ): Result<String> = runCatching {
        if (password.isEmpty()) {
            throw BackupCryptoException.EmptyPassword()
        }
        val container = try {
            json.decodeFromString(EncryptedBackupContainer.serializer(), containerJson)
        } catch (_: Throwable) {
            throw BackupCryptoException.InvalidContainer()
        }
        if (
            container.format != ENCRYPTED_BACKUP_FORMAT ||
            container.kdf != KDF_ALGORITHM ||
            container.cipher != CIPHER_ALGORITHM ||
            container.iterations !in MIN_ITERATIONS..MAX_ITERATIONS
        ) {
            throw BackupCryptoException.InvalidContainer()
        }

        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(container.salt) }.getOrNull()
            ?: throw BackupCryptoException.InvalidContainer()
        val iv = runCatching { decoder.decode(container.iv) }.getOrNull()
            ?: throw BackupCryptoException.InvalidContainer()
        val ciphertext = runCatching { decoder.decode(container.ciphertext) }.getOrNull()
            ?: throw BackupCryptoException.InvalidContainer()

        if (salt.size != SALT_LENGTH_BYTES || iv.size != IV_LENGTH_BYTES || ciphertext.size < GCM_TAG_LENGTH_BITS / 8) {
            throw BackupCryptoException.InvalidContainer()
        }

        val passwordCopy = password.copyOf()
        val keyBytes = deriveKey(passwordCopy, salt, container.iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aadBytes(container.format, container.kdf, container.iterations, container.cipher))
            val plainBytes = try {
                cipher.doFinal(ciphertext)
            } catch (_: AEADBadTagException) {
                throw BackupCryptoException.AuthenticationFailed()
            } catch (_: Throwable) {
                throw BackupCryptoException.AuthenticationFailed()
            }
            String(plainBytes, StandardCharsets.UTF_8)
        } finally {
            Arrays.fill(passwordCopy, '\u0000')
            Arrays.fill(keyBytes, 0)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun aadBytes(format: String, kdf: String, iterations: Int, cipher: String): ByteArray =
        "$format|$kdf|$iterations|$cipher".toByteArray(StandardCharsets.UTF_8)
}
