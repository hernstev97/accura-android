package app.kiumu.accura.data.kern

import app.kiumu.accura.data.model.AccountKind
import java.time.LocalDate
import java.util.Base64
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    private fun sampleSnapshotJson(): String {
        val snapshot = ExportSnapshot(
            formatVersion = EXPORT_FORMAT_VERSION,
            settings = ExportSettings(300_000L, 25, "Europe/Berlin", 1_700_000_000_000L),
            accounts = listOf(ExportAccount("acc-1", "Alltagskonto", AccountKind.BANK, 1, true)),
            accountBalances = listOf(ExportAccountBalance("acc-1", LocalDate.of(2026, 8, 8), 120_025L, 1_700_000_000_000L)),
        )
        return ExportCodec.encode(snapshot)
    }

    @Test
    fun `Roundtrip verschluesselt und entschluesselt Sicherung exakt mit zufaelligem Salt und IV`() {
        val plain = sampleSnapshotJson()
        val password = "sicheres-test-passwort!".toCharArray()

        val enc1 = BackupCrypto.encrypt(plain, password).getOrThrow()
        val enc2 = BackupCrypto.encrypt(plain, password).getOrThrow()

        assertTrue(BackupCrypto.isEncryptedBackup(enc1))
        assertFalse(BackupCrypto.isEncryptedBackup(plain))
        assertFalse(enc1.contains("Alltagskonto"))
        assertFalse(enc1.contains("120025"))
        assertNotEquals(enc1, enc2)

        val dec1 = BackupCrypto.decrypt(enc1, password).getOrThrow()
        val dec2 = BackupCrypto.decrypt(enc2, password).getOrThrow()
        assertEquals(plain, dec1)
        assertEquals(plain, dec2)
        assertTrue(ExportCodec.decode(dec1).isSuccess)
    }

    @Test
    fun `Falsches Passwort wird sauber abgelehnt`() {
        val plain = sampleSnapshotJson()
        val encrypted = BackupCrypto.encrypt(plain, "richtiges-passwort".toCharArray()).getOrThrow()

        val result = BackupCrypto.decrypt(encrypted, "falsches-passwort".toCharArray())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is BackupCryptoException.AuthenticationFailed)
    }

    @Test
    fun `Manipulierte Ciphertext-Bytes oder manipulierte Metadaten scheitern an GCM-Authentifizierung`() {
        val plain = sampleSnapshotJson()
        val password = "starkes-passwort-123".toCharArray()
        val encrypted = BackupCrypto.encrypt(plain, password).getOrThrow()

        val json = Json { ignoreUnknownKeys = false }
        val container = json.decodeFromString(EncryptedBackupContainer.serializer(), encrypted)

        // 1 Byte im Ciphertext kippen
        val rawCipher = Base64.getDecoder().decode(container.ciphertext)
        rawCipher[0] = (rawCipher[0].toInt() xor 0xFF).toByte()
        val tamperedCipherContainer = container.copy(
            ciphertext = Base64.getEncoder().encodeToString(rawCipher),
        )
        val tamperedCipherJson = json.encodeToString(EncryptedBackupContainer.serializer(), tamperedCipherContainer)
        val cipherResult = BackupCrypto.decrypt(tamperedCipherJson, password)
        assertTrue(cipherResult.isFailure)
        assertTrue(cipherResult.exceptionOrNull() is BackupCryptoException.AuthenticationFailed)

        // 1 Byte im IV kippen
        val rawIv = Base64.getDecoder().decode(container.iv)
        rawIv[0] = (rawIv[0].toInt() xor 0x01).toByte()
        val tamperedIvContainer = container.copy(
            iv = Base64.getEncoder().encodeToString(rawIv),
        )
        val tamperedIvJson = json.encodeToString(EncryptedBackupContainer.serializer(), tamperedIvContainer)
        val ivResult = BackupCrypto.decrypt(tamperedIvJson, password)
        assertTrue(ivResult.isFailure)
        assertTrue(ivResult.exceptionOrNull() is BackupCryptoException.AuthenticationFailed)
    }

    @Test
    fun `Leeres oder zu kurzes Passwort und kaputter Container werden abgelehnt`() {
        val plain = sampleSnapshotJson()

        val emptyRes = BackupCrypto.encrypt(plain, charArrayOf())
        assertTrue(emptyRes.exceptionOrNull() is BackupCryptoException.EmptyPassword)

        val blankRes = BackupCrypto.encrypt(plain, "        ".toCharArray())
        assertTrue(blankRes.exceptionOrNull() is BackupCryptoException.EmptyPassword)

        val shortRes = BackupCrypto.encrypt(plain, "1234567".toCharArray())
        assertTrue(shortRes.exceptionOrNull() is BackupCryptoException.PasswordTooShort)

        val decryptEmptyRes = BackupCrypto.decrypt("{}", charArrayOf())
        assertTrue(decryptEmptyRes.exceptionOrNull() is BackupCryptoException.EmptyPassword)

        val brokenContainer = BackupCrypto.decrypt("{kaputt", "passwort123".toCharArray())
        assertTrue(brokenContainer.exceptionOrNull() is BackupCryptoException.InvalidContainer)

        assertFalse(BackupCrypto.isEncryptedBackup("{kaputt"))
        assertFalse(BackupCrypto.isEncryptedBackup(""))
    }
}
