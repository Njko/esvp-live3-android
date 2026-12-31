package fr.nicolaslinard.esvplive

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import fr.nicolaslinard.esvplive.ecrans.Accueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAccueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAnimation
import fr.nicolaslinard.esvplive.ecrans.Animation
import fr.nicolaslinard.esvplive.ecrans.Attente
import fr.nicolaslinard.esvplive.ecrans.Creation
import fr.nicolaslinard.esvplive.ecrans.FaceAuGroupe
import fr.nicolaslinard.esvplive.ecrans.Message
import fr.nicolaslinard.esvplive.ecrans.Vote
import fr.nicolaslinard.esvplive.ecrans.VueAnimation
import fr.nicolaslinard.esvplive.session.Changement
import fr.nicolaslinard.esvplive.session.Inscrit
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Participant.Statut
import fr.nicolaslinard.esvplive.session.Profil
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.compter
import fr.nicolaslinard.esvplive.ui.LocalPli
import fr.nicolaslinard.esvplive.ui.Pli
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.ThemeAtelier
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Chaque écran, dans chaque format, en français et en anglais, à plusieurs tailles de police : aucun texte coupé ni
 * recouvert, aucun défilement à la taille normale, cibles d'au moins 48 dp, boutons lisibles par TalkBack ; aucun
 * instrument dessiné (roue, jauge, courbe, QR code) sur un texte, un bouton, un autre instrument, une barre système ou le pli.
 * Les textes dessinés dans les instruments ne sont pas vus par ce test : les relire sur des captures.
 */
class FormatsTest {
    @get:Rule val regle = createAndroidComposeRule<ComponentActivity>()

    private class Format(val nom: String, val largeur: Int, val hauteur: Int, val pli: Pli? = null, val clavier: Int = 0)
    private class Ecran(val nom: String, val saisie: Boolean = false, val contenu: @Composable () -> Unit)
    private class Cas(val ecran: Ecran, val format: Format, val langue: String, val police: Float) {
        override fun toString() = "${ecran.nom} · ${format.nom} · $langue · $police"
    }

    private val formats = listOf(
        Format("téléphone", 411, 914), Format("petit", 360, 640), Format("paysage", 914, 411), Format("petit paysage", 640, 360),
        Format("Fold fermé", 374, 841), Format("Fold ouvert", 841, 701, Pli(true, false, 420.dp, 420.dp)),
        Format("Flip ouvert", 411, 960, Pli(false, false, 480.dp, 480.dp)), Format("Flip demi plié", 411, 960, Pli(false, true, 480.dp, 480.dp)),
        // Posés à demi pliés en paysage : deux volets larges et bas. Pixel Fold, puis un Fold plus petit.
        Format("Fold demi plié", 883, 851, Pli(false, true, 426.dp, 426.dp)), Format("petit Fold demi plié", 841, 701, Pli(false, true, 350.dp, 350.dp)),
        Format("Fold en livre", 851, 883, Pli(true, true, 426.dp, 426.dp)), Format("Flip demi plié paysage", 960, 411, Pli(true, true, 480.dp, 480.dp)),
        Format("Flip externe", 380, 360), Format("moitié d'écran", 411, 440),
        Format("tablette", 1280, 800), Format("tablette portrait", 800, 1280),
        Format("clavier", 411, 914, clavier = 300), Format("petit clavier", 360, 640, clavier = 260), Format("paysage clavier", 914, 411, clavier = 200),
    )

    private val fin = 1_790_000_000_000
    private val nom = "Rétrospective d’équipe du trimestre"
    private fun session(outil: Outil): Session {
        val votes = if (outil == Outil.ESVP) "EEEEESSSSSSSSVVVP".map { c -> outil.choix.first { it[0] == c } } else listOf(6, 7, 7, 8, 8, 8, 9, 5, 4, 8, 7, 9, 10, 6, 7, 3, 8).map { "$it" }
        return Session("K7PX4M", nom, outil, participants = votes.map { Inscrit("", "", it) },
            historique = if (outil == Outil.ESVP) emptyList() else votes.indices.map { Changement(fin - (17 - it) * 97_000L, compter(votes.take(it + 1), outil)) })
    }

