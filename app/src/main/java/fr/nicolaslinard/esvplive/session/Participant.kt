package fr.nicolaslinard.esvplive.session

import fr.nicolaslinard.trystero.Salle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * Côté participant (js/liaison-p2p.js, participer). Le jeton et le vote ne vont qu'à l'animateur qui a invité en
 * premier. Un vote non accusé repart à chaque retour de l'animateur, et régulièrement.
 */
class Participant(
    private val rejoindre: (String) -> Salle,
    depart: Profil,
    private val sauver: (Profil) -> Unit,
    scope: CoroutineScope,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    enum class Statut { RECHERCHE, RELIE, ABSENT, PLEIN, FINIE }
    data class Etat(val profil: Profil, val statut: Statut = Statut.RECHERCHE)

    private val _etat = MutableStateFlow(Etat(depart))
    val etat: StateFlow<Etat> = _etat.asStateFlow()

    private var profil = depart
    private var salle: Salle? = null
    private var pairHote: String? = null
    private var ferme = false
    private val renvois = scope.launch {
        while (true) {
            delay(RENVOI_MS)
            envoyerVote()
        }
    }

    init {
        if (depart.salle != null) allerSalle(depart.salle) else allerAccueil()
    }

    fun voter(choix: String) {
        changer(profil.voter(choix))
        envoyerVote()
    }

    fun fermer() {
        ferme = true
        renvois.cancel()
        quitter()
    }

    private fun changer(nouveau: Profil, statut: Statut = _etat.value.statut) {
        if (nouveau != profil) sauver(nouveau)
        profil = nouveau
        _etat.value = Etat(nouveau, statut)
    }

    private fun envoyerVote() {
        val envoi = profil.envoye ?: return
        if (profil.enAttente) pairHote?.let {
            salle?.envoyer("vote", buildJsonObject { put("choix", profil.outil.versJson(envoi.choix)); put("n", envoi.n) }, it)
        }
    }

    private fun quitter() {
        salle?.quitter()
        salle = null
        pairHote = null
    }

    /** Écoute une salle tant qu'on ne l'a pas quittée. */
    private fun entrer(nom: String, surDepart: (String) -> Unit = {}, surMessage: (String, JsonObject, String) -> Unit) {
        val ouverte = rejoindre(nom)
        salle = ouverte
        ouverte.ecouter(object : Salle.Ecouteur {
            override fun depart(pair: String) {
                if (!ferme && salle === ouverte) surDepart(pair)
            }
            override fun message(action: String, donnees: JsonElement, pair: String) {
                if (!ferme && salle === ouverte && donnees is JsonObject) surMessage(action, donnees, pair)
            }
        })
    }

    private fun hote(m: JsonObject) = lireJeton(m["hote"])?.takeIf { profil.hote == null || profil.hote == it }

    private fun lireInfos(m: JsonObject) = profil.copy(
        nom = nettoyerNom((m["nom"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()),
        outil = Outil.lire(m["outil"]),
    )

    private fun allerAccueil() = entrer("accueil") { action, m, pair ->
        val hote = hote(m) ?: return@entrer
        when (action) {
            "invitation" -> {
                changer(lireInfos(m).copy(hote = hote))
                salle?.envoyer("bonjour", buildJsonObject { put("jeton", profil.jeton) }, pair)
            }
            "place" -> if (profil.hote != null) {
                if ((m["plein"] as? JsonPrimitive)?.booleanOrNull == true) {
                    quitter()
                    changer(profil, Statut.PLEIN)
                } else lireJeton(m["salle"])?.let {
                    changer(profil.copy(salle = it))
                    quitter()
                    allerSalle(it)
                }
            }
        }
    }

    private fun allerSalle(nom: String) = entrer(nom, surDepart = { pair ->
        if (pair == pairHote) {
            pairHote = null
            changer(profil, Statut.ABSENT)
        }
    }) { action, m, pair ->
        when (action) {
            "etat" -> if (hote(m) != null) {
                if ((m["fin"] as? JsonPrimitive)?.booleanOrNull == true) {
                    quitter()
                    changer(profil, Statut.FINIE)
                } else {
                    pairHote = pair
                    changer(lireInfos(m), Statut.RELIE)
                    envoyerVote()
                }
            }
            "recu" -> if (pair == pairHote && profil.enAttente && (m["n"] as? JsonPrimitive)?.intOrNull == profil.envoye?.n) {
                changer(profil.copy(recu = profil.envoye, recuA = maintenant()))
            }
        }
    }

    private companion object {
        const val RENVOI_MS = 5000L
    }
}
