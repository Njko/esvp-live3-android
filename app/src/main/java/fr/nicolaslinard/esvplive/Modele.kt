package fr.nicolaslinard.esvplive

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import fr.nicolaslinard.esvplive.Adresses.Lien
import fr.nicolaslinard.esvplive.session.Liaison
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Profil
import fr.nicolaslinard.esvplive.session.Seance
import fr.nicolaslinard.esvplive.session.SeanceAnimateur
import fr.nicolaslinard.esvplive.session.SeanceParticipant
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.Stockage
import fr.nicolaslinard.esvplive.session.nouveauCode
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Écrans hors séance. */
enum class Page { ACCUEIL, LECTEUR, ESVP, HUMEUR, LICENCES }

/** Question à poser avant de continuer. */
sealed interface Demande {
    /** Quitter l'animation, puis suivre [ensuite] s'il y a lieu. */
    data class Quitter(val ensuite: Lien? = null) : Demande
    data class Ailleurs(val lien: Lien.AutreServeur) : Demande
}

/** Ce qui survit à l'écran : la séance ouverte, et les sessions gardées sur l'appareil. */
class Modele(app: Application, private val memoire: SavedStateHandle) : AndroidViewModel(app) {
    private val stockage = Stockage(File(app.filesDir, "sessions"))

    private val _seance = MutableStateFlow<Seance?>(null)
    /** null : accueil. */
    val seance: StateFlow<Seance?> = _seance.asStateFlow()

    private val _sessions = MutableStateFlow(stockage.sessions())
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()

    val page: StateFlow<Page> = memoire.getStateFlow(PAGE, Page.ACCUEIL)

    private val _demande = MutableStateFlow<Demande?>(null)
    val demande: StateFlow<Demande?> = _demande.asStateFlow()

    private val _enLigne = MutableStateFlow(true)
    val enLigne: StateFlow<Boolean> = _enLigne.asStateFlow()
    private var quitteeA = 0L

    private val reseau = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { viewModelScope.launch { _enLigne.value = true; reveiller() } }
        override fun onLost(network: Network) { _enLigne.value = false }
    }

    init {
        app.getSystemService(ConnectivityManager::class.java).run {
            _enLigne.value = activeNetwork != null
            registerDefaultNetworkCallback(reseau)
        }
        // Android a pu arrêter l'app en arrière-plan : on rouvre la séance qu'il a interrompue.
        memoire.get<String>(ANIMER)?.let(::animer)
        memoire.get<String>(VOTER)?.let(::voter)
    }

    /** Faux si l'appareil refuse d'enregistrer la session. */
    fun creer(nom: String, outil: Outil): Boolean {
        val code = generateSequence(::nouveauCode).first { stockage.session(it) == null }
        if (!stockage.sauver(Session(code, nom, outil))) return false
        animer(code)
        return true
    }

    fun animer(code: String) {
        if ((_seance.value as? SeanceAnimateur)?.code == code) return
        val session = stockage.session(code) ?: return
        ouvrir(SeanceAnimateur(session, stockage, viewModelScope) { liaison(code) })
    }

    fun voter(code: String) {
        if ((_seance.value as? SeanceParticipant)?.code == code) return
        ouvrir(SeanceParticipant(stockage.profil(code) ?: Profil(code), stockage, viewModelScope) { liaison(code) })
    }

    fun accueil() = ouvrir(null)

    fun aller(page: Page) { memoire[PAGE] = page }

    /** Bouton ou geste retour. Quitter l'animation arrête l'arrivée des votes : on demande d'abord. */
    fun reculer() {
        when (_seance.value) {
            is SeanceAnimateur -> _demande.value = Demande.Quitter()
            is SeanceParticipant -> accueil()
            null -> aller(Page.ACCUEIL)
        }
    }

    fun renoncer() { _demande.value = null }

    fun confirmer() {
        val quitter = _demande.value as? Demande.Quitter ?: return
        _demande.value = null
        accueil()
        quitter.ensuite?.let(::suivre)
    }

    /** Lien ouvert depuis Android, ou QR code lu. */
    fun suivre(lien: Lien) {
        val animee = _seance.value as? SeanceAnimateur
        when {
            lien is Lien.AutreServeur -> _demande.value = Demande.Ailleurs(lien)
            lien == Lien.Inconnu -> {}
            animee != null -> _demande.value = Demande.Quitter(lien)
            lien is Lien.Session -> voter(lien.code)
            lien is Lien.Creation -> { accueil(); aller(if (lien.outil == Outil.ESVP) Page.ESVP else Page.HUMEUR) }
        }
    }

    /** Réessaie d'ouvrir une séance dont la liaison n'a pas démarré. */
    fun rouvrir() {
        val s = _seance.value ?: return
        accueil()
        if (s is SeanceAnimateur) animer(s.code) else voter(s.code)
    }

    /** L'app revient à l'écran. Android a pu geler ses connexions : après une longue absence, on repart de neuf. */
    fun revenir() { if (quitteeA > 0 && System.currentTimeMillis() - quitteeA > ABSENCE_MS) reveiller(); quitteeA = 0 }
    fun partir() { quitteeA = System.currentTimeMillis() }

    /** [fin] reçoit faux si l'effacement a échoué. */
    fun supprimer(seance: SeanceAnimateur, fin: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val efface = seance.supprimer()
            if (_seance.value === seance) accueil()
            fin(efface)
        }
    }

    fun reveiller() = _seance.value?.reveiller()

    private suspend fun liaison(code: String) = Liaison.ouvrir(getApplication(), code, viewModelScope)

    private fun ouvrir(nouvelle: Seance?) {
        _seance.value?.fermer()
        memoire[ANIMER] = (nouvelle as? SeanceAnimateur)?.code
        memoire[VOTER] = (nouvelle as? SeanceParticipant)?.code
        if (nouvelle != null) aller(Page.ACCUEIL)
        _seance.value = nouvelle
        _sessions.value = stockage.sessions()
    }

    override fun onCleared() {
        getApplication<Application>().getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(reseau)
        _seance.value?.fermer()
    }

    private companion object {
        const val ANIMER = "animer"
        const val VOTER = "voter"
        const val PAGE = "page"
        const val ABSENCE_MS = 10_000L
    }
}
