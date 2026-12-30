package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.Adresses
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.moyenne
import fr.nicolaslinard.esvplive.session.total
import fr.nicolaslinard.esvplive.ui.Barres
import fr.nicolaslinard.esvplive.ui.BoutonIcone
import fr.nicolaslinard.esvplive.ui.CodeQr
import fr.nicolaslinard.esvplive.ui.Colonnes
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Courbe
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.Manometre
import fr.nicolaslinard.esvplive.ui.Roue
import fr.nicolaslinard.esvplive.ui.LocalVolet
import fr.nicolaslinard.esvplive.ui.MotsEntiers
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.Volets
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import fr.nicolaslinard.esvplive.ui.creux
import fr.nicolaslinard.esvplive.ui.mini
import fr.nicolaslinard.esvplive.ui.tenir
import fr.nicolaslinard.esvplive.ui.enSp
import fr.nicolaslinard.esvplive.ui.machine
import kotlin.math.hypot
import kotlinx.coroutines.launch

/**
 * [montres] : l'animateur a affiché les résultats sur son écran. [face] : un second écran, tourné vers le groupe, est
 * allumé ; null s'il n'y en a pas. [reveles] : l'animateur y a révélé les résultats. Les deux choix sont indépendants.
 */
data class VueAnimation(
    val session: Session, val relies: Int, val montres: Boolean, val maintenant: Long,
    val face: Boolean? = null, val reveles: Boolean = false, val alerte: String? = null,
)

class ActionsAnimation(
    val quitter: () -> Unit = {}, val plus: () -> Unit = {}, val partager: () -> Unit = {}, val copier: () -> Unit = {},
    val montrer: (Boolean) -> Unit = {}, val reveler: (Boolean) -> Unit = {}, val face: (Boolean) -> Unit = {},
)

