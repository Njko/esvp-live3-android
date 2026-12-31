package fr.nicolaslinard.esvplive.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Session ouverte sur cet appareil. Elle s'affiche tout de suite avec ce que l'appareil a gardé, pendant que la
 * liaison s'ouvre, et vit plus longtemps que l'écran : tourner ou plier l'appareil ne la coupe pas.
 */
sealed class Seance(val code: String, private val scope: CoroutineScope, private val ouvrir: suspend () -> Liaison) {
    private var liaison: Liaison? = null
    private var fermee = false
    private var guet: Job? = null

    private val _isolee = MutableStateFlow(false)
    /** Aucun relais ne répond depuis un moment : personne ne peut entrer. Une coupure de quelques secondes ne compte pas. */
    val isolee: StateFlow<Boolean> = _isolee.asStateFlow()

    /** À appeler une fois la classe fille prête. */
    protected fun demarrer() {
        scope.launch {
            try {
                val ouverte = ouvrir()
                if (fermee) return@launch ouverte.fermer()
                liaison = ouverte
                relier(ouverte)
                guet = scope.launch {
                    ouverte.joignable.collectLatest { joignable ->
                        if (!joignable) delay(ISOLEE_MS)
                        _isolee.value = !joignable
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                echouer()
            }
        }
    }

    protected abstract fun relier(liaison: Liaison)
    protected abstract fun echouer()
    protected abstract fun quitter()

    /** Le réseau ou l'app revient. */
    fun reveiller() = liaison?.reveiller?.invoke()

    fun fermer() {
        if (fermee) return
        fermee = true
        guet?.cancel()
        quitter()
        liaison?.fermer?.invoke()
    }

    companion object {
        const val ISOLEE_MS = 15_000L // une coupure de 5 s peut faire manquer la première reprise ; la suivante vient vers 10 s
    }
}

class SeanceAnimateur(
    depart: Session, private val stockage: Stockage, private val scope: CoroutineScope, ouvrir: suspend () -> Liaison,
) : Seance(depart.code, scope, ouvrir) {
    /** [relies] : null tant que la liaison n'est pas ouverte. */
    data class Etat(val session: Session, val relies: Int? = null, val echecSauvegarde: Boolean = false, val echecLiaison: Boolean = false)

    private val _etat = MutableStateFlow(Etat(depart))
    val etat: StateFlow<Etat> = _etat.asStateFlow()
    private var animateur: Animateur? = null

    init { demarrer() }

    override fun relier(liaison: Liaison) {
        val a = Animateur(liaison.rejoindre, _etat.value.session, stockage::sauver)
        animateur = a
        scope.launch { a.etat.collect { _etat.value = Etat(it.session, it.relies, it.echecSauvegarde) } }
    }

    override fun echouer() { _etat.value = _etat.value.copy(echecLiaison = true) }
    override fun quitter() { animateur?.fermer() }

    /** Prévient les participants reliés, ferme, puis efface. Faux si l'effacement a échoué. */
    suspend fun supprimer(): Boolean {
        animateur?.supprimer()
        fermer()
        return stockage.effacer(_etat.value.session)
    }
}

class SeanceParticipant(
    depart: Profil, private val stockage: Stockage, private val scope: CoroutineScope, ouvrir: suspend () -> Liaison,
) : Seance(depart.code, scope, ouvrir) {
    data class Etat(val profil: Profil, val statut: Participant.Statut = Participant.Statut.RECHERCHE, val echecLiaison: Boolean = false)

    private val _etat = MutableStateFlow(Etat(depart))
    val etat: StateFlow<Etat> = _etat.asStateFlow()
    private var participant: Participant? = null

    init {
        stockage.sauver(depart) // le jeton d'abord : revenir après un arrêt ne compte pas deux fois
        demarrer()
    }

    override fun relier(liaison: Liaison) {
        val p = Participant(liaison.rejoindre, _etat.value.profil, { stockage.sauver(it) }, scope)
        participant = p
        scope.launch { p.etat.collect { _etat.value = Etat(it.profil, it.statut) } }
    }

    fun voter(choix: String) {
        if (choix == _etat.value.profil.envoye?.choix) return
        participant?.let { return it.voter(choix) }
        // La liaison s'ouvre encore : elle enverra ce vote.
        val profil = _etat.value.profil.voter(choix)
        stockage.sauver(profil)
        _etat.value = _etat.value.copy(profil = profil)
    }

    override fun echouer() { _etat.value = _etat.value.copy(echecLiaison = true) }
    override fun quitter() { participant?.fermer() }
}
