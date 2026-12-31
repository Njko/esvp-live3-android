@file:OptIn(ExperimentalMaterial3Api::class)

package fr.nicolaslinard.esvplive.ecrans

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.Adresses
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.PROFILS
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant

/** Ce qui sort de la tâche en cours : aide, liste des sessions, actions rares. Peut défiler. */
@Composable
fun Feuille(@StringRes titre: Int, fermer: () -> Unit, contenu: @Composable () -> Unit) = ModalBottomSheet(
    fermer, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Rouage.releve, contentColor = Rouage.encre,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp, 0.dp, 24.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(titre), Modifier.semantics { heading() }, style = affiche(28.sp))
        contenu()
    }
}

@Composable
fun ListeSessions(sessions: List<Session>, ouvrir: (String) -> Unit) {
    for (s in sessions) Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { ouvrir(s.code) }.background(Rouage.creux).padding(16.dp, 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.nom, style = courant(18.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Cote(stringResource(nomOutil(s.outil)))
        }
        Cote(s.code, couleur = Rouage.laiton)
    }
}

@Composable
fun Aide(ouvrir: (String) -> Unit, licences: () -> Unit) {
    @Composable
    fun Partie(titre: Int, vararg textes: Int) {
        Text(stringResource(titre), Modifier.padding(top = 8.dp).semantics { heading() }, style = affiche(22.sp))
        for (t in textes) Text(stringResource(t))
    }
    Partie(R.string.esvp_nom, R.string.esvp_description)
    for (p in PROFILS) Text("${stringResource(nomProfil(p))} : ${stringResource(phraseProfil(p))}", color = Rouage.encreDouce)
    Partie(R.string.humeur_nom, R.string.humeur_description)
    Partie(R.string.anonymat_titre, R.string.anonymat)
    Partie(R.string.creation_avant)
    Points()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // ponytail: avant Android 13, l'app suit la langue du téléphone ; ajouter un choix propre à l'app si on le demande.
        val langues = LocalContext.current.getSystemService(LocaleManager::class.java)
        Partie(R.string.langue)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((cle, nom) in listOf("fr" to "Français", "en" to "English")) Levier(
                nom, { langues.applicationLocales = LocaleList.forLanguageTags(cle) }, Modifier.weight(1f),
                if (langue().language == cle) Genre.LAITON else Genre.NORMAL,
            )
        }
    }
    Levier(stringResource(R.string.confidentialite), { ouvrir(Adresses.CONFIDENTIALITE) }, Modifier.fillMaxWidth())
    Levier(stringResource(R.string.mentions), { ouvrir(Adresses.MENTIONS) }, Modifier.fillMaxWidth())
    Levier(stringResource(R.string.licences), licences, Modifier.fillMaxWidth())
    Levier(stringResource(R.string.sources), { ouvrir(Adresses.SOURCES) }, Modifier.fillMaxWidth())
}

/** Question avant un geste qui coupe ou efface. */
@Composable
fun Confirmation(titre: String, texte: String, oui: String, non: String, danger: Boolean, annuler: () -> Unit, confirmer: () -> Unit) = AlertDialog(
    annuler,
    confirmButton = { Levier(oui, confirmer, genre = if (danger) Genre.DANGER else Genre.NORMAL) },
    dismissButton = { Levier(non, annuler, genre = Genre.LAITON) },
    title = { Text(titre, style = affiche(28.sp)) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(texte) } },
    containerColor = Rouage.releve, titleContentColor = Rouage.encre, textContentColor = Rouage.encre,
)
