package fr.nicolaslinard.trystero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Une salle : les pairs qui l'ont rejointe se relient deux à deux et s'échangent des messages nommés. */
interface Salle {
    fun ecouter(ecouteur: Ecouteur)
    /** Sans effet si ce pair n'est plus relié. */
    fun envoyer(action: String, donnees: JsonElement, pair: String)
    /** Prévient les pairs et ferme tout. */
    fun quitter()

    interface Ecouteur {
        fun arrivee(pair: String) {}
        fun depart(pair: String) {}
        fun message(action: String, donnees: JsonElement, pair: String) {}
    }
}

/**
 * Mise en relation et échanges de Trystero (signal-handler.mjs, room.mjs) :
 *   1. chaque pair annonce son identifiant sur le sujet commun de la salle ;
 *   2. de deux pairs, celui au plus petit identifiant envoie une offre WebRTC chiffrée, l'autre y répond ;
 *   3. une fois le canal ouvert, ils vérifient leurs identités puis se disent prêts.
 *
 * Tout s'exécute dans [scope], à un seul fil.
 */
internal class SalleTrystero(
    private val appId: String,
    private val nom: String,
    private val moi: Identite,
    private val moiUser: Identite,
    private val voies: List<Voie>,
    private val scope: CoroutineScope,
    private val horloge: () -> Long,
    private val creerLien: () -> Lien,
    private val creerCle: suspend () -> CleSalle,
) : Salle, Voie.Ecouteur {

    private class Offre(val lien: Lien, val id: String) {
        var chiffree: String? = null
        var repondue = false
        val candidats = mutableListOf<String>()
        val envois = HashMap<Voie, Job>()
        val voies = LinkedHashSet<Voie>() // voies par lesquelles ce pair s'est annoncé
        var expiration: Job? = null
    }

    private class Reponse(val lien: Lien, val offreId: String, val offre: String) {
        var envoyee = false
        val messages = mutableListOf<String>()
        val candidats = mutableListOf<Signal>()
        val voies = HashMap<Voie, Long>() // dernier envoi
        var expiration: Job? = null
    }

    private class Connexion(val lien: Lien) {
        var verification: Verification? = null
        var pretDistant = false
        var actif = false
        var limite: Job? = null
    }

    private class Pair {
        var offre: Offre? = null
        var reponse: Reponse? = null
        var connexion: Connexion? = null
        val saluts = HashMap<Voie, Long>()
        val libre get() = offre == null && reponse == null && connexion == null
    }

    private val sujets = Sujets(appId, nom)
    private val monSujet = sujets.de(moi.pair)
    private val signataire = Signataire()
    private val pairs = LinkedHashMap<String, Pair>()
    private val annonces = HashMap<Voie, Job>()
    private var cle: CleSalle? = null
    private var ecouteur: Salle.Ecouteur? = null
    private var quittee = false

    init {
        scope.launch {
            val prete = creerCle()
            if (quittee) return@launch
            cle = prete
            for (voie in voies) {
                voie.abonner(monSujet, this@SalleTrystero)
                voie.abonner(sujets.commun, this@SalleTrystero)
                annoncer(voie)
            }
        }
    }

    override fun ecouter(ecouteur: Salle.Ecouteur) {
        this.ecouteur = ecouteur
    }

    override fun envoyer(action: String, donnees: JsonElement, pair: String) {
        pairs[pair]?.connexion?.takeIf { it.actif }?.lien?.envoyer(Trame(action, donnees).ecrire())
    }

    override fun quitter() {
        if (quittee) return
        quittee = true
        ecouteur = null
        annonces.values.forEach(Job::cancel)
        if (cle != null) for (voie in voies) {
            voie.desabonner(monSujet)
            voie.desabonner(sujets.commun)
        }
        val ouverts = pairs.values.mapNotNull { it.connexion?.lien }.filter { it.ouvert }
        ouverts.forEach { it.envoyer(Trame("@_leave", JsonPrimitive("")).ecrire()) }
        for (pair in pairs.values) {
            pair.connexion?.limite?.cancel()
            pair.connexion?.lien?.takeIf { it !in ouverts }?.fermer()
            abandonner(pair)
        }
        pairs.clear()
        scope.launch {
            delay(DEPART_MS) // laisse partir le dernier message
            ouverts.forEach(Lien::fermer)
        }
    }

    // — Annonces et messages des relais —

    override fun ouverte(voie: Voie) = annoncer(voie)

    /** S'annonce tout de suite, puis de moins en moins souvent. */
    private fun annoncer(voie: Voie) {
        annonces.remove(voie)?.cancel()
        if (quittee) return
        annonces[voie] = scope.launch {
            var essai = 0
            while (true) {
                voie.publier(sujets.commun, buildJsonObject { put("peerId", moi.pair); put("nonce", identifiant(8)) }.toString(), signataire)
                delay(ANNONCES_MS.getOrElse(essai++) { ANNONCE_MS })
            }
        }
    }

    override fun message(voie: Voie, sujet: String, contenu: String) {
        if (quittee || contenu.length > 131_072) return
        val m = runCatching { Json.parseToJsonElement(contenu) }.getOrNull() as? JsonObject ?: return
        fun champ(nom: String, max: Int) = (m[nom] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() && it.length <= max }
        val id = champ("peerId", 20)?.takeIf(ID_PAIR::matches) ?: return
        if (id == moi.pair) return
        pairs[id]?.connexion?.let { if (it.lien.ouvert) return else retirer(id, it.lien) }

        val offreId = champ("offerId", 64)?.takeIf(ID_OFFRE::matches)
        val offre = champ("offer", 65_536)
        val reponse = champ("answer", 65_536)
        val candidat = champ("candidate", 4096)
        when {
            listOf("offer", "answer", "candidate").none { it in m } -> surAnnonce(voie, id)
            offreId == null -> {}
            offre != null -> surOffre(voie, id, offre, offreId)
            candidat != null -> surCandidat(id, candidat, offreId)
            reponse != null -> surReponse(id, reponse, offreId)
        }
    }

    /** État d'un pair, créé au besoin ; null si trop de mises en relation sont déjà en cours. */
    private fun pair(id: String): Pair? = pairs[id]
        ?: if (pairs.values.count { it.connexion == null } < EN_COURS_MAX) Pair().also { pairs[id] = it }
        else null

    private fun surAnnonce(voie: Voie, id: String) {
        val pair = pair(id) ?: return
        if (pair.reponse != null || pair.offre?.repondue == true) return
        if (moi.pair > id) {
            // C'est à lui de faire l'offre : il lui suffit de savoir que je suis là.
            val maintenant = horloge()
            if (maintenant - (pair.saluts[voie] ?: -SALUT_MS) >= SALUT_MS) {
                pair.saluts[voie] = maintenant
                voie.publier(sujets.de(id), buildJsonObject { put("peerId", moi.pair) }.toString(), signataire)
            }
            return
        }
        val offre = pair.offre ?: creerOffre(id, pair)
        offre.voies += voie
        envoyerOffre(id, offre, voie)
    }

    private fun creerOffre(id: String, pair: Pair): Offre {
        val offre = Offre(creerLien(), identifiant(12))
        pair.offre = offre
        offre.expiration = apres(OFFRE_MS) { if (pair.offre === offre) { abandonnerOffre(pair); oublier(id, pair) } }
        offre.lien.demarrer(true, EcouteurLien(id, offre.lien) { signal ->
            if (pair.offre !== offre) return@EcouteurLien
            val chiffre = chiffrer(signal, offre.id)
            if (signal.type == "offer") {
                offre.chiffree = chiffre
                offre.voies.toList().forEach { envoyerOffre(id, offre, it) }
            } else {
                offre.candidats += chiffre
                offre.envois.keys.forEach { publier(it, id, offre.id, "candidate", chiffre) }
            }
        })
        return offre
    }

    /** Envoie l'offre par une voie et la répète : un relais peut perdre un message. */
    private fun envoyerOffre(id: String, offre: Offre, voie: Voie) {
        val chiffree = offre.chiffree ?: return
        if (offre.repondue || offre.envois[voie]?.isActive == true) return
        offre.envois[voie] = scope.launch {
            for (pause in REPETITIONS_MS) {
                publier(voie, id, offre.id, "offer", chiffree)
                offre.candidats.forEach { publier(voie, id, offre.id, "candidate", it) }
                delay(pause)
            }
        }
    }

    private fun surOffre(voie: Voie, id: String, chiffree: String, offreId: String) {
        val pair = pair(id) ?: return
        pair.reponse?.let { r ->
            // La même offre, arrivée par un autre relais ou répétée : même réponse.
            if (r.offre == chiffree && r.offreId == offreId && horloge() - (r.voies[voie] ?: -SALUT_MS) >= SALUT_MS) {
                r.voies[voie] = horloge()
                r.messages.forEach { voie.publier(sujets.de(id), it, signataire) }
            }
            return
        }
        if (pair.offre?.repondue == true || (pair.offre != null && moi.pair < id)) return
        val clair = cle?.dechiffrer(chiffree, contexte("offer", id, offreId))
        if (clair == null) return oublier(id, pair)
        abandonnerOffre(pair)

        val reponse = Reponse(creerLien(), offreId, chiffree)
        pair.reponse = reponse
        reponse.voies[voie] = horloge()
        reponse.expiration = apres(REPONSE_MS) { if (pair.reponse === reponse) { abandonner(pair); oublier(id, pair) } }
        reponse.lien.demarrer(false, EcouteurLien(id, reponse.lien) { signal ->
            if (pair.reponse !== reponse) return@EcouteurLien
            if (signal.type == "answer") {
                reponse.envoyee = true
                repondre(id, reponse, signal)
                reponse.candidats.forEach { repondre(id, reponse, it) }
            } else if (reponse.envoyee) repondre(id, reponse, signal)
            else reponse.candidats += signal // l'autre attend d'abord la réponse
        })
        reponse.lien.appliquer(Signal("offer", clair))
    }

    private fun repondre(id: String, reponse: Reponse, signal: Signal) {
        val message = enveloppe(reponse.offreId, signal.type, chiffrer(signal, reponse.offreId))
        reponse.messages += message
        for (voie in reponse.voies.keys.toList()) {
            reponse.voies[voie] = horloge()
            voie.publier(sujets.de(id), message, signataire)
        }
    }

    private fun surReponse(id: String, chiffree: String, offreId: String) {
        val pair = pairs[id] ?: return
        val offre = pair.offre?.takeIf { it.id == offreId && !it.repondue && it.chiffree != null } ?: return
        val clair = cle?.dechiffrer(chiffree, contexte("answer", id, offreId)) ?: return
        offre.repondue = true
        offre.envois.values.forEach(Job::cancel)
        offre.expiration?.cancel()
        offre.expiration = apres(REPONSE_MS) { if (pair.offre === offre) { abandonnerOffre(pair); oublier(id, pair) } }
        offre.lien.appliquer(Signal("answer", clair))
    }

    private fun surCandidat(id: String, chiffre: String, offreId: String) {
        val pair = pairs[id] ?: return
        val lien = pair.offre?.takeIf { it.id == offreId }?.lien ?: pair.reponse?.takeIf { it.offreId == offreId }?.lien ?: return
        val clair = cle?.dechiffrer(chiffre, contexte("candidate", id, offreId)) ?: return
        lien.appliquer(Signal("candidate", clair))
    }

    private fun contexte(type: String, auteur: String, offreId: String) = "$type|$auteur|$offreId"
    private fun chiffrer(signal: Signal, offreId: String) = checkNotNull(cle).chiffrer(signal.sdp, contexte(signal.type, moi.pair, offreId))
    private fun enveloppe(offreId: String, type: String, chiffre: String) =
        buildJsonObject { put("peerId", moi.pair); put("offerId", offreId); put(type, chiffre) }.toString()
    private fun publier(voie: Voie, id: String, offreId: String, type: String, chiffre: String) =
        voie.publier(sujets.de(id), enveloppe(offreId, type, chiffre), signataire)

    private fun apres(delai: Long, action: () -> Unit) = scope.launch {
        delay(delai)
        action()
    }

    private fun abandonnerOffre(pair: Pair) {
        val offre = pair.offre ?: return
        pair.offre = null
        offre.expiration?.cancel()
        offre.envois.values.forEach(Job::cancel)
        if (offre.lien !== pair.connexion?.lien) offre.lien.fermer()
    }

    private fun abandonner(pair: Pair) {
        abandonnerOffre(pair)
        val reponse = pair.reponse ?: return
        pair.reponse = null
        reponse.expiration?.cancel()
        if (reponse.lien !== pair.connexion?.lien) reponse.lien.fermer()
    }

    private fun oublier(id: String, pair: Pair) {
        if (pair.libre) pairs.remove(id, pair)
    }

    // — Liaison ouverte : vérification, puis messages —

    private inner class EcouteurLien(private val id: String, private val lien: Lien, private val negocier: (Signal) -> Unit) : Lien.Ecouteur {
        override fun signal(signal: Signal) {
            val connexion = pairs[id]?.connexion?.takeIf { it.lien === lien } ?: return negocier(signal)
            // Nouveau chemin trouvé après l'ouverture : il passe par la liaison elle-même.
            if (connexion.actif) envoyerInterne(lien, "signal", buildJsonObject { put("type", signal.type); put("sdp", signal.sdp) })
        }

        override fun ouverture() = connecter(id, lien)

        override fun trame(octets: ByteArray) {
            val connexion = pairs[id]?.connexion?.takeIf { it.lien === lien } ?: return
            // Un pair qui ne respecte pas le protocole est coupé, comme le fait Trystero.
            runCatching { Trame.lire(octets)?.let { recevoir(id, connexion, it) } }.onFailure { retirer(id, lien) }
        }

        override fun fermeture() {
            val pair = pairs[id] ?: return
            if (pair.connexion?.lien === lien) return retirer(id, lien)
            if (pair.offre?.lien === lien) abandonnerOffre(pair)
            if (pair.reponse?.lien === lien) abandonner(pair)
            oublier(id, pair)
        }
    }

    private fun connecter(id: String, lien: Lien) {
        val pair = pairs[id]
        if (quittee || pair == null || pair.connexion != null) return lien.fermer()
        val connexion = Connexion(lien)
        pair.connexion = connexion
        abandonner(pair)
        connexion.limite = apres(VERIFICATION_MS) { retirer(id, lien) }
        runCatching {
            connexion.verification = Verification(
                appId, nom, moi, moiUser, id,
                Verification.empreintes(lien.descriptionLocale), Verification.empreintes(lien.descriptionDistante),
            ) { envoyerInterne(lien, "hsdata", it) }.also(Verification::commencer)
        }.onFailure { retirer(id, lien) }
    }

    private fun recevoir(id: String, connexion: Connexion, trame: Trame) {
        when (trame.action) {
            "@_hsdata" -> {
                val verification = checkNotNull(connexion.verification)
                verification.recevoir(trame.contenu)
                if (verification.verifie) {
                    envoyerInterne(connexion.lien, "hsready", JsonPrimitive(""))
                    if (connexion.pretDistant) activer(id, connexion)
                }
            }
            "@_hsready" -> {
                if ((trame.contenu as? JsonObject)?.get("ok") == JsonPrimitive(false)) return retirer(id, connexion.lien)
                connexion.pretDistant = true
                if (connexion.verification?.verifie == true) activer(id, connexion)
            }
            "@_leave" -> retirer(id, connexion.lien)
            "@_signal" -> if (connexion.actif) {
                val m = trame.contenu as? JsonObject ?: return
                // Le site n'échange ni son ni image : seuls de nouveaux chemins peuvent arriver.
                if (m["type"] == JsonPrimitive("candidate")) (m["sdp"] as? JsonPrimitive)?.let { connexion.lien.appliquer(Signal("candidate", it.content)) }
            }
            else -> if (connexion.actif && !trame.action.startsWith("@_")) ecouteur?.message(trame.action, trame.contenu, id)
        }
    }

    private fun activer(id: String, connexion: Connexion) {
        if (connexion.actif) return
        connexion.actif = true
        connexion.limite?.cancel()
        ecouteur?.arrivee(id)
    }

    private fun retirer(id: String, lien: Lien) {
        val pair = pairs[id] ?: return
        val connexion = pair.connexion?.takeIf { it.lien === lien } ?: return
        pair.connexion = null
        connexion.limite?.cancel()
        lien.fermer()
        oublier(id, pair)
        if (connexion.actif) ecouteur?.depart(id)
        voies.forEach(::annoncer) // pour que ce pair, ou son remplaçant, me retrouve vite
    }

    private fun envoyerInterne(lien: Lien, action: String, donnees: JsonElement) = lien.envoyer(Trame("@_$action", donnees).ecrire())

    private companion object {
        val ID_PAIR = Regex("[0-9A-Za-z]{20}")
        val ID_OFFRE = Regex("[\\w.~:!-]{1,64}")
        val ANNONCES_MS = listOf(233L, 533L, 1333L, 5333L)
        const val ANNONCE_MS = 60_000L
        val REPETITIONS_MS = listOf(2000L, 4800L, 4800L)
        const val SALUT_MS = 1000L
        const val OFFRE_MS = 57_333L
        const val REPONSE_MS = 23_333L
        const val VERIFICATION_MS = 10_000L
        const val DEPART_MS = 50L
        const val EN_COURS_MAX = 64
    }
}