    private val alertes = listOf(R.string.alerte_liaison, R.string.alerte_sauvegarde, R.string.alerte_reseau, R.string.alerte_complet, R.string.alerte_relais)
    private val ecrans by lazy { buildList {
        add(Ecran("accueil", true) { Accueil("", false, listOf(nom, "x"), ActionsAccueil()) })
        add(Ecran("accueil, code faux", true) { Accueil("K7PX0O", true, emptyList(), ActionsAccueil()) })
        for (m in Message.entries) add(Ecran("attente $m") { Attente(m, "K7PX4M", {}, {}) })
        for (o in Outil.entries) {
            val s = session(o)
            add(Ecran("création $o", true) { Creation(o, {}) { true } })
            add(Ecran("inviter $o") { Animation(VueAnimation(s, 21, false, fin, false), ActionsAnimation()) })
            for (alerte in alertes) {
                add(Ecran("résultats $o, ${regle.activity.resources.getResourceEntryName(alerte)}") { Animation(VueAnimation(s, 21, true, fin, null, alerte = stringResource(alerte)), ActionsAnimation(), 1) })
                add(Ecran("inviter $o, ${regle.activity.resources.getResourceEntryName(alerte)}") { Animation(VueAnimation(s, 21, false, fin, null, alerte = stringResource(alerte)), ActionsAnimation()) })
            }
            for (montres in listOf(false, true)) add(Ecran("résultats $o $montres") { Animation(VueAnimation(s, 21, montres, fin, montres), ActionsAnimation(), 1) })
            for (choix in listOf(null, o.choix.last())) for (statut in listOf(Statut.RELIE, Statut.ABSENT)) {
                val p = Profil("K7PX4M", nom = nom, outil = o).let { p -> if (choix == null) p else p.voter(choix).let { it.copy(recu = it.envoye, recuA = fin) } }
                add(Ecran("vote $o $choix $statut") { Vote(p, statut, statut == Statut.ABSENT) {} })
            }
            for (reveles in listOf(false, true)) add(Ecran("groupe $o $reveles") {
                FaceAuGroupe(VueAnimation(s, 21, false, fin), reveles, Modifier.padding(16.dp).safeDrawingPadding())
            })
        }
    } }

    @Test fun policeNormale() = verifier(1f)
    @Test fun policeAgrandie() = verifier(1.3f)
    /** À 200 %, défiler est admis ; couper un texte ne l'est pas. */
    @Test fun policeDoublee() = verifier(2f)

    private fun verifier(police: Float) {
        var cas by mutableStateOf<Cas?>(null)
        regle.mainClock.autoAdvance = false
        regle.setContent { cas?.let { c -> key(c) { Presenter(c) } } }
        val defauts = mutableListOf<String>()
        for (e in ecrans) for (f in formats.filter { it.clavier == 0 || e.saisie }) for (l in listOf("fr", "en")) {
            val c = Cas(e, f, l, police)
            regle.runOnUiThread { cas = c }
            regle.mainClock.advanceTimeBy(3_000)
            examiner(police, f, surPli = !e.nom.startsWith("groupe")).forEach { defauts += "$c : $it" }
        }
        defauts.forEach { Log.e("Formats", it) }
        assertTrue("${defauts.size} défaut(s), voir logcat (Formats) :\n${defauts.take(20).joinToString("\n")}", defauts.isEmpty())
    }

