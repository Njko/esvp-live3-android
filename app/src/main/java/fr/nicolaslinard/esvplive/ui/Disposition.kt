package fr.nicolaslinard.esvplive.ui

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.min
import androidx.compose.runtime.CompositionLocalProvider
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

/** Pli de l'écran, en dp dans la fenêtre. [vertical] : pli d'un livre (Fold) ; sinon pli d'un poudrier (Flip). */
data class Pli(val vertical: Boolean, val demiOuvert: Boolean, val debut: Dp, val fin: Dp)

val LocalPli = compositionLocalOf<Pli?> { null }

/** Place utile du volet : barres système, clavier, encoches et marges déduits. */
val LocalVolet = compositionLocalOf { DpSize.Zero }

@Composable
fun suivrePli(activite: Activity): Pli? {
    val densite = LocalDensity.current
    val flux = remember(activite, densite) {
        WindowInfoTracker.getOrCreate(activite).windowLayoutInfo(activite).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()?.let { f ->
                val vertical = f.orientation == FoldingFeature.Orientation.VERTICAL
                with(densite) {
                    Pli(vertical, f.state == FoldingFeature.State.HALF_OPENED,
                        (if (vertical) f.bounds.left else f.bounds.top).toDp(), (if (vertical) f.bounds.right else f.bounds.bottom).toDp())
                }
            }
        }
    }
    val pli by flux.collectAsState(null)
    return pli
}

/**
 * Façon de remplir la fenêtre, décidée par sa taille et son pli, jamais par le modèle d'appareil.
 * UNE : un volet ; LIGNE : deux volets côte à côte ; PILE : l'un sous l'autre (tablette en portrait) ; TABLE : posé à demi plié ; PETIT : écran externe d'un Flip, moitié d'écran partagé.
 */
enum class Forme { UNE, LIGNE, PILE, TABLE, PETIT }

private val VOLET_MIN = 280.dp

fun forme(largeur: Dp, hauteur: Dp, pli: Pli?): Forme = when {
    pli != null && !pli.vertical && pli.demiOuvert -> Forme.TABLE
    pli != null && pli.vertical && pli.debut >= VOLET_MIN && largeur - pli.fin >= VOLET_MIN -> Forme.LIGNE
    largeur < 480.dp && hauteur < 480.dp -> Forme.PETIT
    largeur >= 600.dp && hauteur >= 900.dp && hauteur > largeur * 1.2f -> Forme.PILE
    largeur >= 600.dp && largeur > hauteur * .7f || largeur > hauteur * 1.2f -> Forme.LIGNE
    else -> Forme.UNE
}

/** Remplit la fenêtre selon sa forme. Chaque volet évite les barres système, les encoches et la charnière. */
@Composable
fun Volets(
    premier: @Composable (Forme) -> Unit,
    second: @Composable (Forme) -> Unit,
    modifier: Modifier = Modifier,
    seul: @Composable (Forme) -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val pli = LocalPli.current
    val forme = forme(maxWidth, maxHeight, pli)
    val marge = if (maxWidth >= 840.dp) 32.dp else 16.dp
    // Sur une tablette, on regarde de plus loin : tous les textes grandissent avec le volet, en plus du réglage de police.
    val cote = when (forme) {
        Forme.LIGNE -> min(maxWidth / 2, maxHeight)
        Forme.PILE -> min(maxWidth, maxHeight / 2)
        else -> min(maxWidth, maxHeight)
    }
    // Déplier ouvre les volets comme un livre, autour de la charnière ; poser à demi plié les dresse. Rien à la première image.
    val dejaVu = remember { booleanArrayOf(false) }
    val ouverture = remember(forme) { Animatable(if (dejaVu[0]) 0f else 1f) }
    LaunchedEffect(forme) { dejaVu[0] = true; ouverture.animateTo(1f, spring(.7f, 170f)) }
    fun Modifier.charniere(premier: Boolean?) = graphicsLayer {
        val reste = 1f - ouverture.value
        if (reste == 0f) return@graphicsLayer
        cameraDistance = 14f * density
        alpha = (1f - reste).coerceIn(0f, 1f)
        when {
            premier == null || forme == Forme.UNE || forme == Forme.PETIT -> { scaleX = 1f - .08f * reste; scaleY = scaleX }
            forme == Forme.LIGNE -> { transformOrigin = TransformOrigin(if (premier) 1f else 0f, .5f); rotationY = if (premier) 50f * reste else -50f * reste }
            else -> { transformOrigin = TransformOrigin(.5f, if (premier) 1f else 0f); rotationX = if (premier) -50f * reste else 50f * reste }
        }
    }
    val densite = LocalDensity.current
    val agrandie = Density(densite.density, densite.fontScale * (cote / 420.dp).coerceIn(1f, 1.4f))
    @Composable
    fun Volet(cotes: WindowInsetsSides, taille: Modifier, premier: Boolean?, contenu: @Composable (Forme) -> Unit) =
        Box(taille.charniere(premier).windowInsetsPadding(WindowInsets.safeDrawing.only(cotes)).padding(PaddingValues(marge, 8.dp))) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalDensity provides agrandie, LocalVolet provides DpSize(maxWidth, maxHeight)) {
                    Box(Modifier.fillMaxSize().tenir()) { contenu(forme) }
                }
            }
        }
    when (forme) {
        Forme.UNE, Forme.PETIT -> Volet(WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical, Modifier.fillMaxSize(), null, seul)
        Forme.LIGNE -> {
            val auPli = pli?.takeIf { it.vertical && it.debut >= VOLET_MIN && maxWidth - it.fin >= VOLET_MIN }
            val moitie = maxWidth / 2
            Row(Modifier.fillMaxSize()) {
                Volet(WindowInsetsSides.Start + WindowInsetsSides.Vertical, Modifier.width(auPli?.debut ?: moitie).fillMaxHeight(), true, premier)
                if (auPli != null) Spacer(Modifier.width(auPli.fin - auPli.debut))
                Volet(WindowInsetsSides.End + WindowInsetsSides.Vertical, Modifier.weight(1f).fillMaxHeight(), false, second)
            }
        }
        Forme.PILE -> Column(Modifier.fillMaxSize()) {
            Volet(WindowInsetsSides.Top + WindowInsetsSides.Horizontal, Modifier.weight(1f).fillMaxWidth(), true, premier)
            Volet(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal, Modifier.weight(1f).fillMaxWidth(), false, second)
        }
        Forme.TABLE -> Column(Modifier.fillMaxSize()) {
            Volet(WindowInsetsSides.Top + WindowInsetsSides.Horizontal, Modifier.height(pli!!.debut).fillMaxWidth(), true, premier)
            Spacer(Modifier.height(pli.fin - pli.debut))
            Volet(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal, Modifier.weight(1f).fillMaxWidth(), false, second)
        }
    }
}
