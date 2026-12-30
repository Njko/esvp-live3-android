package fr.nicolaslinard.esvplive.session

import fr.nicolaslinard.trystero.Salle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mêmes scénarios que tests/liaison-p2p.test.js du site, sur un réseau en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiaisonTest {
    internal class FauxReseau(val scope: CoroutineScope) {
        private val salles = mutableMapOf<String, MutableSet<Membre>>()
        private var compteur = 0

        inner class Membre(val id: String, val nom: String) : Salle {
            private val membres = salles.getOrPut(nom, ::mutableSetOf)
            private var ecouteur: Salle.Ecouteur? = null
            init {
                scope.launch {
                    val deja = membres.toList()
                    membres += this@Membre
                    deja.forEach { it.ecouteur?.arrivee(id); ecouteur?.arrivee(it.id) }
                }
            }
            override fun ecouter(ecouteur: Salle.Ecouteur) { this.ecouteur = ecouteur }
            override fun envoyer(action: String, donnees: JsonElement, pair: String) {
                membres.filter { it !== this && it.id == pair }.forEach { scope.launch { it.ecouteur?.message(action, donnees, id) } }
            }
            override fun quitter() { if (membres.remove(this)) membres.toList().forEach { it.ecouteur?.depart(id) } }
        }

        fun client(): (String) -> Salle { val id = "pair${++compteur}"; return { Membre(id, it) } }
    }

    private class Atelier(val test: TestScope, outil: Outil = Outil.ESVP) {
        val reseau = FauxReseau(test.backgroundScope)
        var disque = Json.encodeToString(Session("K7PX4M", "Atelier", outil))
        fun animateur() = Animateur(reseau.client(), Json.decodeFromString(disque), { disque = Json.encodeToString(it); true })
        fun telephone(profil: Profil = Profil("K7PX4M")) = Participant(reseau.client(), profil, {}, test.backgroundScope) { 1000 }
        fun calme() = test.advanceTimeBy(100)
    }

    private val Participant.profil get() = etat.value.profil
    private val Participant.statut get() = etat.value.statut
    private val Animateur.totaux get() = etat.value.session.totaux.filterValues { it > 0 }

    @Test fun rejoindreVoterChangerDAvis() = runTest {
        val a = Atelier(this)
        val animateur = a.animateur()
        val tel = a.telephone()
        a.calme()
        assertEquals(Participant.Statut.RELIE, tel.statut)
        assertEquals("Atelier", tel.profil.nom)
        assertEquals(1, animateur.etat.value.relies)
        tel.voter("EXPLORER")
        assertTrue(tel.profil.enAttente)
        a.calme()
        assertFalse(tel.profil.enAttente)
        assertEquals(1000L, tel.profil.recuA)
        tel.voter("PRISONER")
        a.calme()
        assertEquals(mapOf("PRISONER" to 1), animateur.totaux)
    }

    @Test fun participantArriveAvantLAnimateur() = runTest {
        val a = Atelier(this)
        val tel = a.telephone()
        a.calme()
        assertEquals(Participant.Statut.RECHERCHE, tel.statut)
        a.animateur()
        a.calme()
        assertEquals(Participant.Statut.RELIE, tel.statut)
    }

    @Test fun voteGardePendantLAbsenceEtRelances() = runTest {
        val a = Atelier(this)
        val animateur = a.animateur()
        var tel = a.telephone()
        a.calme()
        tel.voter("SHOPPER")
        a.calme()
        animateur.fermer()
        a.calme()
        assertEquals(Participant.Statut.ABSENT, tel.statut)
        tel.voter("EXPLORER")
        tel.fermer()
        tel = a.telephone(tel.profil)
        a.calme()
        assertTrue(tel.profil.enAttente)
        val retour = a.animateur()
        a.calme()
        assertFalse(tel.profil.enAttente)
        assertEquals(mapOf("EXPLORER" to 1), retour.totaux)
    }

    @Test fun quaranteParticipantsAuPlus() = runTest {
        val a = Atelier(this)
        val animateur = a.animateur()
        val tels = List(PARTICIPANTS_MAX) { a.telephone() }
        a.calme()
        tels.forEach { it.voter("EXPLORER") }
        a.calme()
        val enTrop = a.telephone()
        a.calme()
        assertEquals(Participant.Statut.PLEIN, enTrop.statut)
        tels[0].fermer()
        val revenu = a.telephone(tels[0].profil)
        a.calme()
        assertEquals(Participant.Statut.RELIE, revenu.statut)
        assertEquals(mapOf("EXPLORER" to PARTICIPANTS_MAX), animateur.totaux)
    }

    @Test fun suppressionAnnoncee() = runTest {
        val a = Atelier(this)
        val animateur = a.animateur()
        val tel = a.telephone()
        a.calme()
        animateur.supprimer()
        assertEquals(Participant.Statut.FINIE, tel.statut)
    }

    @Test fun messagesMalFormesOuFauxAnimateurIgnores() = runTest {
        val a = Atelier(this)
        val animateur = a.animateur()
        val tel = a.telephone()
        val intrus = a.reseau.client()("accueil")
        a.calme()
        for (m in listOf("null", "{}", "{\"jeton\":12}", "{\"jeton\":\"x\"}", "[]")) intrus.envoyer("bonjour", Json.parseToJsonElement(m), "pair1")
        intrus.envoyer("invitation", Json.parseToJsonElement("{\"hote\":\"${nouveauJeton()}\",\"nom\":\"Piège\"}"), "pair2")
        a.calme()
        assertEquals(1, animateur.etat.value.session.participants.size)
        assertEquals("Atelier", tel.profil.nom)
    }

    @Test fun moodSwingGardeChaqueChangement() = runTest {
        val a = Atelier(this, Outil.HUMEUR)
        val animateur = a.animateur()
        val un = a.telephone()
        val deux = a.telephone()
        a.calme()
        assertEquals(Outil.HUMEUR, un.profil.outil)
        for ((tel, note) in listOf(un to "8", deux to "3", un to "5")) { tel.voter(note); a.calme() }
        animateur.fermer()
        val retour = a.animateur()
        assertEquals(mapOf("3" to 1, "5" to 1), retour.totaux)
        assertEquals(listOf(1, 2, 2), retour.etat.value.session.historique.map { it.totaux.total })
    }
}
