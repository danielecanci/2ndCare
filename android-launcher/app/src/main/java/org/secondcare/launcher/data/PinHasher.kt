package org.secondcare.launcher.data

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Credenziale del PIN: salt e hash in esadecimale, mai il PIN in chiaro. */
data class PinCredential(
    val saltHex: String,
    val hashHex: String,
)

/**
 * Deriva e verifica il PIN del caregiver.
 *
 * Perché PBKDF2 e non un hash semplice: il PIN ha 4 cifre, quindi uno SHA-256 nudo sarebbe
 * reversibile in pochi secondi. PBKDF2 con salt casuale rende ogni tentativo costoso.
 *
 * Perché `PBKDF2WithHmacSHA1`: è disponibile su **API 21** (quella con SHA-256 no, arriva
 * con API 26). Su Fire OS 5 il Keystore supporta solo RSA, quindi non si può delegare a lui.
 *
 * Il PIN protegge una schermata, non un dato cifrato: i contatti restano in chiaro nella
 * cartella privata dell'app (vedi `memory.md`, debito aperto).
 */
object PinHasher {

    /**
     * Costo volutamente contenuto: su un dual-core 1.3 GHz un valore più alto aggiunge
     * secondi di attesa al caregiver senza aumentare in modo utile la resistenza a un
     * attacco fisico su un PIN di 4 cifre.
     */
    const val ITERATIONS: Int = 60_000

    const val MIN_LENGTH: Int = 4
    const val MAX_LENGTH: Int = 8

    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val HEX = "0123456789abcdef"

    fun create(pin: CharArray, random: SecureRandom = SecureRandom()): PinCredential {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return PinCredential(saltHex = salt.toHex(), hashHex = derive(pin, salt).toHex())
    }

    /**
     * Confronto a tempo costante: un `==` su stringhe esadecimali esce al primo byte
     * diverso e in teoria è misurabile.
     */
    fun verify(pin: CharArray, credential: PinCredential): Boolean {
        val salt = credential.saltHex.hexToBytes() ?: return false
        val expected = credential.hashHex.hexToBytes() ?: return false
        return MessageDigest.isEqual(derive(pin, salt), expected)
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec)
                .encoded
        } finally {
            // Non lasciare il PIN in memoria più del necessario.
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (byte in this) {
            val value = byte.toInt() and 0xFF
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return out.toString()
    }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        val out = ByteArray(length / 2)
        for (index in out.indices) {
            val high = Character.digit(this[index * 2], 16)
            val low = Character.digit(this[index * 2 + 1], 16)
            if (high < 0 || low < 0) return null
            out[index] = ((high shl 4) or low).toByte()
        }
        return out
    }
}
