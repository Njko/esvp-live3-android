package fr.nicolaslinard.esvplive

import androidx.compose.ui.unit.dp
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Pli
import fr.nicolaslinard.esvplive.ui.forme
import org.junit.Assert.assertEquals
import org.junit.Test

class FormeTest {
    @Test fun chaqueFenetreASaForme() {
        fun verifier(attendue: Forme, l: Int, h: Int, pli: Pli? = null) = assertEquals("$l×$h $pli", attendue, forme(l.dp, h.dp, pli))
        verifier(Forme.UNE, 360, 640)
        verifier(Forme.UNE, 411, 960, Pli(false, false, 480.dp, 480.dp)) // Flip ouvert à plat
        verifier(Forme.TABLE, 411, 960, Pli(false, true, 480.dp, 480.dp))
        verifier(Forme.PETIT, 380, 350)
        verifier(Forme.LIGNE, 891, 411)
        verifier(Forme.LIGNE, 841, 701, Pli(true, false, 420.dp, 420.dp))
        verifier(Forme.TABLE, 701, 841, Pli(false, true, 420.dp, 420.dp)) // Fold tourné, posé sur la table
        verifier(Forme.LIGNE, 1280, 800)
        verifier(Forme.PILE, 800, 1280)
        verifier(Forme.PETIT, 411, 420) // moitié d'écran partagé
    }
}
