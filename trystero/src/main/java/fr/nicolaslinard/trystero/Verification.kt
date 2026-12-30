package fr.nicolaslinard.trystero

import java.util.UUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Vérification d'identité à l'ouverture d'un canal (handshake.mjs) : chaque pair signe les empreintes DTLS des
 * deux côtés, ce qui écarte un intermédiaire. Le plus petit identifiant envoie 1, l'autre 2, le premier 3.
 */
internal class Verification(
    private val appId: String,
    private val salle: String,
    private val moi: Identite,
    private val moiUser: Identite,
    private val pair: String,
    private val miennes: List<String>,
    private val siennes: List<String>,
    private val envoyer: (JsonElement) -> Unit,
) {
    private val initie = moi.pair < pair
    private val monAlea = UUID.randomUUID().toString()
    private var transcription = ByteArray(0)
    private var clePair = ""
    private var cleUser = ""
    var verifie = false
        private set

    init {
        require(miennes.isNotEmpty() && siennes.isNotEmpty()) { "empreinte DTLS absente" }
    }

    fun commencer() {
        if (initie) envoyer(annonce(1))
    }

    /** Traite un message ; lève une exception s'il est invalide, et il faut alors couper la liaison. */
    fun recevoir(message: JsonElement) {
        val m = message as JsonObject
        val etape = (m[ETAPE] as? JsonPrimitive)?.contentOrNull
        when {
            verifie -> error("message en trop")
            initie -> {
                require(etape == "2")
                lireAnnonce(m)
                verifierSignatures(m)
                envoyer(JsonObject(mapOf(ETAPE to JsonPrimitive(3)) + signatures()))
                verifie = true
            }
            clePair.isEmpty() -> {
                require(etape == "1")
                lireAnnonce(m)
                envoyer(JsonObject(annonce(2) + signatures()))
            }
            else -> {
                require(etape == "3")
                verifierSignatures(m)
                verifie = true
            }
        }
    }

    private fun annonce(etape: Int) = buildJsonObject {
        put(ETAPE, etape)
        put("n", monAlea)
        put("dtls", JsonArray(miennes.map(::JsonPrimitive)))
        put("uid", moiUser.user)
        put("pk", moi.cle)
        put("uk", moiUser.cle)
    }

    private fun lireAnnonce(m: JsonObject) {
        val alea = m.texte("n")
        val user = m.texte("uid")
        clePair = m.texte("pk")
        cleUser = m.texte("uk")
        require(alea.length >= 16)
        require((m["dtls"] as JsonArray).map { (it as JsonPrimitive).content } == siennes) { "empreintes DTLS différentes" }
        require(Identite.idPair(clePair) == pair && Identite.idUser(cleUser) == user) { "identité fausse" }
        val a = listOf(moi.pair, monAlea, miennes, moiUser.user)
        val b = listOf(pair, alea, siennes, user)
        val (un, deux) = if (initie) a to b else b to a
        transcription = transcrire(appId, salle, un, deux)
    }

    private fun signatures() = mapOf(
        "ps" to JsonPrimitive(moi.signer(transcription)),
        "us" to JsonPrimitive(moiUser.signer(transcription)),
    )

    private fun verifierSignatures(m: JsonObject) = require(
        Identite.verifier(clePair, transcription, m.texte("ps")) && Identite.verifier(cleUser, transcription, m.texte("us"))
    ) { "signature fausse" }

    private fun JsonObject.texte(cle: String) = (getValue(cle) as JsonPrimitive).also { require(it.isString) }.content

    companion object {
        private const val ETAPE = "__trystero_id"
        private val EMPREINTE = Regex("^a=fingerprint:([^\\r\\n]+)", RegexOption.MULTILINE)

        fun empreintes(sdp: String?) =
            EMPREINTE.findAll(sdp.orEmpty()).map { it.groupValues[1].trim().lowercase() }.distinct().sorted().toList()

        /** Chaque côté : identifiant, aléa, empreintes, identifiant d'utilisateur. */
        fun transcrire(appId: String, salle: String, un: List<Any>, deux: List<Any>) =
            liste(domaine("id-hs", 2), appId, salle, *un.zip(deux).flatMap { it.toList() }.toTypedArray()).toByteArray()
    }
}
