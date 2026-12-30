package fr.nicolaslinard.esvplive

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Participant
import fr.nicolaslinard.esvplive.session.SeanceAnimateur
import fr.nicolaslinard.esvplive.session.SeanceParticipant
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.Stockage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Mode avion au milieu d'une vraie séance, avec le Modele de l'app et le site en face. Piloté par tests/coupures.mjs. */
class CoupureTest {
    private val outils = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val depart = System.currentTimeMillis()
    private fun dire(texte: String) = outils.sendStatus(0, Bundle().apply { putString("esvp", "${System.currentTimeMillis() - depart} ms $texte") })
    private fun avion(actif: Boolean) {
        outils.uiAutomation.executeShellCommand("cmd connectivity airplane-mode ${if (actif) "enable" else "disable"}").close()
        dire(if (actif) "COUPE" else "RETABLI")
    }

    @Test fun jouer() = runBlocking {
        val role = args.getString("role")
        assumeTrue(role != null)
        val code = args.getString("code")!!
        val coupure = args.getString("coupure", "15000").toLong()
        val app = outils.targetContext.applicationContext as Application
        val stockage = Stockage(File(app.filesDir, "sessions"))
        try {
            withContext(Dispatchers.Main) {
                withTimeout(150_000) {
                    if (role == "animateur") {
                        stockage.sauver(Session(code, "Coupure", Outil.ESVP))
                        val modele = Modele(app, SavedStateHandle())
                        modele.animer(code)
                        val s = modele.seance.value as SeanceAnimateur
                        s.etat.first { e -> e.session.participants.any { it.vote == "EXPLORER" } }
                        avion(true); delay(coupure); avion(false)
                        val t = System.currentTimeMillis()
                        val fin = s.etat.first { e -> e.session.participants.any { it.vote == "SHOPPER" } }
                        check(fin.session.participants.size == 1) { "votant compté ${fin.session.participants.size} fois" }
                        dire("vote reçu ${System.currentTimeMillis() - t} ms après le retour du réseau")
                        check(System.currentTimeMillis() - t < REPRISE_MAX_MS) { "reprise trop lente" }
                        delay(1500); modele.supprimer(s); delay(500)
                    } else {
                        val modele = Modele(app, SavedStateHandle())
                        modele.voter(code)
                        val s = modele.seance.value as SeanceParticipant
                        s.etat.first { it.statut == Participant.Statut.RELIE }
                        s.voter("EXPLORER")
                        s.etat.first { it.profil.recu?.choix == "EXPLORER" }
                        avion(true); delay(2000)
                        s.voter("PRISONER"); delay(coupure)
                        check(s.etat.value.profil.recu?.choix != "PRISONER") { "accusé sans réseau" }
                        avion(false)
                        val t = System.currentTimeMillis()
                        s.etat.first { it.profil.recu?.choix == "PRISONER" }
                        dire("vote pris en compte ${System.currentTimeMillis() - t} ms après le retour du réseau")
                        check(System.currentTimeMillis() - t < REPRISE_MAX_MS) { "reprise trop lente" }
                        delay(1500); modele.accueil(); delay(300)
                    }
                    dire("FINI")
                }
            }
        } finally {
            avion(false)
        }
    }

    private companion object {
        const val REPRISE_MAX_MS = 25_000L
    }
}
