package fr.nicolaslinard.trystero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mise en relation complète entre salles Kotlin, avec des relais et des liaisons en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class SalleTest {
    /** Relais en mémoire ; perte : numéros des messages à perdre. */
    private class Serveur(val scope: CoroutineScope, val perdre: (String) -> Boolean = { false }) {
        val abonnes = mutableMapOf<String, MutableList<Pair<Voie, Voie.Ecouteur>>>()
        fun voie() = object : Voie {
            override fun abonner(sujet: String, ecouteur: Voie.Ecouteur) { abonnes.getOrPut(sujet, ::mutableListOf) += this to ecouteur }
            override fun desabonner(sujet: String) { abonnes[sujet]?.removeAll { it.first === this } }
            override fun publier(sujet: String, contenu: String, signataire: Signataire) {
                if (!perdre(contenu)) scope.launch { abonnes[sujet]?.toList()?.forEach { (v, e) -> e.message(v, sujet, contenu) } }
            }
        }
    }

    /** Deux liaisons se trouvent par le contenu de leur offre et de leur réponse. */
    private class FauxLien(val scope: CoroutineScope, val tous: MutableMap<String, FauxLien>) : Lien {
        val nom = "a=fingerprint:${tous.size + 1}".also { tous[it] = this }
        var autre: FauxLien? = null
        var ecouteur: Lien.Ecouteur? = null
        override val descriptionLocale = nom
        override val descriptionDistante get() = autre?.nom
        override val ouvert get() = autre != null && ecouteur != null
        override fun demarrer(initiateur: Boolean, ecouteur: Lien.Ecouteur) {
            this.ecouteur = ecouteur
            if (initiateur) scope.launch { this@FauxLien.ecouteur?.signal(Signal("offer", nom)) }
        }
        override fun appliquer(signal: Signal) {
            if (signal.type == "candidate") return
            autre = tous.getValue(signal.sdp)
            scope.launch {
                if (signal.type == "offer") ecouteur?.signal(Signal("answer", nom))
                else { ecouteur?.ouverture(); autre?.ecouteur?.ouverture() }
            }
        }
        override fun envoyer(octets: ByteArray) { scope.launch { autre?.ecouteur?.trame(octets) } }
        override fun fermer() {
            if (ecouteur == null) return
            ecouteur = null
            scope.launch { autre?.let { val e = it.ecouteur; it.fermer(); e?.fermeture() } }
        }
    }

    private class Journal : Salle.Ecouteur {
        val evenements = mutableListOf<String>()
        val pairs = mutableSetOf<String>()
        override fun arrivee(pair: String) { evenements += "arrivée"; pairs += pair }
        override fun depart(pair: String) { evenements += "départ"; pairs -= pair }
        override fun message(action: String, donnees: JsonElement, pair: String) { evenements += "$action:$donnees" }
    }

    private val liens = mutableMapOf<String, FauxLien>()
    private val cles = mutableMapOf<String, CleSalle>()
    private fun TestScope.salle(serveurs: List<Serveur>, code: String = "K7PX4M"): Pair<Salle, Journal> {
        val journal = Journal()
        val salle = SalleTrystero("app", "salle", Identite(), Identite(), serveurs.map { it.voie() }, backgroundScope, { currentTime },
            { FauxLien(backgroundScope, liens) }, { cles.getOrPut(code) { CleSalle(code, "app", "salle") } })
        salle.ecouter(journal)
        return salle to journal
    }

    @Test fun troisPairsParPlusieursRelais() = runTest {
        repeat(5) { // identifiants tirés au hasard : chaque côté fait tour à tour l'offre
            val serveurs = List(3) { Serveur(backgroundScope) }
            val salles = List(3) { salle(serveurs) }
            advanceTimeBy(3000)
            salles.forEach { (_, j) -> assertEquals(listOf("arrivée", "arrivée"), j.evenements) }
            val (a, ja) = salles[0]
            a.envoyer("vote", JsonPrimitive("é"), ja.pairs.first())
            advanceTimeBy(100)
            assertEquals(1, salles.drop(1).count { (_, j) -> "vote:\"é\"" in j.evenements })
            a.quitter()
            advanceTimeBy(100)
            salles.drop(1).forEach { (_, j) -> assertEquals("départ", j.evenements.last()) }
        }
    }

    @Test fun offresPerdues() = runTest {
        var perdues = 0
        val serveur = Serveur(backgroundScope) { "\"offer\"" in it && perdues++ < 2 }
        val (_, a) = salle(listOf(serveur))
        val (_, b) = salle(listOf(serveur))
        advanceTimeBy(15_000)
        assertEquals(1, a.pairs.size)
        assertEquals(1, b.pairs.size)
    }

    @Test fun mauvaisCode() = runTest {
        val serveur = Serveur(backgroundScope)
        val (_, a) = salle(listOf(serveur))
        val (_, b) = salle(listOf(serveur), code = "AAAAAA")
        advanceTimeBy(120_000)
        assertTrue(a.evenements.isEmpty() && b.evenements.isEmpty())
    }
}
