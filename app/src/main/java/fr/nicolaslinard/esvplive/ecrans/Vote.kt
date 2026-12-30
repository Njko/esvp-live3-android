package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.NIVEAUX
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.PROFILS
import fr.nicolaslinard.esvplive.session.Participant.Statut
import fr.nicolaslinard.esvplive.session.Profil
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Manometre
import fr.nicolaslinard.esvplive.ui.LocalVolet
import fr.nicolaslinard.esvplive.ui.MotsEntiers
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.Volets
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import fr.nicolaslinard.esvplive.ui.mini
import fr.nicolaslinard.esvplive.ui.plaque
import java.text.DateFormat
import java.util.Date

/** Un appui vote, un autre appui change d'avis. Le participant ne voit que la prise en compte de son vote. */
@Composable
fun Vote(profil: Profil, statut: Statut, lente: Boolean, voter: (String) -> Unit) {
    val choix = profil.envoye?.choix
    val humeur = profil.outil == Outil.HUMEUR
    @Composable
    fun Choix(forme: Forme, m: Modifier) = if (humeur) Notes(choix, m, forme, voter) else Profils(choix, m, forme, voter)
    Volets(
        premier = { forme ->
                val volet = LocalVolet.current
                // Volet bas (paysage, demi-pli) : cadran et question côte à côte. Volet haut : l'un sous l'autre.
                // Trop étroit et bas : pas de cadran, la touche choisie suffit.
                val cadran = humeur && (volet.width >= 340.dp || volet.height >= 340.dp)
                if (cadran && volet.width > volet.height * .9f) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Cadran(choix, Modifier.weight(1f))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { Question(profil, 26); Etat(profil, statut, lente); Anonymat() }
                } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                    if (cadran) Cadran(choix, Modifier.weight(1f, false).align(Alignment.CenterHorizontally))
                    Question(profil, if (volet.height < 330.dp) 26 else if (forme == Forme.TABLE) 34 else 40)
                    Etat(profil, statut, lente)
                    Anonymat()
                }
        },
        second = { forme -> Choix(forme, Modifier.fillMaxSize()) },
    ) { forme ->
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(if (forme == Forme.PETIT) 6.dp else 12.dp)) {
            if (forme != Forme.PETIT) Question(profil, 30)
            Etat(profil, statut, lente)
            if (humeur && forme != Forme.PETIT) Cadran(choix, Modifier.weight(1.25f).align(Alignment.CenterHorizontally))
            Choix(forme, Modifier.weight(1f).fillMaxWidth())
            if (forme != Forme.PETIT) Anonymat()
        }
    }
}

@Composable
private fun Question(profil: Profil, taille: Int) = Column {
    Cote(profil.nom, lignes = 1)
    Text(stringResource(if (profil.outil == Outil.ESVP) R.string.esvp_question else R.string.humeur_question).uppercase(), style = affiche(taille.sp, 800), autoSize = MotsEntiers(taille.sp))
}

@Composable
private fun Anonymat() = Text(stringResource(R.string.vote_anonyme), color = Rouage.encreDouce, style = courant(16.sp))

@Composable
private fun Etat(profil: Profil, statut: Statut, lente: Boolean) {
    val vote = profil.envoye != null
    val relie = statut == Statut.RELIE
    val texte = when {
        !vote && relie -> stringResource(if (profil.outil == Outil.ESVP) R.string.esvp_choisir else R.string.humeur_choisir)
        !vote -> stringResource(if (lente || statut == Statut.ABSENT) R.string.vote_attente_sans else R.string.vote_reconnexion)
        !profil.enAttente -> stringResource(R.string.vote_recu, DateFormat.getTimeInstance(DateFormat.MEDIUM, langue()).format(Date(profil.recuA ?: 0)))
        relie -> stringResource(R.string.vote_envoi)
        else -> stringResource(R.string.vote_attente)
    }
    val pris = vote && !profil.enAttente
    val coupe = !relie && !pris
    val fond by animateColorAsState(if (pris) Rouage.verdigrisDoux else if (coupe) Rouage.signalDoux else Rouage.creux, label = "fond")
    val trait = if (pris) Rouage.verdigris else if (coupe) Rouage.signal else Rouage.traitFort
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).drawBehind { drawRect(fond); drawRect(trait, size = Size(4.dp.toPx(), size.height)) }
            .padding(16.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Alignment.CenterStart,
    ) { Text(texte, color = if (pris) Rouage.verdigris else Rouage.encre, style = if (pris) courant(18.sp, FontWeight.Bold) else courant(16.sp)) }
}

@Composable
private fun Cadran(choix: String?, modifier: Modifier) =
    Manometre(choix?.toDouble(), choix ?: "–", stringResource(R.string.vote_choix) + (choix?.let { " : $it / 10" } ?: ""), modifier.mini(110.dp))

@Composable
private fun Profils(choix: String?, modifier: Modifier, forme: Forme, voter: (String) -> Unit) {
    val haptique = LocalHapticFeedback.current
    val colonnes = if (forme == Forme.UNE) 1 else 2
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        for (rang in PROFILS.chunked(colonnes)) Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            for (p in rang) Column(
                Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight().plaque(p == choix).clip(RoundedCornerShape(4.dp))
                    .selectable(p == choix, role = Role.RadioButton) { haptique.performHapticFeedback(HapticFeedbackType.Confirm); voter(p) }
                    .padding(if (LocalVolet.current.width < 340.dp) 12.dp else 24.dp, 6.dp),
                Arrangement.Center,
            ) {
                val taille = if (forme == Forme.PETIT) 22.sp else 28.sp
                Text(stringResource(nomProfil(p)), autoSize = MotsEntiers(taille), style = affiche(taille), color = if (p == choix) Rouage.laiton else Rouage.encre)
                if (forme != Forme.PETIT) Text(stringResource(phraseProfil(p)), color = if (p == choix) Rouage.encre else Rouage.encreDouce, style = courant(16.sp), autoSize = MotsEntiers(16.sp))
            }
        }
    }
}

@Composable
private fun Notes(choix: String?, modifier: Modifier, forme: Forme, voter: (String) -> Unit) {
    val haptique = LocalHapticFeedback.current
      val volet = LocalVolet.current
      val parRang = if (forme != Forme.UNE && volet.height > volet.width * 1.4f) 2 else 5 // volet étroit et haut : cinq rangs de deux
      Column(modifier, Arrangement.spacedBy(8.dp)) {
        for (rang in NIVEAUX.chunked(parRang)) Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            for (n in rang) {
                val pris = n == choix
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (pris) Rouage.laiton else Rouage.releve)
                        .border(2.dp, if (pris) Rouage.laiton else Rouage.traitFort, RoundedCornerShape(2.dp))
                        .selectable(pris, role = Role.RadioButton) { haptique.performHapticFeedback(HapticFeedbackType.Confirm); voter(n) },
                    Alignment.Center,
                ) { Text(n, style = affiche(32.sp), color = if (pris) Rouage.surface else Rouage.encre) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("1 : ${stringResource(R.string.humeur_bas)}", Modifier.weight(1f), color = Rouage.encreDouce, style = courant(16.sp))
            Text("10 : ${stringResource(R.string.humeur_haut)}", Modifier.weight(1f), color = Rouage.encreDouce, style = courant(16.sp), textAlign = TextAlign.End)
        }
      }
}