@Composable
fun Animation(v: VueAnimation, a: ActionsAnimation, ongletInitial: Int = 0) {
    val pages = rememberPagerState(ongletInitial) { 2 } // ici pour survivre à une rotation ou à un pli
    Volets(
        premier = { forme ->
            // Posé sur la table : ce volet se dresse face à l'animateur et à ses voisins. Il ne montre les résultats que
            // sur décision ; pour un groupe assis en face, c'est l'écran externe (« Face au groupe ») qui sert.
            if (forme == Forme.TABLE) FaceAuGroupe(v, v.montres, Modifier.fillMaxSize().mini(180.dp))
            else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                BarreSession(v, a, complete = false)
                Invitation(v, a, Genre.NORMAL, Modifier.weight(1f).mini(170.dp))
            }
        },
        second = { forme ->
            if (forme == Forme.TABLE) Commandes(v, a)
            else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                val serree = v.alerte != null && LocalVolet.current.height < 330.dp // l'alerte prend la place des compteurs
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (serree) Alerte(v.alerte.orEmpty(), Modifier.weight(1f), 14.sp) else Compteurs(v, Modifier.weight(1f))
                    Outils(v, a)
                }
                if (v.alerte != null && !serree) Alerte(v.alerte)
                Resultats(v, a, Modifier.weight(1f))
            }
        },
    ) { forme ->
        if (forme == Forme.PETIT) return@Volets Column(Modifier.fillMaxSize()) {
            v.alerte?.let { Alerte(it) }
            FaceAuGroupe(v, v.montres, Modifier.weight(1f).mini(180.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { // sur une ligne, la fin serait coupée
                    val votes = v.session.totaux.total
                    Cote(pluralStringResource(R.plurals.n_votes, votes, votes))
                    Cote(pluralStringResource(R.plurals.n_relies, v.relies, v.relies))
                }
                BoutonIcone(if (v.montres) R.drawable.ic_oeil_barre else R.drawable.ic_oeil, stringResource(if (v.montres) R.string.masquer else R.string.montrer), { a.montrer(!v.montres) })
                Outils(v, a)
            }
        }
        val portee = rememberCoroutineScope()
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            BarreSession(v, a, complete = true)
            v.alerte?.let { Alerte(it) }
            Onglets(pages.currentPage) { portee.launch { pages.animateScrollToPage(it) } }
            HorizontalPager(pages, Modifier.weight(1f).mini { maxOf(240.dp.roundToPx(), quatreLignes() + 72.dp.roundToPx()) }, pageSpacing = 16.dp, beyondViewportPageCount = 1) {
                if (it == 0) Invitation(v, a, Genre.LAITON, Modifier.fillMaxSize()) else Resultats(v, a, Modifier.fillMaxSize())
            }
            Compteurs(v, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun BarreSession(v: VueAnimation, a: ActionsAnimation, complete: Boolean) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    BoutonIcone(R.drawable.ic_retour, stringResource(R.string.retour), a.quitter, Modifier.offset(x = (-12).dp))
    Column(Modifier.weight(1f)) {
        Cote(stringResource(nomOutil(v.session.outil)))
        Text(v.session.nom, style = affiche(22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (complete) Outils(v, a)
}

@Composable
private fun Outils(v: VueAnimation, a: ActionsAnimation) = Row(Modifier.offset(x = 12.dp)) {
    if (v.face != null) BoutonIcone(R.drawable.ic_face, stringResource(if (v.face) R.string.face_quitter else R.string.face), { a.face(!v.face) }, teinte = if (v.face) Rouage.laiton else Rouage.encre)
    BoutonIcone(R.drawable.ic_menu, stringResource(R.string.plus), a.plus)
}

@Composable
private fun Onglets(actif: Int, aller: (Int) -> Unit) = Row(Modifier.fillMaxWidth().creux().padding(4.dp)) {
    for ((i, titre) in listOf(R.string.inviter, R.string.resultats).withIndex()) Box(
        Modifier.weight(1f).height(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
            .background(if (i == actif) Rouage.releve else Rouage.creux)
            .clickable(role = Role.Tab) { aller(i) }.semantics { selected = i == actif },
        Alignment.Center,
    ) { Text(stringResource(titre).uppercase(), style = affiche(18.sp), color = if (i == actif) Rouage.laiton else Rouage.encreDouce) }
}

@Composable
private fun Compteurs(v: VueAnimation, modifier: Modifier = Modifier) {
    val votes = v.session.totaux.total
    Cote(pluralStringResource(R.plurals.n_votes, votes, votes) + " · " + pluralStringResource(R.plurals.n_relies, v.relies, v.relies), modifier, lignes = 6)
}

/** QR code aussi grand que la place le permet, code, et de quoi envoyer le lien. */
@Composable
private fun Invitation(v: VueAnimation, a: ActionsAnimation, genre: Genre, modifier: Modifier) = BoxWithConstraints(modifier) {
    val large = maxWidth > maxHeight * 1.05f
    val cote = min(maxHeight, maxWidth * .52f)
    val etroit = large && maxWidth - cote < 230.dp
    @Composable
    fun Details(m: Modifier) = Column(m, Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        CodeSession(v.session.code, Modifier.fillMaxWidth())
        Text(stringResource(R.string.consigne, Adresses.SITE_AFFICHE), color = Rouage.encreDouce, style = courant(16.sp), autoSize = MotsEntiers(16.sp), textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (etroit) BoutonIcone(R.drawable.ic_partager, stringResource(R.string.partager), a.partager)
            else Levier(stringResource(R.string.partager), a.partager, Modifier.weight(1f), genre, R.drawable.ic_partager)
            BoutonIcone(R.drawable.ic_copier, stringResource(R.string.copier), a.copier)
        }
    }
    if (large) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        CodeQr(Adresses.invitation(v.session.code), stringResource(R.string.animation_qr), Modifier.size(cote))
        Details(Modifier.weight(1f).fillMaxHeight().tenir())
    } else Column(Modifier.fillMaxSize().tenir(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        CodeQr(Adresses.invitation(v.session.code), stringResource(R.string.animation_qr), Modifier.weight(1f, false).mini(150.dp))
        Details(Modifier)
    }
}

/** Le code remplit la largeur : on doit le lire du fond de la salle. */
@Composable
fun CodeSession(code: String, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.mini { l -> ((l * .22f).coerceAtMost(96.dp.toPx()) * 1.35f).toInt() }) {
    val taille = (maxWidth * .22f).coerceAtMost(96.dp)
    Text(code, Modifier.fillMaxWidth(), style = machine(taille.enSp(), 0.sp), textAlign = TextAlign.Center, maxLines = 1, softWrap = false, color = Rouage.laiton)
}

/** Hauteur des quatre profils et de leurs nombres, avec leurs intervalles. */
private fun Density.quatreLignes() = (24.sp.toPx() * 1.35f * 4).toInt() + 12.dp.roundToPx()

/** Masqués, les résultats laissent place à la roue des votes ; un appui les révèle. */
@Composable
private fun Resultats(v: VueAnimation, a: ActionsAnimation, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    // Quatre lignes de texte pour les profils ; sinon un instrument et sa légende.
    val barres = v.montres && v.session.outil == Outil.ESVP
    Iris(v.montres, Modifier.weight(1f).mini { if (barres) quatreLignes() else 100.dp.roundToPx() + 40.sp.roundToPx() }) { montres ->
        if (montres) Releve(v, Modifier.fillMaxSize()) else Column(Modifier.fillMaxSize().tenir(), Arrangement.Center, Alignment.CenterHorizontally) {
            RoueDesVotes(v, Modifier.weight(1f, false).mini(72.dp).heightIn(max = 320.dp))
            Text(stringResource(R.string.prets), style = affiche(24.sp), modifier = Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.prets_texte), color = Rouage.encreDouce, style = courant(16.sp), textAlign = TextAlign.Center)
        }
    }
    Bascule(v, a, Modifier.fillMaxWidth())
}

@Composable
private fun Bascule(v: VueAnimation, a: ActionsAnimation, modifier: Modifier) =
    if (v.face == true) Column(modifier, Arrangement.spacedBy(4.dp)) {
        Cote(stringResource(if (v.reveles) R.string.face_revele else R.string.face_actif), couleur = Rouage.verdigris)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (v.reveles) Levier(stringResource(R.string.cacher), { a.reveler(false) }, Modifier.weight(1f), icone = R.drawable.ic_oeil_barre)
            else Levier(stringResource(R.string.reveler), { a.reveler(true) }, Modifier.weight(1f), Genre.LAITON, R.drawable.ic_face)
            BoutonIcone(if (v.montres) R.drawable.ic_oeil_barre else R.drawable.ic_oeil, stringResource(if (v.montres) R.string.masquer else R.string.montrer), { a.montrer(!v.montres) })
        }
    } else if (v.montres) Levier(stringResource(R.string.masquer), { a.montrer(false) }, modifier, icone = R.drawable.ic_oeil_barre)
    else Levier(stringResource(R.string.montrer), { a.montrer(true) }, modifier, Genre.LAITON, icone = R.drawable.ic_oeil)

@Composable
private fun RoueDesVotes(v: VueAnimation, modifier: Modifier) {
    val votes = v.session.totaux.total
    Roue(votes, v.relies, pluralStringResource(R.plurals.n_votes, votes, votes).substringAfter(' '),
        pluralStringResource(R.plurals.n_votes, votes, votes) + ", " + pluralStringResource(R.plurals.n_relies, v.relies, v.relies), modifier)
}

@Composable
private fun Moyenne(session: Session, modifier: Modifier) {
    val m = moyenne(session.totaux)
    val lu = m?.let { formaterNote(it, langue()) } ?: "–"
    Manometre(m, lu, "${stringResource(R.string.humeur_moyenne)} : $lu", modifier, elan = true)
}

/** Résultats complets, pour l'animateur. */
@Composable
private fun Releve(v: VueAnimation, modifier: Modifier) = BoxWithConstraints(modifier) {
    val s = v.session
    if (s.outil == Outil.ESVP) return@BoxWithConstraints Barres(mesures(s), reference(s), Modifier.fillMaxSize())
    val basse = maxHeight < 260.dp
    val langue = langue()
    @Composable
    fun Evolution(m: Modifier) = if (s.historique.isEmpty()) Text(stringResource(R.string.humeur_sans_courbe), m)
    else {
        val note = { n: Double -> formaterNote(n, langue) }
        val premiere = moyenne(s.historique.first().totaux) ?: 0.0
        Courbe(s.historique, v.maintenant, stringResource(R.string.humeur_courbe_lue, note(premiere),
            android.text.format.DateFormat.getTimeFormat(androidx.compose.ui.platform.LocalContext.current).format(java.util.Date(s.historique.first().t)), note(moyenne(s.totaux) ?: 0.0)), note, m)
    }
    // Trop étroit pour deux moitiés : les dix colonnes prennent toute la largeur.
    if (basse && maxWidth < 360.dp) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
            Moyenne(s, Modifier.fillMaxHeight())
            Evolution(Modifier.weight(1f).fillMaxHeight())
        }
        Colonnes(mesures(s), reference(s), Modifier.weight(1f).fillMaxWidth())
    } else if (basse) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
        Moyenne(s, Modifier.fillMaxHeight().weight(1f, false))
        Column(Modifier.weight(1.2f), Arrangement.spacedBy(8.dp)) {
            Colonnes(mesures(s), reference(s), Modifier.weight(1f))
            Evolution(Modifier.weight(1f).fillMaxWidth())
        }
    } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Moyenne(s, Modifier.weight(1.5f))
        Colonnes(mesures(s), reference(s), Modifier.weight(1f).fillMaxWidth())
        Evolution(Modifier.weight(1f).fillMaxWidth())
    }
}

