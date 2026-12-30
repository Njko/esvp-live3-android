package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.total
import fr.nicolaslinard.esvplive.ui.Mesure
import java.text.NumberFormat
import java.util.Locale

const val SITE = "https://njko.github.io/esvp-live3/"
const val SITE_AFFICHE = "njko.github.io/esvp-live3"
fun lienInvitation(code: String) = "$SITE#/rejoindre/$code"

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

/** ESVP : part du groupe. Mood Swing : la note la plus choisie, pour que dix colonnes restent comparables. */
fun reference(session: Session) = if (session.outil == Outil.ESVP) session.totaux.total else session.totaux.values.max()
