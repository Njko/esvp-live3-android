package fr.nicolaslinard.esvplive

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FaceTest {
    private class Fausse(libre: Boolean = true, val refus: Boolean = false, override val aussitot: Boolean = false) : Sortie {
        override val disponible = MutableStateFlow(libre)
        var ouverte = {}; var finie: (Throwable?) -> Unit = {}; var fermetures = 0
        override fun ouvrir(ouverte: () -> Unit, finie: (Throwable?) -> Unit): () -> Unit {
            if (refus) error("refusé")
            this.ouverte = ouverte; this.finie = finie
            return { fermetures++ }
        }
    }

    private fun essai(vararg sorties: Fausse, corps: (Face) -> Unit) = runTest(UnconfinedTestDispatcher()) { corps(Face(sorties.toList(), backgroundScope)) }

    @Test fun ouvreFermeEtRouvre() { val s = Fausse(); essai(s) { f ->
        f.ouvrir(); assertEquals(Face.Etat(true), f.etat.value)
        s.ouverte(); assertEquals(Face.Etat(true, ouverte = true), f.etat.value)
        f.fermer(); assertEquals(Face.Etat(true), f.etat.value); assertEquals(1, s.fermetures)
        f.ouvrir(); s.ouverte(); assertEquals(true, f.etat.value.ouverte)
    } }

    @Test fun refusEtErreurRamenentALaVueNormale() {
        essai(Fausse(refus = true)) { f -> f.ouvrir(); assertEquals(Face.Etat(true, echec = true), f.etat.value) }
        val s = Fausse(); essai(s) { f ->
            f.ouvrir(); s.ouverte(); s.finie(IllegalStateException()); assertEquals(Face.Etat(true, echec = true), f.etat.value)
            f.ouvrir(); s.ouverte(); assertEquals(Face.Etat(true, ouverte = true), f.etat.value)
        }
    }

    @Test fun fermetureParLeSystemeEtReponsesTardives() { val s = Fausse(); essai(s) { f ->
        f.ouvrir(); s.ouverte(); s.finie(null); assertEquals(Face.Etat(true), f.etat.value)
        f.ouvrir(); val tardive = s.ouverte; val finTardive = s.finie; f.fermer(); tardive(); assertEquals(false, f.etat.value.ouverte)
        f.ouvrir(); s.ouverte(); finTardive(IllegalStateException()); assertEquals(true, f.etat.value.ouverte)
    } }

    @Test fun absentPuisBranche() { val externe = Fausse(libre = false); val branche = Fausse(libre = false); essai(externe, branche) { f ->
        f.ouvrir(); assertEquals(Face.Etat(), f.etat.value)
        branche.disponible.value = true; f.ouvrir(); branche.ouverte(); assertEquals(Face.Etat(true, ouverte = true), f.etat.value)
    } }

    @Test fun lEcranBrancheSOuvreDOffice() { val s = Fausse(libre = false, aussitot = true); essai(s) { f ->
        s.disponible.value = true; s.ouverte(); assertEquals(true, f.etat.value.ouverte)
        f.fermer(); assertEquals(Face.Etat(true), f.etat.value) // éteint à la main : ne se rallume pas seul
    } }
}
