package fr.nicolaslinard.trystero

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

// Formats de crypto.mjs et primitives.mjs. Les algorithmes sont ceux d'Android (javax.crypto, java.security).

internal val hasard = SecureRandom()

internal fun sha256(texte: String): ByteArray = sha256(texte.toByteArray())
internal fun sha256(octets: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(octets)

internal fun ByteArray.base64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
internal fun String.depuisBase64Url(): ByteArray = Base64.getUrlDecoder().decode(this)

internal fun domaine(nom: String, version: Int) = "trystero:$nom:v$version"

/** Comme JSON.stringify([...]) : les sujets, clés et signatures en dépendent à l'octet près. */
internal fun liste(vararg valeurs: Any): String = tableau(valeurs.asList()).toString()

private fun tableau(valeurs: List<*>): JsonArray = buildJsonArray {
    for (v in valeurs) add(if (v is List<*>) tableau(v) else JsonPrimitive(v as String) as JsonElement)
}

private const val BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
private val SOIXANTE_DEUX = BigInteger.valueOf(62)

internal fun base62(octets: ByteArray, longueur: Int): String {
    var reste = BigInteger(1, octets).mod(SOIXANTE_DEUX.pow(longueur))
    val sortie = CharArray(longueur)
    for (i in longueur - 1 downTo 0) {
        val (quotient, chiffre) = reste.divideAndRemainder(SOIXANTE_DEUX)
        sortie[i] = BASE62[chiffre.toInt()]
        reste = quotient
    }
    return String(sortie)
}

internal fun identifiant(longueur: Int) = String(CharArray(longueur) { BASE62[hasard.nextInt(BASE62.length)] })

/** Sujets d'une salle : noms sous lesquels ses messages passent par les relais, illisibles sans son nom. */
internal class Sujets(appId: String, private val salle: String) {
    private val clair = liste("Trystero", appId, salle)
    val commun = sha256(clair).base64Url()
    fun de(pair: String) = sha256(liste(clair, pair)).base64Url()
}

/** Clé AES-GCM de la mise en relation, tirée du mot de passe. Le calcul est volontairement lent (600 000 tours). */
internal class CleSalle(motDePasse: String, appId: String, salle: String) {
    private val cle: SecretKeySpec

    init {
        val sel = sha256(liste(domaine("pbkdf2-master", 3), appId, salle))
        val maitre = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(motDePasse.toCharArray(), sel, 600_000, 256)).encoded
        // HKDF-SHA256, sel nul : 32 octets, donc un seul bloc.
        val prk = hmac(ByteArray(32), maitre)
        cle = SecretKeySpec(hmac(prk, domaine("room-aes", 3).toByteArray() + 1), "AES")
    }

    private fun hmac(cle: ByteArray, donnees: ByteArray) =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(cle, "HmacSHA256")) }.doFinal(donnees)

    fun chiffrer(clair: String, contexte: String): String {
        val iv = ByteArray(12).also(hasard::nextBytes)
        return (iv + gcm(Cipher.ENCRYPT_MODE, iv, contexte).doFinal(clair.toByteArray())).base64Url()
    }

    /** null si le message n'a pas été chiffré avec cette clé et pour ce contexte. */
    fun dechiffrer(chiffre: String, contexte: String): String? = runCatching {
        val octets = chiffre.depuisBase64Url()
        String(gcm(Cipher.DECRYPT_MODE, octets.copyOf(12), contexte).doFinal(octets, 12, octets.size - 12))
    }.getOrNull()

    private fun gcm(sens: Int, iv: ByteArray, contexte: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(sens, cle, GCMParameterSpec(128, iv))
        updateAAD(contexte.toByteArray())
    }
}
