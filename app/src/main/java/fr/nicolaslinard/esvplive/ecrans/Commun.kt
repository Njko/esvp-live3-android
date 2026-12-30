package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.total
import fr.nicolaslinard.esvplive.ui.Mesure
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import java.text.NumberFormat
import java.util.Locale

fun nomOutil(o: Outil) = if (o == Outil.ESVP) R.string.esvp_nom else R.string.humeur_nom

fun nomProfil(p: String) = when (p) {
    "EXPLORER" -> R.string.explorer
    "SHOPPER" -> R.string.shopper
    "VACATIONER" -> R.string.vacationer
    else -> R.string.prisoner
}

fun phraseProfil(p: String) = when (p) {
    "EXPLORER" -> R.string.explorer_phrase
    "SHOPPER" -> R.string.shopper_phrase
    "VACATIONER" -> R.string.vacationer_phrase
    else -> R.string.prisoner_phrase
}

@Composable
fun langue(): Locale = LocalConfiguration.current.locales[0]

/** Une décimale, comme sur le site : « 7,3 ». */
fun formaterNote(n: Double, langue: Locale): String =
    NumberFormat.getInstance(langue).apply { minimumFractionDigits = 1; maximumFractionDigits = 1 }.format(n)

@Composable
fun mesures(session: Session): List<Mesure> = session.totaux.map { (cle, n) ->
    val nom = if (session.outil == Outil.ESVP) stringResource(nomProfil(cle)) else cle
    val lu = if (session.outil == Outil.ESVP) nom else stringResource(R.string.humeur_niveau, cle)
    Mesure(cle, nom, n, "$lu : ${pluralStringResource(R.plurals.n_votes, n, n)}")
}

/** Ce qui empêche la session de bien marcher. Lu par TalkBack dès que le texte change. */
@Composable
fun Alerte(texte: String, modifier: Modifier = Modifier, taille: TextUnit = 16.sp) = Row(
    modifier.fillMaxWidth().background(Rouage.signalDoux).drawBehind { drawRect(Rouage.signal, size = Size(4.dp.toPx(), size.height)) }
        .padding(16.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Assertive },
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Text("!", style = affiche(22.sp, 800), color = Rouage.signal)
    Text(texte, style = courant(taille))
}

/** ESVP : part du groupe. Mood Swing : la note la plus choisie, pour que dix colonnes restent comparables. */
fun reference(session: Session) = if (session.outil == Outil.ESVP) session.totaux.total else session.totaux.values.max()
