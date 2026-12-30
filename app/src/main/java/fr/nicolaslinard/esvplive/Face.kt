@file:OptIn(ExperimentalWindowApi::class)

package fr.nicolaslinard.esvplive

import android.app.Presentation
import android.content.Context
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Binder
import android.view.Display
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.window.area.WindowAreaCapability
import androidx.window.area.WindowAreaController
import androidx.window.area.WindowAreaInfo
import androidx.window.area.WindowAreaPresentationSessionCallback
import androidx.window.area.WindowAreaSessionPresenter
import androidx.window.core.ExperimentalWindowApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Un deuxième écran que le groupe peut regarder. [ouvrir] rend de quoi le fermer ; tout passe par le fil principal. */
interface Sortie {
    val disponible: Flow<Boolean>
    /** À ouvrir dès qu'elle apparaît, sans attendre un appui. */
    val aussitot: Boolean get() = false
    fun ouvrir(ouverte: () -> Unit, finie: (Throwable?) -> Unit): () -> Unit
}

/**
 * « Face au groupe » : commandes et résultats privés d'un côté, invitation puis révélation de l'autre.
 * Un échec, un refus ou une fermeture par le système ramène à la vue normale ; la séance n'en dépend jamais.
 */
class Face(private val sorties: List<Sortie>, scope: CoroutineScope) {
    data class Etat(val disponible: Boolean = false, val ouverte: Boolean = false, val echec: Boolean = false)

    private val interne = MutableStateFlow(Etat())
    val etat: StateFlow<Etat> = interne
    private val libres = BooleanArray(sorties.size)
    private var essai = 0 // une réponse tardive d'un essai précédent est ignorée
    private var fermerSortie: (() -> Unit)? = null

    init {
        sorties.forEachIndexed { i, s ->
            scope.launch {
                s.disponible.catch { emit(false) }.collect { libre ->
                    val nouvelle = libre && !libres[i]
                    libres[i] = libre
                    interne.update { it.copy(disponible = libres.any { l -> l }) }
                    if (nouvelle && s.aussitot) ouvrir(s)
                }
            }
        }
    }

    fun ouvrir() = ouvrir(sorties.getOrNull(libres.indexOfFirst { it }))

    private fun ouvrir(sortie: Sortie?) {
        if (sortie == null || fermerSortie != null) return
        val numero = ++essai
        interne.update { it.copy(echec = false) }
        var finieAussitot = false
        val fermer = try {
            sortie.ouvrir({ if (numero == essai) interne.update { it.copy(ouverte = true) } }) { erreur ->
                if (numero == essai) { finieAussitot = true; finir(erreur != null) }
            }
        } catch (_: Exception) { return finir(true) }
        if (!finieAussitot) fermerSortie = fermer
    }

    fun fermer() {
        val f = fermerSortie
        finir(false)
        try { f?.invoke() } catch (_: Exception) { /* déjà fermée par le système */ }
    }

    private fun finir(echec: Boolean) { essai++; fermerSortie = null; interne.update { it.copy(ouverte = false, echec = echec) } }
}

/** Écran externe d'un pliable, téléphone ouvert ou à demi plié. Proposé seulement si le fabricant l'autorise. */
class EcranExterne(private val activite: ComponentActivity, private val contenu: @Composable () -> Unit) : Sortie {
    private val controleur = WindowAreaController.getOrCreate()
    private var jeton: Binder? = null

    override val disponible = controleur.windowAreaInfos.map { zones ->
        val zone = zones.firstOrNull { it.type == WindowAreaInfo.Type.TYPE_REAR_FACING }
        jeton = zone?.token
        zone?.getCapability(WindowAreaCapability.Operation.OPERATION_PRESENT_ON_AREA)?.status.let {
            it == WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE || it == WindowAreaCapability.Status.WINDOW_AREA_STATUS_ACTIVE
        }
    }

    override fun ouvrir(ouverte: () -> Unit, finie: (Throwable?) -> Unit): () -> Unit {
        var fermee = false
        var presente: WindowAreaSessionPresenter? = null
        controleur.presentContentOnWindowArea(jeton ?: error("écran externe absent"), activite, ContextCompat.getMainExecutor(activite), object : WindowAreaPresentationSessionCallback {
            override fun onSessionStarted(session: WindowAreaSessionPresenter) {
                if (fermee) return session.close()
                presente = session
                try { session.setContentView(vue(session.context, activite, contenu)); ouverte() } catch (e: Exception) { session.close(); finie(e) }
            }
            override fun onSessionEnded(t: Throwable?) = finie(t)
            override fun onContainerVisibilityChanged(isVisible: Boolean) {}
        })
        return { fermee = true; presente?.close() }
    }
}

/**
 * Écran branché, télévision ou projecteur : l'affichage secondaire ordinaire d'Android. Ouvert d'office : sinon, Android
 * y recopie l'écran de l'animateur, résultats privés compris.
 */
class EcranBranche(private val activite: ComponentActivity, private val contenu: @Composable () -> Unit) : Sortie {
    private val ecrans = activite.getSystemService(DisplayManager::class.java)
    override val aussitot = true
    private fun ecran(): Display? = ecrans.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()

    override val disponible = callbackFlow {
        val suivi = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) { trySend(ecran() != null) }
            override fun onDisplayRemoved(id: Int) { trySend(ecran() != null) }
            override fun onDisplayChanged(id: Int) { trySend(ecran() != null) }
        }
        ecrans.registerDisplayListener(suivi, null)
        trySend(ecran() != null)
        awaitClose { ecrans.unregisterDisplayListener(suivi) }
    }

    override fun ouvrir(ouverte: () -> Unit, finie: (Throwable?) -> Unit): () -> Unit {
        val p = Presentation(activite, ecran() ?: error("écran débranché"), R.style.Atelier)
        p.setContentView(vue(p.context, activite, contenu))
        p.setCancelable(false)
        p.window?.run {
            addFlags(LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_KEEP_SCREEN_ON)
            setLayout(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            decorView.setViewTreeLifecycleOwner(activite); decorView.setViewTreeSavedStateRegistryOwner(activite)
        }
        p.setOnDismissListener { finie(null) } // aussi quand l'écran est débranché
        p.show()
        ouverte()
        return { p.setOnDismissListener(null); p.dismiss() }
    }
}

/** Contenu Compose hors de la fenêtre de l'activité, mais lié à sa vie et dans sa langue : Android donne celle du téléphone. */
private fun vue(contexte: Context, activite: ComponentActivity, contenu: @Composable () -> Unit): View = ComposeView(
    contexte.createConfigurationContext(Configuration(contexte.resources.configuration).apply { setLocales(activite.resources.configuration.locales) }),
).apply {
    setViewTreeLifecycleOwner(activite); setViewTreeSavedStateRegistryOwner(activite)
    setContent(contenu)
}
