package fr.nicolaslinard.esvplive.session

import fr.nicolaslinard.trystero.Salle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Côté animateur (js/liaison-p2p.js, animer) : tient la session et enregistre chaque vote avant de l'accuser.
 *   1. Dans la salle « accueil », il envoie « invitation » à chaque arrivant, qui répond « bonjour » avec son jeton.
 *   2. Il lui donne une salle à lui (« place ») et l'y attend ; le téléphone y revient seul après une coupure.
 *   3. Dans cette salle : « etat », puis « vote » et son accusé « recu ».
 */
class Animateur(
    private val rejoindre: (String) -> Salle,
    depart: Session,
    private val sauver: (Session) -> Boolean,
    private val max: Int = PARTICIPANTS_MAX,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    data class Etat(val session: Session, val relies: Int = 0, val echecSauvegarde: Boolean = false)

    private class Place(val salle: Salle) {
        val pairs = mutableSetOf<String>()
    }

    private val _etat = MutableStateFlow(Etat(depart))
    val etat: StateFlow<Etat> = _etat.asStateFlow()

    private var session = depart
    private val places = LinkedHashMap<String, Place>()
    private var ferme = false
    private val accueil = rejoindre("accueil")

    init {
        accueil.ecouter(object : Salle.Ecouteur {
            override fun arrivee(pair: String) = accueil.envoyer("invitation", infos(), pair)
            override fun message(action: String, donnees: JsonElement, pair: String) {
                if (action == "bonjour") accueillir(donnees, pair)
            }
        })
        depart.participants.forEach { ouvrir(it.jeton, it.salle) }
    }

    private fun infos() = buildJsonObject {
        put("hote", session.hote)
        put("nom", session.nom)
        put("outil", session.outil.cle)
    }

    private fun accueillir(donnees: JsonElement, pair: String) {
        val jeton = lireJeton((donnees as? JsonObject)?.get("jeton")) ?: return
        if (ferme) return
        var inscrit = session.participants.find { it.jeton == jeton }
        if (inscrit == null) {
            if (session.participants.size >= max) {
                return accueil.envoyer("place", buildJsonObject { put("hote", session.hote); put("plein", true) }, pair)
            }
            inscrit = Inscrit(jeton, nouveauJeton())
            changer(session.copy(participants = session.participants + inscrit))
        }
        ouvrir(jeton, inscrit.salle)
        accueil.envoyer("place", buildJsonObject { put("hote", session.hote); put("salle", inscrit.salle) }, pair)
    }

    private fun ouvrir(jeton: String, nom: String) {
        if (nom in places) return
        val place = Place(rejoindre(nom))
        places[nom] = place
        place.salle.ecouter(object : Salle.Ecouteur {
            override fun arrivee(pair: String) {
                place.pairs += pair
                place.salle.envoyer("etat", infos(), pair)
                publier()
            }
            override fun depart(pair: String) {
                place.pairs -= pair
                publier()
            }
            override fun message(action: String, donnees: JsonElement, pair: String) {
                if (action == "vote") noter(jeton, donnees, place.salle, pair)
            }
        })
    }

    private fun noter(jeton: String, donnees: JsonElement, salle: Salle, pair: String) {
        val message = donnees as? JsonObject ?: return
        val choix = session.outil.depuisJson(message["choix"]) ?: return
        if (ferme) return
        if (session.participants.first { it.jeton == jeton }.vote != choix) {
            var suite = session.copy(participants = session.participants.map { if (it.jeton == jeton) it.copy(vote = choix) else it })
            if (suite.outil == Outil.HUMEUR) suite = suite.copy(historique = suite.historique + Changement(maintenant(), suite.totaux))
            changer(suite)
        }
        val n = message["n"] as? JsonPrimitive ?: return
        salle.envoyer("recu", buildJsonObject { put("n", n) }, pair)
    }

    private fun changer(nouvelle: Session) {
        session = nouvelle
        val enregistre = sauver(nouvelle)
        _etat.value = _etat.value.copy(session = nouvelle, echecSauvegarde = !enregistre)
    }

    private fun publier() {
        _etat.value = _etat.value.copy(relies = places.values.count { it.pairs.isNotEmpty() })
    }

    fun fermer() {
        ferme = true
        accueil.quitter()
        places.values.forEach { it.salle.quitter() }
    }

    /** Prévient les téléphones reliés que la session est finie, puis ferme tout. */
    suspend fun supprimer() {
        ferme = true
        val fin = buildJsonObject { put("hote", session.hote); put("fin", true) }
        for (place in places.values) place.pairs.forEach { place.salle.envoyer("etat", fin, it) }
        delay(300) // laisse partir les derniers messages
        fermer()
    }
}