/** Volet du bas d'un appareil posé à demi plié : ce que seul l'animateur touche. */
@Composable
private fun Commandes(v: VueAnimation, a: ActionsAnimation) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
    BarreSession(v, a, complete = true)
    v.alerte?.let { Alerte(it) }
    Row(Modifier.weight(1f), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        RoueDesVotes(v, Modifier.weight(1f).mini(96.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (v.montres) R.string.resultats else R.string.prets), style = affiche(24.sp))
            Text(pluralStringResource(R.plurals.n_relies, v.relies, v.relies), color = Rouage.encreDouce, style = courant(16.sp))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Bascule(v, a, Modifier.weight(1f))
        BoutonIcone(R.drawable.ic_partager, stringResource(R.string.partager), a.partager)
    }
}

/**
 * Ce que voit le groupe : écran externe d'un appareil pliant, moitié dressée d'un appareil à demi plié, télévision.
 * Avant la révélation, uniquement l'invitation et des nombres de votes.
 */
@Composable
fun FaceAuGroupe(v: VueAnimation, reveles: Boolean, modifier: Modifier = Modifier) = Iris(reveles, modifier) { montres ->
    if (montres) Revelation(v.session) else BoxWithConstraints(Modifier.fillMaxSize()) {
        val large = maxWidth > maxHeight * 1.05f
        val cote = if (large) min(maxHeight, maxWidth * .55f) else if (maxHeight < 560.dp) min(maxWidth, maxHeight - maxWidth * .4f) else min(maxWidth, maxHeight * .52f)
        val roue = large || maxHeight >= 560.dp // plus petit, elle prendrait la place du QR code
        if (large) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            CodeQr(Adresses.invitation(v.session.code), stringResource(R.string.animation_qr), Modifier.size(cote))
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                CodeSession(v.session.code, Modifier.fillMaxWidth())
                RoueDesVotes(v, Modifier.weight(1f, false).heightIn(max = 260.dp))
            }
        } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            CodeQr(Adresses.invitation(v.session.code), stringResource(R.string.animation_qr), Modifier.size(cote))
            CodeSession(v.session.code, Modifier.fillMaxWidth())
            if (roue) RoueDesVotes(v, Modifier.weight(1f, false).heightIn(max = 320.dp))
        }
    }
}

