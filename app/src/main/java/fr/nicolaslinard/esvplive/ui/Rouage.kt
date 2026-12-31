package fr.nicolaslinard.esvplive.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R

/** Design system Rouage, thème Atelier : mêmes jetons que css/rouage.css du site. */
object Rouage {
    val surface = Color(0xFF1A1714)
    val releve = Color(0xFF26211C)
    val creux = Color(0xFF110F0C)
    val trait = Color(0xFF3B342C)
    val traitFort = Color(0xFF7A6A56)
    val encre = Color(0xFFEFE4D0)
    val encreDouce = Color(0xFFB3A38B)
    val laiton = Color(0xFFD6AA4C)
    val laitonDoux = Color(0xFF3A2E15)
    val cuivre = Color(0xFFE08A5A)
    val verdigris = Color(0xFF62BFB4)
    val verdigrisDoux = Color(0xFF14302D)
    val signal = Color(0xFFF0735A)
    val signalDoux = Color(0xFF3F1A13)
}

@OptIn(ExperimentalTextApi::class)
private val Affiche = FontFamily(listOf(600, 700, 800).map {
    Font(R.font.big_shoulders, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
private val Courant = FontFamily(
    Font(R.font.alegreya_sans_400, FontWeight.Normal),
    Font(R.font.alegreya_sans_500, FontWeight.Medium),
    Font(R.font.alegreya_sans_700, FontWeight.Bold),
)
private val Machine = FontFamily(Font(R.font.esvp_mono_500, FontWeight.Medium))

fun affiche(taille: TextUnit, poids: Int = 700) =
    TextStyle(fontFamily = Affiche, fontWeight = FontWeight(poids), fontSize = taille, lineHeight = 1.05.em, letterSpacing = 0.01.em)
fun courant(taille: TextUnit = 17.sp, poids: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Courant, fontWeight = poids, fontSize = taille, lineHeight = 1.3.em)
fun machine(taille: TextUnit = 12.sp, espace: TextUnit = 0.08.em) =
    TextStyle(fontFamily = Machine, fontWeight = FontWeight.Medium, fontSize = taille, lineHeight = 1.3.em, letterSpacing = espace)

@Composable
fun ThemeAtelier(contenu: @Composable () -> Unit) {
    val base = MaterialTheme.typography
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Rouage.laiton, onPrimary = Rouage.surface, primaryContainer = Rouage.laitonDoux, onPrimaryContainer = Rouage.laiton,
            secondary = Rouage.cuivre, onSecondary = Rouage.surface, tertiary = Rouage.verdigris,
            background = Rouage.surface, onBackground = Rouage.encre, surface = Rouage.surface, onSurface = Rouage.encre,
            onSurfaceVariant = Rouage.encreDouce, surfaceContainer = Rouage.releve, surfaceContainerLow = Rouage.releve,
            surfaceContainerHigh = Rouage.releve, surfaceContainerHighest = Rouage.releve, outline = Rouage.traitFort,
            outlineVariant = Rouage.trait, error = Rouage.signal, errorContainer = Rouage.signalDoux,
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(2.dp), medium = RoundedCornerShape(4.dp),
            large = RoundedCornerShape(4.dp), extraLarge = RoundedCornerShape(4.dp),
        ),
        typography = base.copy(headlineSmall = affiche(28.sp), bodyLarge = courant(), bodyMedium = courant(), labelLarge = courant(17.sp, FontWeight.Bold)),
    ) {
        CompositionLocalProvider(LocalContentColor provides Rouage.encre, LocalTextStyle provides courant(), content = contenu)
    }
}

/** Plaque vissée. Quand elle est choisie, ses quatre vis tournent d'un quart de tour et passent au laiton. */
@Composable
fun Modifier.plaque(choisie: Boolean = false): Modifier {
    val serrage by animateFloatAsState(if (choisie) 1f else 0f, spring(0.45f, 220f), label = "vis")
    return drawBehind {
        val rayon = CornerRadius(4.dp.toPx())
        drawRoundRect(Color(0xFF0A0908), Offset(0f, 2.dp.toPx()), size, rayon)
        drawRoundRect(if (choisie) Rouage.laitonDoux else Rouage.releve, cornerRadius = rayon)
        drawRoundRect(if (choisie) Rouage.laiton else Rouage.trait, Offset(1.dp.toPx(), 1.dp.toPx()),
            Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), rayon, Stroke(2.dp.toPx()))
        val marge = 11.dp.toPx()
        val r = 3.5.dp.toPx()
        var i = 0
        for (y in listOf(marge, size.height - marge)) for (x in listOf(marge, size.width - marge)) {
            drawCircle(if (choisie) Rouage.laiton else Rouage.traitFort, r, Offset(x, y))
            rotate(35f + 40f * i++ + 90f * serrage, Offset(x, y)) {
                drawLine(Rouage.creux, Offset(x - r * .7f, y), Offset(x + r * .7f, y), 1.2.dp.toPx())
            }
        }
    }
}

