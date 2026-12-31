package fr.nicolaslinard.esvplive.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import fr.nicolaslinard.esvplive.session.Changement
import fr.nicolaslinard.esvplive.session.PARTICIPANTS_MAX
import fr.nicolaslinard.esvplive.session.moyenne
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private fun polaire(centre: Offset, rayon: Float, degres: Float): Offset {
    val a = (degres - 90) * PI.toFloat() / 180
    return Offset(centre.x + rayon * cos(a), centre.y + rayon * sin(a))
}

private fun DrawScope.ecrire(mesure: TextMeasurer, texte: String, centre: Offset, style: TextStyle, couleur: Color) {
    val m = mesure.measure(texte, style, maxLines = 1, softWrap = false)
    drawText(m, couleur, Offset(centre.x - m.size.width / 2f, centre.y - m.size.height / 2f))
}

/** Le plus grand carré qui tient dans la place donnée. Sans la boîte, une largeur imposée le ferait déborder en hauteur. */
@Composable
private fun Cadran(description: String, modifier: Modifier, dessin: DrawScope.() -> Unit) = Box(modifier, Alignment.Center) {
    Canvas(Modifier.aspectRatio(1f).semantics { contentDescription = description }, dessin)
}

private fun angle(note: Float) = -135f + 270f * (note - 1) / 9

/**
 * Manomètre de 1 à 10. [valeur] nulle : pas d'aiguille. Avec [elan], l'aiguille balaie tout le cadran avant de
 * se poser, comme un instrument qu'on met sous tension : c'est la révélation du résultat.
 */
@Composable
fun Manometre(valeur: Double?, affiche: String, description: String, modifier: Modifier = Modifier, elan: Boolean = false) {
    val aiguille = remember { Animatable(if (elan || valeur == null) -135f else angle(valeur.toFloat())) }
    LaunchedEffect(valeur) {
        if (valeur == null) return@LaunchedEffect
        if (elan && aiguille.value == -135f) aiguille.animateTo(135f, tween(650, easing = FastOutSlowInEasing))
        aiguille.animateTo(angle(valeur.toFloat()), spring(0.42f, 90f))
    }
    val mesure = rememberTextMeasurer()
    Cadran(description, modifier) {
        val u = size.minDimension / 100
        val c = center
        drawCircle(Rouage.laiton, 46 * u, c, style = Stroke(3 * u))
        drawCircle(Rouage.creux, 43 * u, c)
        val coin = Offset(c.x - 38 * u, c.y - 38 * u)
        val boite = Size(76 * u, 76 * u)
        drawArc(Rouage.trait, 135f, 270f, false, coin, boite, style = Stroke(1.2f * u))
        if (valeur != null) drawArc(Rouage.cuivre, 135f, (aiguille.value + 135).coerceIn(0f, 270f), false, coin, boite, style = Stroke(2.4f * u))
        for (i in 0..36) {
            val a = -135f + 7.5f * i
            val grand = i % 4 == 0
            drawLine(if (grand) Rouage.encreDouce else Rouage.traitFort, polaire(c, 38 * u, a), polaire(c, (if (grand) 33 else 36) * u, a), (if (grand) 1.4f else .6f) * u)
        }
        val chiffres = machine((7 * u).toSp(), 0.sp)
        for (n in 1..10) ecrire(mesure, "$n", polaire(c, 27.5f * u, angle(n.toFloat())), chiffres, Rouage.encre)
        if (valeur != null) rotate(aiguille.value, c) {
            val lame = Path().apply {
                moveTo(c.x - 1.5f * u, c.y + 7 * u); lineTo(c.x + 1.5f * u, c.y + 7 * u); lineTo(c.x + .5f * u, c.y - 21.5f * u); lineTo(c.x - .5f * u, c.y - 21.5f * u); close()
            }
            drawPath(lame, Rouage.laiton)
        }
        drawCircle(Rouage.laiton, 4 * u, c)
        drawCircle(Rouage.creux, 1.4f * u, c)
        ecrire(mesure, affiche, Offset(c.x, c.y + 28 * u), affiche((15 * u).toSp(), 800), if (valeur == null) Rouage.encreDouce else Rouage.encre)
    }
}

/**
 * Roue des votes : une dent par place (40). Une dent cerclée est un téléphone relié, une dent de laiton un vote reçu ;
 * la roue avance d'un cran à chaque vote. Elle ne dit jamais qui a voté, ni quoi.
 */