@Composable
private fun Revelation(s: Session) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val hauteurCadran = maxHeight * .58f
    if (s.outil == Outil.ESVP) return@BoxWithConstraints if (maxWidth > maxHeight * 1.2f) Colonnes(mesures(s), reference(s), Modifier.fillMaxSize(), grand = true)
    else Barres(mesures(s), reference(s), Modifier.fillMaxSize(), grand = true)
    if (maxWidth > maxHeight * 1.05f && maxWidth >= 480.dp) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Moyenne(s, Modifier.fillMaxHeight().weight(1f, false))
        Colonnes(mesures(s), reference(s), Modifier.weight(1f).fillMaxHeight(.8f))
    } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Moyenne(s, Modifier.heightIn(max = hauteurCadran))
        Colonnes(mesures(s), reference(s), Modifier.weight(1f).fillMaxWidth())
    }
}

/** Passage d'un contenu à l'autre par un diaphragme qui s'ouvre depuis le centre. Immédiat si les animations sont coupées. */
@Composable
private fun Iris(etat: Boolean, modifier: Modifier, contenu: @Composable (Boolean) -> Unit) = AnimatedContent(
    etat, modifier, transitionSpec = { fadeIn(tween(1)) togetherWith fadeOut(tween(550)) }, label = "iris",
) { cible ->
    val ouverture by transition.animateFloat({ tween(550, easing = FastOutSlowInEasing) }, "ouverture") { if (it == EnterExitState.PreEnter) 0f else 1f }
    Box(Modifier.fillMaxSize().clip(if (ouverture >= 1f) androidx.compose.ui.graphics.RectangleShape else Diaphragme(ouverture)).background(Rouage.surface)) { contenu(cible) }
}

private class Diaphragme(val ouverture: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = hypot(size.width, size.height) / 2 * ouverture
        return Outline.Generic(Path().apply { addOval(Rect(Offset(size.width / 2, size.height / 2), r)) })
    }
}
