package fr.nicolaslinard.esvplive.ecrans

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.MotsEntiers
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.Volets
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import fr.nicolaslinard.esvplive.ui.mini

/** Pourquoi le participant ne peut pas (encore) voter. */
enum class Message(@param:StringRes val titre: Int, @param:StringRes val texte: Int) {
    RECHERCHE(R.string.vote_recherche_titre, R.string.vote_recherche_texte),
    LENTE(R.string.vote_lente_titre, R.string.vote_lente_texte),
    PANNE(R.string.vote_panne_titre, R.string.vote_panne_texte),
    PLEIN(R.string.vote_plein_titre, R.string.vote_plein_texte),
    FINIE(R.string.vote_finie_titre, R.string.vote_finie_texte),
    ECHEC(R.string.vote_echec_titre, R.string.vote_echec_texte),
}

@Composable
fun Attente(message: Message, code: String, accueil: () -> Unit, reessayer: () -> Unit) {
    val cherche = message == Message.RECHERCHE || message == Message.LENTE || message == Message.PANNE
    @Composable
    fun Texte(m: Modifier) = Column(m, Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(stringResource(message.titre), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = affiche(30.sp, 800), autoSize = MotsEntiers(30.sp), textAlign = TextAlign.Center)
        // Format positionnel : un texte sans code l'ignore.
        Text(stringResource(message.texte, code), style = courant(18.sp), textAlign = TextAlign.Center)
        if (message == Message.ECHEC) Levier(stringResource(R.string.reessayer), reessayer, Modifier.fillMaxWidth(), Genre.LAITON)
        if (message != Message.RECHERCHE) Levier(stringResource(R.string.vote_accueil), accueil, Modifier.fillMaxWidth(), if (message == Message.ECHEC) Genre.NORMAL else Genre.LAITON)
    }
    Volets(premier = { Rouages(cherche, Modifier.fillMaxSize()) }, second = { Texte(Modifier.fillMaxSize()) }) { forme ->
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (forme != Forme.PETIT) Rouages(cherche, Modifier.weight(1f, false).mini(80.dp).heightIn(max = 260.dp).aspectRatio(1f))
            Texte(Modifier.weight(if (forme == Forme.PETIT) 1f else 1.4f, false).fillMaxWidth())
        }
    }
}

/** Deux roues engrenées : elles tournent tant que l'app cherche la session, et s'arrêtent sinon. */
@Composable
private fun Rouages(tourne: Boolean, modifier: Modifier) {
    val tour by rememberInfiniteTransition(label = "rouages").animateFloat(0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "tour")
    val angle = if (tourne) tour else 0f
    Canvas(modifier) {
        val u = size.minDimension / 100
        val coin = Offset(center.x - 50 * u, center.y - 50 * u)
        roue(coin + Offset(36 * u, 60 * u), 26 * u, 16, angle, if (tourne) Rouage.laiton else Rouage.traitFort)
        roue(coin + Offset(74.6f * u, 28 * u), 16 * u, 10, -angle * 1.6f + 9f, if (tourne) Rouage.cuivre else Rouage.trait)
    }
}

private fun DrawScope.roue(c: Offset, r: Float, dents: Int, angle: Float, couleur: androidx.compose.ui.graphics.Color) = rotate(angle, c) {
    val dent = r * .24f
    repeat(dents) { i -> rotate(360f / dents * i, c) { drawRect(couleur, Offset(c.x - dent / 2, c.y - r - dent), Size(dent, dent * 1.4f)) } }
    drawCircle(couleur, r, c)
    drawCircle(Rouage.surface, r * .72f, c)
    drawCircle(couleur, r * .72f, c, style = Stroke(r * .05f))
    repeat(4) { i -> rotate(90f * i, c) { drawRect(couleur, Offset(c.x - r * .06f, c.y - r * .75f), Size(r * .12f, r * .75f)) } }
    drawCircle(couleur, r * .22f, c)
    drawCircle(Rouage.surface, r * .09f, c)
}
