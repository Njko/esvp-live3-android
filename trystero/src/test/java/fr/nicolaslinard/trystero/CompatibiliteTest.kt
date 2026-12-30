package fr.nicolaslinard.trystero

import fr.acinq.secp256k1.Secp256k1
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vecteurs produits par Trystero lui-même : outils/vecteurs-trystero.mjs. */
class CompatibiliteTest {
    private val v = Json.parseToJsonElement(javaClass.getResource("/vecteurs.json")!!.readText()).jsonObject
    private fun JsonElement.t(cle: String) = jsonObject.getValue(cle).jsonPrimitive.content
    private val appId = v.t("appId")
    private val salle = v.t("salle")
    private fun octets(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun sujets() {
        val sujets = Sujets(appId, salle)
        assertEquals(v.t("sujet"), sujets.commun)
        assertEquals(v.t("sujetPair"), sujets.de(v.getValue("chiffrement").t("pair")))
        assertEquals(v.getValue("genre").jsonPrimitive.int, Signataire.genre(sujets.commun))
    }

    @Test fun chiffrement() {
        val c = v.getValue("chiffrement")
        val cle = CleSalle(v.t("code"), appId, salle)
        val contexte = "offer|${c.t("pair")}|${c.t("offerId")}"
        assertEquals(c.t("clair"), cle.dechiffrer(c.t("chiffre"), contexte))
        assertNull(cle.dechiffrer(c.t("chiffre"), "answer|${c.t("pair")}|${c.t("offerId")}"))
        assertEquals("aller-retour é", cle.dechiffrer(cle.chiffrer("aller-retour é", "x"), "x"))
    }

    @Test fun evenements() {
        val e = v.getValue("evenement").jsonObject
        val id = Signataire.empreinte(e.t("pubkey"), e.getValue("created_at").jsonPrimitive.long, e.getValue("kind").jsonPrimitive.int, v.t("sujet"), e.t("content"))
        assertEquals(e.t("id"), Signataire.hex(id))
        assertTrue(Secp256k1.verifySchnorr(octets(e.t("sig")), id, octets(e.t("pubkey"))))

        val mien = Json.parseToJsonElement(Signataire().evenement(v.t("sujet"), "{}", 1L)).jsonArray[1]
        assertTrue(Secp256k1.verifySchnorr(octets(mien.t("sig")), octets(mien.t("id")), octets(mien.t("pubkey"))))
    }

    @Test fun identites() {
        for (i in v.getValue("identites").jsonArray) {
            assertEquals(i.t("pair"), Identite.idPair(i.t("clePair")))
            assertEquals(i.t("user"), Identite.idUser(i.t("cleUser")))
        }
        repeat(50) { // longueurs variables de r et s en DER
            val moi = Identite()
            val message = "message $it".toByteArray()
            assertTrue(Identite.verifier(moi.cle, message, moi.signer(message)))
            assertFalse(Identite.verifier(moi.cle, "autre".toByteArray(), moi.signer(message)))
        }
    }

    @Test fun signaturesDeTrystero() {
        val verif = v.getValue("verification").jsonObject
        val (un, deux, trois) = verif.getValue("messages").jsonArray.map { it.jsonObject }
        val (idUn, idDeux) = v.getValue("identites").jsonArray.map { it.t("pair") }
        fun cote(id: String, m: JsonObject) = listOf(id, m.t("n"), m.getValue("dtls").jsonArray.map { it.jsonPrimitive.content }, m.t("uid"))
        val transcription = Verification.transcrire(appId, salle, cote(idUn, un), cote(idDeux, deux))
        assertTrue(Identite.verifier(deux.t("pk"), transcription, deux.t("ps")))
        assertTrue(Identite.verifier(deux.t("uk"), transcription, deux.t("us")))
        assertTrue(Identite.verifier(un.t("pk"), transcription, trois.t("ps")))
        assertTrue(Identite.verifier(un.t("uk"), transcription, trois.t("us")))
        assertEquals(listOf("sha-256 aa:bb:01"), Verification.empreintes(verif.getValue("sdp").jsonArray[0].jsonPrimitive.content))
    }

    @Test fun verificationCompleteEtFalsifiee() {
        fun jouer(empreinteVue: String): Pair<Verification, Verification> {
            val (a, b) = Identite() to Identite()
            val file = ArrayDeque<() -> Unit>()
            lateinit var va: Verification
            lateinit var vb: Verification
            va = Verification(appId, salle, a, Identite(), b.pair, listOf("a"), listOf("b")) { m -> file += { vb.recevoir(m) } }
            vb = Verification(appId, salle, b, Identite(), a.pair, listOf("b"), listOf(empreinteVue)) { m -> file += { va.recevoir(m) } }
            va.commencer(); vb.commencer()
            while (file.isNotEmpty()) file.removeFirst()()
            return va to vb
        }
        jouer("a").let { (a, b) -> assertTrue(a.verifie && b.verifie) }
        assertThrows(IllegalArgumentException::class.java) { jouer("intermédiaire") }
    }

    @Test fun trames() {
        val (etat, pret) = v.getValue("trames").jsonArray.map { octets(it.jsonPrimitive.content) }
        val lue = Trame.lire(etat)!!
        assertEquals("etat", lue.action)
        assertEquals("Rétro d’équipe", lue.contenu.t("nom"))
        assertArrayEquals(etat, lue.ecrire())
        assertArrayEquals(pret, Trame("@_hsready", JsonPrimitive("")).ecrire())
        assertThrows(IllegalArgumentException::class.java) { Trame.lire(byteArrayOf(2, 0)) }
        assertThrows(IllegalArgumentException::class.java) { Trame.lire(etat.copyOf(20)) }
        assertThrows(Exception::class.java) { Trame.lire(etat.copyOf(etat.size - 1)) }
    }

    @Test fun pbkdf2CommeLaBibliothequeStandard() {
        for ((mdp, tours) in listOf("K7PX4M" to 1, "K7PX4M" to 1000, "x".repeat(100) to 37)) assertArrayEquals(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(javax.crypto.spec.PBEKeySpec(mdp.toCharArray(), sha256(mdp), tours, 256)).encoded,
            CleSalle.pbkdf2(mdp, sha256(mdp), tours),
        )
    }
}
