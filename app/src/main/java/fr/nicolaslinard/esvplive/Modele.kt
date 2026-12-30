package fr.nicolaslinard.esvplive

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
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

/** Ce qui survit à l'écran : la séance ouverte, et les sessions gardées sur l'appareil. */
class Modele(app: Application, private val memoire: SavedStateHandle) : AndroidViewModel(app) {
    private val stockage = Stockage(File(app.filesDir, "sessions"))

    private val _seance = MutableStateFlow<Seance?>(null)
    /** null : accueil. */
    val seance: StateFlow<Seance?> = _seance.asStateFlow()

    private val _sessions = MutableStateFlow(stockage.sessions())
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()

    private val reseau = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { viewModelScope.launch { reveiller() } }
    }

    init {
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(reseau)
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
    }
}