@Composable
fun Roue(votes: Int, relies: Int, legende: String, description: String, modifier: Modifier = Modifier) {
    val cran by animateFloatAsState(votes * 9f, spring(0.38f, 160f), label = "cran")
    // Chaque arrivée et chaque vote lancent une onde : le groupe voit qu'il compte, sans rien savoir du choix.
    val onde = remember { Animatable(1f) }
    val vus = remember { intArrayOf(votes, relies) }
    LaunchedEffect(votes, relies) {
        val plus = votes > vus[0] || relies > vus[1]
        vus[0] = votes; vus[1] = relies
        if (plus) { onde.snapTo(0f); onde.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
    }
    val mesure = rememberTextMeasurer()
    Cadran(description, modifier) {
        val u = size.minDimension / 100
        val c = center
        if (onde.value < 1f) drawCircle(Rouage.laiton, (40 + 10 * onde.value) * u, c, 1 - onde.value, Stroke(2.5f * u * (1 - onde.value)))
        drawCircle(Rouage.creux, 40 * u, c)
        drawCircle(Rouage.trait, 40 * u, c, style = Stroke(2 * u))
        rotate(cran, c) {
            repeat(PARTICIPANTS_MAX) { i ->
                val couleur = when { i < votes -> Rouage.laiton; i < relies -> Rouage.cuivre; else -> Rouage.trait }
                // Les dents se remplissent depuis le haut, quel que soit le cran atteint par la roue.
                rotate(9f * (i - votes), c) {
                    val dent = Path().apply {
                        moveTo(c.x - 2.5f * u, c.y - 41 * u); lineTo(c.x - 1.7f * u, c.y - 48 * u)
                        lineTo(c.x + 1.7f * u, c.y - 48 * u); lineTo(c.x + 2.5f * u, c.y - 41 * u); close()
                    }
                    if (i in votes until relies) drawPath(dent, couleur, style = Stroke(.8f * u)) else drawPath(dent, couleur)
                }
            }
            repeat(5) { k -> drawCircle(Rouage.trait, 1.6f * u, polaire(c, 34 * u, 72f * k)) }
        }
        drawCircle(Rouage.laiton, 29 * u, c, style = Stroke(.8f * u))
        ecrire(mesure, "$votes", Offset(c.x, c.y - 3 * u), affiche((30 * u).toSp(), 800), Rouage.encre)
        ecrire(mesure, legende.uppercase(), Offset(c.x, c.y + 17 * u), machine((8 * u).toSp(), 0.sp), Rouage.encreDouce)
    }
}

class Mesure(val cle: String, val libelle: String, val nombre: Int, val lue: String)

@Composable
private fun part(mesure: Mesure, reference: Int): Float {
    val cible = if (reference == 0) 0f else mesure.nombre.toFloat() / reference
    val depart = remember { Animatable(0f) }
    LaunchedEffect(cible) { depart.animateTo(cible, spring(0.62f, 110f)) }
    return depart.value.coerceIn(0f, 1f)
}

/** Barres horizontales graduées tous les 10 %. [grand] : lues de loin par le groupe, noms et nombres aussi grands que possible. */
@Composable
fun Barres(mesures: List<Mesure>, reference: Int, modifier: Modifier = Modifier, grand: Boolean = false) {
    BoxWithConstraints(modifier) {
        if (grand) {
            val taille = min((maxHeight / mesures.size).value * .36f, maxWidth.value * .15f).dp.enSp()
            return@BoxWithConstraints Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                for (m in mesures) Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = m.lue }) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(m.libelle, Modifier.weight(1f), style = affiche(taille), maxLines = 1, softWrap = false)
                        Text("${m.nombre}", style = affiche(taille, 800))
                    }
                    Piste(part(m, reference), Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        val echelle = LocalDensity.current.fontScale
        // Assez haut : le nom au-dessus de la barre. Sinon tout sur une ligne.
        val empile = maxHeight / mesures.size >= 76.dp * echelle && maxWidth < 520.dp
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(if (empile) 12.dp else 4.dp, Alignment.CenterVertically)) {
            for (m in mesures) {
                val part = part(m, reference)
                val ligne = Modifier.weight(1f, false).clearAndSetSemantics { contentDescription = m.lue }
                if (empile) Column(ligne.heightIn(max = 150.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(m.libelle, Modifier.weight(1f), style = affiche(22.sp, 600))
                        Text("${m.nombre}", style = affiche(30.sp))
                    }
                    Piste(part, Modifier.weight(1f).fillMaxWidth())
                } else Row(ligne.heightIn(max = 64.dp * echelle), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(m.libelle, Modifier.width(104.dp * echelle), style = affiche(20.sp, 600), maxLines = 1)
                    Piste(part, Modifier.weight(1f).fillMaxHeight())
                    Text("${m.nombre}", Modifier.widthIn(min = 32.dp), style = affiche(24.sp), textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun Piste(part: Float, modifier: Modifier) = Canvas(modifier.clipToBounds()) {
    drawRoundRect(Rouage.creux, cornerRadius = CornerRadius(4.dp.toPx()))
    drawRect(Rouage.cuivre, size = Size(size.width * part, size.height))
    for (i in 1..9) drawLine(Rouage.traitFort, Offset(size.width * i / 10, size.height * .72f), Offset(size.width * i / 10, size.height), 1.dp.toPx())
}

/** Colonnes verticales : les dix notes, ou les quatre profils vus de loin. */
@Composable
fun Colonnes(mesures: List<Mesure>, reference: Int, modifier: Modifier = Modifier, grand: Boolean = false) {
    Row(modifier, Arrangement.spacedBy(if (grand && mesures.size <= 4) 16.dp else 6.dp)) {
        for (m in mesures) {
            val part = part(m, reference)
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = m.lue }) {
                val taille = minOf(maxWidth.value * if (grand) .8f else .55f, if (grand) 96f else 40f, maxHeight.value * .35f).coerceAtLeast(12f).dp.enSp()
                val nom = if (grand) min(maxWidth.value / (mesures.maxOf { it.libelle.length } * .46f), 56f).coerceAtLeast(12f).dp.enSp() else min(maxWidth.value * .5f, maxHeight.value * .2f).coerceIn(12f, 24f).dp.enSp()
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${m.nombre}", style = affiche(taille), color = if (m.nombre == 0) Rouage.encreDouce else Rouage.encre)
                    Canvas(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                        drawRoundRect(Rouage.creux, cornerRadius = CornerRadius(4.dp.toPx()))
                        val h = size.height * part
                        drawRect(Rouage.cuivre, Offset(0f, size.height - h), Size(size.width, h))
                        if (h > 0) drawRect(Rouage.laiton, Offset(0f, size.height - h), Size(size.width, min(h, 3.dp.toPx())))
                    }
                    Text(m.libelle, style = if (grand) affiche(nom, 600) else machine(nom, 0.sp), color = if (grand) Rouage.encre else Rouage.encreDouce, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private const val COURBE_MIN_MS = 5 * 60_000L // les premières minutes n'occupent pas toute la largeur

/** Moyenne dans le temps, en escalier : elle ne change qu'au moment d'un vote. */
@Composable
fun Courbe(historique: List<Changement>, maintenant: Long, description: String, nombre: (Double) -> String, modifier: Modifier = Modifier) {
    val mesure = rememberTextMeasurer()
    val heure = DateFormat.getTimeFormat(LocalContext.current)
    val points = remember(historique) { historique.mapNotNull { c -> moyenne(c.totaux)?.let { c.t to it.toFloat() } } }
    Canvas(modifier.creux().semantics { contentDescription = description }) {
        if (points.isEmpty()) return@Canvas
        val petit = machine(12.sp, 0.sp)
        val valeur = nombre(points.last().second.toDouble())
        // Marges prises sur les textes mesurés : elles suivent la police, la langue et l'échelle.
        val repere = mesure.measure("10", petit).size
        val gauche = repere.width + 16.dp.toPx(); val droite = mesure.measure(valeur, machine(14.sp, 0.sp)).size.width + 20.dp.toPx()
        val haut = repere.height * .75f; val bas = repere.height * 1.75f
        val debut = points.first().first
        val fin = maxOf(maintenant, points.last().first, debut + COURBE_MIN_MS)
        fun x(t: Long) = gauche + (t - debut).toFloat() / (fin - debut) * (size.width - gauche - droite)
        fun y(m: Float) = haut + (10 - m) / 9 * (size.height - haut - bas)
        for (n in listOf(1, 4, 7, 10)) {
            drawLine(Rouage.trait, Offset(gauche, y(n.toFloat())), Offset(size.width - droite, y(n.toFloat())), 1.dp.toPx())
            ecrire(mesure, "$n", Offset(gauche / 2, y(n.toFloat())), petit, Rouage.encreDouce)
        }
        val yHeure = size.height - repere.height * .6f
        val (h1, h2) = listOf(debut, fin).map { heure.format(Date(it)) }
        ecrire(mesure, h1, Offset(gauche + mesure.measure(h1, petit).size.width / 2, yHeure), petit, Rouage.encreDouce)
        ecrire(mesure, h2, Offset(size.width - 8.dp.toPx() - mesure.measure(h2, petit).size.width / 2, yHeure), petit, Rouage.encreDouce)
        val trace = Path().apply {
            moveTo(x(points[0].first), y(points[0].second))
            for ((t, m) in points.drop(1)) { lineTo(x(t), y(points[points.indexOfFirst { it.first == t } - 1].second)); lineTo(x(t), y(m)) }
            lineTo(x(maxOf(maintenant, points.last().first)), y(points.last().second))
        }
        drawPath(trace, Rouage.cuivre, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val bout = Offset(x(maxOf(maintenant, points.last().first)), y(points.last().second))
        drawCircle(Rouage.cuivre, 5.dp.toPx(), bout)
        ecrire(mesure, valeur, Offset(size.width - droite / 2 + 4.dp.toPx(), bout.y), machine(14.sp, 0.sp), Rouage.encre)
    }
}

/** QR code sombre sur clair : beaucoup de téléphones ne lisent pas l'inverse. */
@Composable
fun CodeQr(contenu: String, description: String, modifier: Modifier = Modifier) {
    val matrice = remember(contenu) { Encoder.encode(contenu, ErrorCorrectionLevel.M).matrix }
    Box(modifier.aspectRatio(1f).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(Rouage.encre, cornerRadius = CornerRadius(4.dp.toPx()))
            val pas = size.minDimension / (matrice.width + 2 * 4)
            for (y in 0 until matrice.height) for (x in 0 until matrice.width) if (matrice[x, y].toInt() == 1)
                drawRect(Rouage.creux, Offset((x + 4) * pas, (y + 4) * pas), Size(pas + .5f, pas + .5f))
        }
    }
}