    @Composable
    private fun Presenter(c: Cas) = DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(c.format.largeur.dp, c.format.hauteur.dp)) then
            DeviceConfigurationOverride.FontScale(c.police) then DeviceConfigurationOverride.Locales(LocaleList(c.langue)),
    ) {
        val barres = with(LocalDensity.current) {
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 28.dp.roundToPx(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 24.dp.roundToPx()))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, c.format.clavier.dp.roundToPx()))
                .setVisible(WindowInsetsCompat.Type.ime(), c.format.clavier > 0).build()
        }
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(barres)) {
            densite = LocalDensity.current.density
            ThemeAtelier {
                CompositionLocalProvider(LocalPli provides c.format.pli) { Box(Modifier.fillMaxSize().background(Rouage.surface)) { c.ecran.contenu() } }
            }
        }
    }

    private var densite = 1f

    /** hasVisualOverflow réagit à un pixel d'arrondi : on mesure. */
    private fun coupure(t: TextLayoutResult): String? {
        val m = t.multiParagraph
        val mot = (0 until t.lineCount - 1).any { val i = t.getLineEnd(it); i in 1 until t.layoutInput.text.length && t.layoutInput.text[i - 1].isLetterOrDigit() && t.layoutInput.text[i].isLetterOrDigit() }
        val large = (0 until t.lineCount).maxOf { t.getLineRight(it) - t.getLineLeft(it) }
        return when {
            m.didExceedMaxLines || (0 until t.lineCount).any(t::isLineEllipsized) -> "texte abrégé"
            mot -> "mot coupé en deux"
            m.height - t.size.height > 2 * densite -> "texte coupé en bas de ${((m.height - t.size.height) / densite).toInt()} dp"
            large - t.size.width > 2 * densite -> "texte coupé à droite de ${((large - t.size.width) / densite).toInt()} dp"
            else -> null
        }
    }

    /** Ce qui occupe une place à l'écran. [chemin] : ses ancêtres et lui, pour ne pas comparer un bouton à son icône. */
    private class Objet(val nom: String, val place: Rect, val chemin: List<Int>, val dessin: Boolean)

    private fun examiner(police: Float, format: Format, surPli: Boolean): List<String> {
        val defauts = mutableListOf<String>()
        val textes = mutableListOf<Pair<String, Rect>>()
        val objets = mutableListOf<Objet>()
        fun parcourir(n: SemanticsNode, defile: Boolean, pages: Boolean, ancetres: List<Int> = emptyList(), dansBouton: Boolean = false) {
            val chemin = ancetres + n.id
            val complet = Rect(n.positionInRoot, n.size.toSize())
            val visible = n.boundsInRoot
            if (pages && visible.width <= 1f) return // l'autre page
            val vertical = n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            val horizontal = n.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)
            val texte = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }?.ifBlank { null }
            val dit = texte ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.ifBlank { null }
            if (police == 1.3f && vertical != null && vertical.maxValue() > 0f) Log.i("Formats", "défile à 130 % $complet")
            if (police == 1f && vertical != null && vertical.maxValue() > 0f) defauts += "défile de ${(vertical.maxValue() / densite).toInt()} dp"
            if (texte != null) {
                val mises = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(mises)
                // Seul le nom de la session, libre, peut être abrégé.
                if (!nom.equals(texte, true) && !texte.startsWith("$nom +")) mises.mapNotNull(::coupure).forEach { defauts += "$it « $texte »" }
                if (!defile) textes += texte to complet
            }
            if (dit != null && !defile && (complet.width - visible.width > 1.5f || complet.height - visible.height > 1.5f)) defauts += "sort de l'écran « $dit » $complet"
            if (n.config.contains(SemanticsActions.OnClick) && !n.config.contains(SemanticsActions.SetText)) {
                val l = n.size.width / densite; val h = n.size.height / densite
                if (l < 47.5f || h < 47.5f) defauts += "cible de ${l.toInt()} × ${h.toInt()} dp « $dit »"
                fun parle(x: SemanticsNode): Boolean = x.config.contains(SemanticsProperties.Text) || x.config.contains(SemanticsProperties.ContentDescription) || x.children.any(::parle)
                if (!parle(n)) defauts += "bouton muet $complet"
            }
            val bouton = n.config.contains(SemanticsActions.OnClick)
            // Ce qui défile est coupé au bord de son volet : seule compte la partie visible.
            if (!dansBouton && (dit != null || bouton) && !(defile && visible.isEmpty)) objets += Objet(dit ?: "bouton", if (defile) visible else complet, chemin, texte == null && !bouton)
            n.children.forEach { parcourir(it, defile || (vertical != null && vertical.maxValue() > 0f), pages || horizontal != null, chemin, dansBouton || bouton) }
        }
        regle.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { parcourir(it, false, false) }
        for (i in textes.indices) for (j in 0 until i) {
            val r = textes[i].second.intersect(textes[j].second)
            if (r.width > 3 * densite && r.height > 3 * densite) defauts += "« ${textes[i].first} » recouvre « ${textes[j].first} » de ${(r.height / densite).toInt()} dp"
        }
        // Les instruments sont dessinés : rien ne les coupe s'ils sont plus grands que leur place.
        val haut = 28 * densite; val bas = (format.hauteur - maxOf(24, format.clavier)) * densite; val jeu = 1.5f * densite
        for (d in objets.filter { it.dessin }) {
            // Roue, jauge et QR code sont carrés, hauts d'au moins 64 dp (au-dessous, « 7,1 » ne se lit plus dans la jauge) ; une colonne des résultats, haute et étroite, n'est pas concernée.
            if (abs(d.place.width - d.place.height) < 2 && d.place.height < 64 * densite) defauts += "« ${d.nom} » trop petit : ${(d.place.height / densite).toInt()} dp"
            if (d.place.top < haut - jeu || d.place.bottom > bas + jeu) defauts += "« ${d.nom} » dessiné sous une barre système ${d.place}"
            if (surPli) format.pli?.takeIf { it.demiOuvert }?.let { p ->
                val (a, b) = if (p.vertical) d.place.left to d.place.right else d.place.top to d.place.bottom
                if (a < p.debut.value * densite - jeu && b > p.fin.value * densite + jeu) defauts += "« ${d.nom} » dessiné sur le pli"
            }
            for (o in objets) if (o !== d && o.chemin.last() !in d.chemin && d.chemin.last() !in o.chemin) {
                val r = d.place.intersect(o.place)
                if (r.width > jeu && r.height > jeu) defauts += "« ${d.nom} » dessiné sur « ${o.nom} » : ${(r.width / densite).toInt()} × ${(r.height / densite).toInt()} dp"
            }
        }
        return defauts.distinct()
    }
}
