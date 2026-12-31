package fr.nicolaslinard.esvplive.session

import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SeanceTest {
    @get:Rule val dossier = TemporaryFolder()
    private val code = "K7PX4M"

    @Test fun leStockageGardeRelitEtEfface() {
        val stockage = Stockage(File(dossier.root, "sessions"))
        assertEquals(emptyList<Session>(), stockage.sessions())
        val s = Session(code, "Été « 100 % »", Outil.HUMEUR, participants = listOf(Inscrit(nouveauJeton(), nouveauJeton(), "7")))
        assertTrue(stockage.sauver(s))
        assertEquals(s, stockage.session(code))
        assertEquals(listOf(s), stockage.sessions())
        File(dossier.root, "sessions/anim-ABCDEF.json").writeText("{ coupé")
        assertNull(stockage.session("ABCDEF"))
        assertEquals(listOf(s), stockage.sessions())
        assertTrue(stockage.effacer(s))
        assertNull(stockage.session(code))
        File(dossier.root, "fichier").writeText("")
        assertFalse(Stockage(File(dossier.root, "fichier")).sauver(s)) // écriture impossible : signalée, sans plantage
    }

    @Test fun unVoteAvantLaLiaisonPartEnsuiteEtSurvitAUnArret() = runTest {
        val reseau = LiaisonTest.FauxReseau(backgroundScope)
        val chezAnimateur = Stockage(dossier.newFolder("a"))
        val chezParticipant = Stockage(dossier.newFolder("p"))
        val liaison = { Liaison(reseau.client()) }
        var animateur = SeanceAnimateur(Session(code, "Atelier", Outil.ESVP), chezAnimateur, backgroundScope) { liaison() }
        var tel = SeanceParticipant(Profil(code), chezParticipant, backgroundScope) { liaison() }
        advanceTimeBy(100)
        assertEquals(1, animateur.etat.value.relies)
        tel.fermer(); animateur.fermer()

        // Les deux apps redémarrent ; le participant touche un profil avant que sa liaison soit ouverte.
        val porte = CompletableDeferred<Unit>()
        animateur = SeanceAnimateur(chezAnimateur.session(code)!!, chezAnimateur, backgroundScope) { liaison() }
        tel = SeanceParticipant(chezParticipant.profil(code)!!, chezParticipant, backgroundScope) { porte.await(); liaison() }
        advanceTimeBy(100)
        tel.voter("SHOPPER")
        assertTrue(chezParticipant.profil(code)!!.enAttente)
        porte.complete(Unit)
        advanceTimeBy(100)
        assertFalse(tel.etat.value.profil.enAttente)
        val garde = chezAnimateur.session(code)!!
        assertEquals(1, garde.participants.size)
        assertEquals(1, garde.totaux["SHOPPER"])

        assertTrue(animateur.supprimer())
        advanceTimeBy(100)
        assertEquals(Participant.Statut.FINIE, tel.etat.value.statut)
        assertNull(chezAnimateur.session(code))
    }

    @Test fun uneLiaisonImpossibleEstSignaleeEtUneFermetureAnticipeeNeLaisseRienOuvert() = runTest {
        val stockage = Stockage(dossier.root)
        val s = SeanceAnimateur(Session(code, "Atelier", Outil.ESVP), stockage, backgroundScope) { error("panne") }
        advanceTimeBy(100)
        assertTrue(s.etat.value.echecLiaison)

        val porte = CompletableDeferred<Unit>()
        var fermetures = 0
        val tel = SeanceParticipant(Profil(code), stockage, backgroundScope) { porte.await(); Liaison({ error("ne doit pas rejoindre") }, fermer = { fermetures++ }) }
        advanceTimeBy(100)
        tel.fermer()
        porte.complete(Unit)
        advanceTimeBy(100)
        assertEquals(1, fermetures)
    }

    @Test fun seuleUneLonguePanneDeTousLesRelaisEstSignalee() = runTest {
        val relais = MutableStateFlow(false)
        val reseau = LiaisonTest.FauxReseau(backgroundScope)
        val s = SeanceAnimateur(Session(code, "Atelier", Outil.ESVP), Stockage(dossier.root), backgroundScope) { Liaison(reseau.client(), joignable = relais) }
        advanceTimeBy(5_000)
        relais.value = true
        advanceTimeBy(60_000)
        assertFalse(s.isolee.value)
        relais.value = false
        advanceTimeBy(13_000)
        assertFalse(s.isolee.value)
        advanceTimeBy(3_000)
        assertTrue(s.isolee.value)
        relais.value = true
        advanceTimeBy(100)
        assertFalse(s.isolee.value)
    }
}
