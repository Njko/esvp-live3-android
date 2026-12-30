package fr.nicolaslinard.esvplive.ui

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Remplit la hauteur disponible, comme fillMaxSize ; si une grande police rend le contenu plus haut que la place, il
 * défile au lieu d'être coupé. Les éléments qui prennent « le reste de la place » doivent annoncer leur [mini].
 */
@Composable
fun Modifier.tenir(): Modifier {
    val etat = rememberScrollState()
    return verticalScroll(etat, enabled = etat.maxValue > 0).height(IntrinsicSize.Min)
}

/** Hauteur au-dessous de laquelle un instrument n'est plus lisible, selon la largeur en pixels. Voir [tenir]. */
fun Modifier.mini(hauteur: Density.(Int) -> Int): Modifier = then(Mini(hauteur))
fun Modifier.mini(hauteur: Dp): Modifier = mini { hauteur.roundToPx() }

private class Mini(val hauteur: Density.(Int) -> Int) : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints) =
        measurable.measure(constraints).let { layout(it.width, it.height) { it.place(0, 0) } }
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = hauteur(width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = hauteur(width)
}

/** Réduit un texte, jusqu'à 12 sp, tant qu'un mot serait coupé en deux ou qu'il ne tient pas dans ses lignes. */
data class MotsEntiers(private val taille: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var essai = taille.value
        while (essai > 12f && performLayout(constraints, text, essai.sp).deborde()) essai -= 1f
        return essai.coerceAtLeast(12f).sp
    }

    private fun TextLayoutResult.deborde() = didOverflowWidth || multiParagraph.didExceedMaxLines || (0 until lineCount - 1).any {
        val i = getLineEnd(it)
        val t = layoutInput.text
        i in 1 until t.length && t[i - 1].isLetterOrDigit() && t[i].isLetterOrDigit()
    }
}
