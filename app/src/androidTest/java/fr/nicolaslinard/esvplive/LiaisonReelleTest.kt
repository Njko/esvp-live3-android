package fr.nicolaslinard.esvplive

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import fr.nicolaslinard.esvplive.session.Animateur
import fr.nicolaslinard.esvplive.session.Liaison
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Participant
import fr.nicolaslinard.esvplive.session.Profil
import fr.nicolaslinard.esvplive.session.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Liaison Kotlin face au site en ligne, sans écran. Piloté par tests/liaison-reelle.mjs. */
class LiaisonReelleTest {
    private val args = InstrumentationRegistry.getArguments()
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val depart = System.currentTimeMillis()
    private fun dire(texte: String) = InstrumentationRegistry.getInstrumentation()
        .sendStatus(0, Bundle().apply { putString("esvp", "${System.currentTimeMillis() - depart} ms $texte") })

    @Test fun jouer() = runBlocking {
        val role = args.getString("role")
        assumeTrue(role != null)
        val code = args.getString("code")!!
        val outil = Outil.entries.first { it.cle == args.getString("outil", "esvp") }
        val fil = Dispatchers.Default.limitedParallelism(1)
        val scope = CoroutineScope(fil)
        try {
            withTimeout(100_000) {
                val liaison = Liaison.ouvrir(contexte, code, scope)
                dire("ouvert")
                withContext(fil) {
                    if (role == "animateur") {
                        val a = Animateur(liaison::rejoindre, Session(code, "Atelier natif", outil), { true })
                        launch { a.etat.collect { dire("relies=${it.relies} totaux=${it.session.totaux.filterValues { n -> n > 0 }}") } }
                        a.etat.first { e -> e.session.participants.any { it.vote == args.getString("attendu") } }
                        delay(1500)
                        a.supprimer()
                        delay(500)
                        dire("FINI")
                    } else {
                        val p = Participant(liaison::rejoindre, Profil(code), {}, scope)
                        launch { p.etat.collect { dire("statut=${it.statut} nom=${it.profil.nom} outil=${it.profil.outil} recu=${it.profil.recu?.choix}") } }
                        p.etat.first { it.statut == Participant.Statut.RELIE }
                        for (choix in args.getString("votes")!!.split(",")) {
                            p.voter(choix)
                            p.etat.first { it.profil.recu?.choix == choix }
                            dire("accusé $choix")
                            delay(1500)
                        }
                        p.fermer()
                        delay(300)
                        dire("FINI")
                    }
                    liaison.fermer()
                    coroutineContext[kotlinx.coroutines.Job]!!.children.forEach { it.cancel() }
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