fun Modifier.creux() = background(Rouage.creux, RoundedCornerShape(4.dp))

enum class Genre { LAITON, NORMAL, DISCRET, DANGER }

/** Bouton Rouage. Un seul « LAITON » par écran : l'action principale. */
@Composable
fun Levier(
    texte: String, action: () -> Unit, modifier: Modifier = Modifier, genre: Genre = Genre.NORMAL,
    @DrawableRes icone: Int? = null, actif: Boolean = true, taille: TextUnit = 18.sp,
) {
    val source = remember { MutableInteractionSource() }
    val presse by source.collectIsPressedAsState()
    val haptique = LocalHapticFeedback.current
    val forme = RoundedCornerShape(2.dp)
    val (fond, bord, encre) = when (genre) {
        Genre.LAITON -> Triple(Rouage.laiton, Rouage.laiton, Rouage.surface)
        Genre.NORMAL -> Triple(Rouage.releve, Rouage.traitFort, Rouage.encre)
        Genre.DISCRET -> Triple(Color.Transparent, Color.Transparent, Rouage.laiton)
        Genre.DANGER -> Triple(Rouage.releve, Rouage.signal, Rouage.signal)
    }
    Row(
        modifier
            .alpha(if (actif) 1f else .45f)
            .offset { IntOffset(0, if (presse) 1.dp.roundToPx() else 0) }
            .defaultMinSize(minHeight = 48.dp)
            .clip(forme)
            .background(fond)
            .border(2.dp, bord, forme)
            .clickable(source, androidx.compose.material3.ripple(), enabled = actif, role = Role.Button) {
                haptique.performHapticFeedback(HapticFeedbackType.ContextClick)
                action()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) {
            Icon(painterResource(icone), null, Modifier.size(20.dp), tint = encre)
            Spacer(Modifier.width(10.dp))
        }
        Text(texte.uppercase(), color = encre, style = affiche(taille).copy(letterSpacing = 0.06.em), textAlign = TextAlign.Center, maxLines = 2, autoSize = MotsEntiers(taille))
    }
}

@Composable
fun BoutonIcone(@DrawableRes icone: Int, description: String, action: () -> Unit, modifier: Modifier = Modifier, teinte: Color = Rouage.encre) {
    IconButton(action, modifier.size(48.dp)) { Icon(painterResource(icone), description, tint = teinte) }
}

/** Petite légende technique, en capitales. Seul un nom de session très long est abrégé. */
@Composable
fun Cote(texte: String, modifier: Modifier = Modifier, couleur: Color = Rouage.encreDouce, taille: TextUnit = 12.sp, lignes: Int = 3) =
    Text(texte.uppercase(), modifier, couleur, style = machine(taille), maxLines = lignes, overflow = TextOverflow.Ellipsis)

/** Taille de texte qui suit la place disponible, sans dépendre du réglage de police : affichage à distance. */
@Composable
fun Dp.enSp(): TextUnit = with(androidx.compose.ui.platform.LocalDensity.current) { this@enSp.toSp() }
