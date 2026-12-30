package fr.nicolaslinard.esvplive

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fr.nicolaslinard.esvplive.ui.Rouage
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.2, critère 1.4.3 : 4,5:1 pour chaque couple texte / fond utilisé par l'app. */
class ContrasteTest {
    private fun contraste(a: Color, b: Color) = listOf(a, b).map { it.luminance() + .05f }.sorted().let { (bas, haut) -> haut / bas }

    @Test fun chaqueTexteSeLit() {
        val fonds = listOf(Rouage.surface, Rouage.releve, Rouage.creux)
        val couples = listOf(Rouage.encre, Rouage.encreDouce, Rouage.laiton, Rouage.signal).flatMap { t -> fonds.map { t to it } } + listOf(
            Rouage.surface to Rouage.laiton, Rouage.encre to Rouage.laitonDoux, Rouage.laiton to Rouage.laitonDoux,
            Rouage.verdigris to Rouage.verdigrisDoux, Rouage.verdigris to Rouage.surface, Rouage.encre to Rouage.signalDoux,
        )
        for ((texte, fond) in couples) contraste(texte, fond).let { assertTrue("$texte sur $fond : $it", it >= 4.5f) }
    }
}
