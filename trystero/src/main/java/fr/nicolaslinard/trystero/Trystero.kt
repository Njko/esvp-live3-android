package fr.nicolaslinard.trystero

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Accès pair-à-pair compatible avec Trystero 0.27 (stratégie Nostr, identité « none »).
 * [scope] doit s'exécuter dans un seul fil ; tous les appels et tous les écouteurs s'y font.
 */
class Trystero(
    contexte: Context,
    private val appId: String,
    private val motDePasse: String,
    relais: List<String>,
    private val turn: List<ServeurTurn>,
    client: OkHttpClient,
    private val scope: CoroutineScope,
) {
    // Quand un groupe arrive, ces calculs ne doivent pas prendre tout le processeur à l'écran et au réseau.
    private val calcul = Dispatchers.Default.limitedParallelism(2)
    private val moteur = MoteurWebRtc.obtenir(contexte)
    private val moi = Identite()
    private val moiUser = Identite()
    private val _joignable = MutableStateFlow(false)
    /** Vrai tant qu'un relais au moins répond. Sans relais, les pairs déjà reliés le restent, mais personne n'entre. */
    val joignable: StateFlow<Boolean> = _joignable.asStateFlow()
    private val relais: List<Relais> = relais.map { Relais(it, client, scope, ::compter) }

    fun rejoindre(salle: String): Salle = SalleTrystero(
        appId, salle, moi, moiUser, relais, scope, System::currentTimeMillis,
        creerLien = { LienWebRtc(moteur, turn, scope) },
        creerCle = { withContext(calcul) { CleSalle(motDePasse, appId, salle) } },
    )

    private fun compter() { _joignable.value = relais.any { it.ouvert } }

    /** À appeler quand le réseau ou l'app revient : n'attend pas le prochain essai. */
    fun reveiller() = relais.forEach(Relais::reveiller)

    /** Ferme les relais ; quitter d'abord les salles. */
    fun fermer() = relais.forEach(Relais::fermer)
}
