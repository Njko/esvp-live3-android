package fr.nicolaslinard.trystero

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

// Formats d'identity.mjs : clés P-256 écrites « x.y », signatures de 64 octets (r puis s, s bas).

/** Clé jetable, renouvelée à chaque ouverture : elle ne permet pas de suivre un appareil d'une session à l'autre. */
internal class Identite {
    private val cles = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    val cle: String = (cles.public as ECPublicKey).w.let { "${it.affineX.sur32().base64Url()}.${it.affineY.sur32().base64Url()}" }
    val pair = idPair(cle)
    val user = idUser(cle)

    fun signer(message: ByteArray): String {
        val der = Signature.getInstance("SHA256withECDSA").run {
            initSign(cles.private)
            update(message)
            sign()
        }
        // DER : 30 long 02 longR r 02 longS s
        val longR = der[3].toInt()
        val r = BigInteger(der.copyOfRange(4, 4 + longR))
        val s = BigInteger(der.copyOfRange(6 + longR, der.size))
        return (r.sur32() + (if (s > MOITIE) ORDRE - s else s).sur32()).base64Url()
    }

    companion object {
        private val ORDRE = BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16)
        private val MOITIE = ORDRE.shiftRight(1)
        private val courbe by lazy {
            AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java)
        }

        fun idPair(cle: String) = base62(sha256("${domaine("pid", 1)}:$cle"), 20)
        fun idUser(cle: String) = base62(sha256("${domaine("uid", 1)}:$cle"), 22)

        fun verifier(cle: String, message: ByteArray, signature: String): Boolean = runCatching {
            val octets = signature.depuisBase64Url()
            require(octets.size == 64)
            val r = BigInteger(1, octets.copyOf(32))
            val s = BigInteger(1, octets.copyOfRange(32, 64))
            require(r.signum() > 0 && r < ORDRE && s.signum() > 0 && s <= MOITIE)
            val corps = der(r) + der(s)
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(lire(cle))
                update(message)
                verify(byteArrayOf(0x30, corps.size.toByte()) + corps)
            }
        }.getOrDefault(false)

        private fun der(n: BigInteger) = n.toByteArray().let { byteArrayOf(2, it.size.toByte()) + it }

        private fun lire(cle: String): PublicKey {
            require(cle.length == 87 && cle[43] == '.')
            val (x, y) = cle.split('.').map { BigInteger(1, it.depuisBase64Url()) }
            return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), courbe))
        }

        private fun BigInteger.sur32(): ByteArray {
            val brut = toByteArray()
            return ByteArray(32).also { brut.copyInto(it, maxOf(0, 32 - brut.size), maxOf(0, brut.size - 32)) }
        }
    }
}
