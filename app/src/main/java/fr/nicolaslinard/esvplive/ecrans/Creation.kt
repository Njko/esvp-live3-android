package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.NOM_MAX
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.nettoyerNom
import fr.nicolaslinard.esvplive.ui.BoutonIcone
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.Volets
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import fr.nicolaslinard.esvplive.ui.creux

/** Un nom, un bouton. Le reste est à savoir avant de créer. [creer] rend faux si l'appareil n'a pas pu enregistrer. */
@Composable
fun Creation(outil: Outil, retour: () -> Unit, creer: (String) -> Boolean) {
    var nom by rememberSaveable { mutableStateOf("") }
    var erreur by rememberSaveable { mutableStateOf<Int?>(null) }
    val entree = remember { FocusRequester() }
    fun valider() {
        val propre = nettoyerNom(nom)
        erreur = if (propre.isEmpty()) R.string.creation_erreur_nom else if (creer(propre)) null else R.string.creation_erreur_stockage
        if (erreur != null) entree.requestFocus()
    }
    @Composable
    fun Formulaire(m: Modifier) = Column(m, Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BoutonIcone(R.drawable.ic_retour, stringResource(R.string.retour), retour, Modifier.offset(x = (-12).dp))
            Column {
                Cote(stringResource(nomOutil(outil)))
                Text(stringResource(R.string.creation_titre), style = affiche(28.sp))
            }
        }
        ChampNom(nom, erreur != null, Modifier.focusRequester(entree), ::valider) { nom = it; erreur = null }
        erreur?.let { Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = Rouage.signal, style = courant(16.sp, FontWeight.Bold)) }
        Levier(stringResource(R.string.creation_bouton), ::valider, Modifier.fillMaxWidth().heightIn(min = 56.dp), Genre.LAITON, taille = 20.sp)
    }
    // Clavier ouvert dans une petite fenêtre : le formulaire défile plutôt que d'être coupé.
    Volets(
        premier = { Formulaire(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) },
        second = { forme -> Savoir(Modifier.fillMaxSize().padding(top = if (forme == Forme.LIGNE) 56.dp else 0.dp)) },
    ) { forme ->
        if (forme == Forme.PETIT) Formulaire(Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(24.dp)) {
            Formulaire(Modifier.fillMaxWidth())
            Savoir(Modifier.fillMaxWidth())
        }
    }
    LaunchedEffect(Unit) { entree.requestFocus() }
}

@Composable
private fun ChampNom(nom: String, erreur: Boolean, modifier: Modifier, valider: () -> Unit, changer: (String) -> Unit) {
    val description = stringResource(R.string.creation_nom)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Cote(description)
        BasicTextField(
            nom, { changer(it.take(NOM_MAX)) }, modifier.fillMaxWidth().semantics { contentDescription = description },
            textStyle = courant(20.sp).copy(color = Rouage.encre), singleLine = true, cursorBrush = SolidColor(Rouage.laiton),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { valider() },
            decorationBox = { champ ->
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).creux().border(2.dp, if (erreur) Rouage.signal else Rouage.traitFort, RoundedCornerShape(4.dp)).padding(16.dp, 12.dp), Alignment.CenterStart) { champ() }
            },
        )
    }
}

@Composable
private fun Savoir(modifier: Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    Cote(stringResource(R.string.creation_avant))
    Points()
}

/** Les limites d'une session sans serveur, dites avant de créer et dans l'aide. */
@Composable
fun Points() {
    for (point in listOf(R.string.creation_limite, R.string.creation_ouverte, R.string.creation_appareil, R.string.creation_exporter)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("—", color = Rouage.laiton, style = courant(17.sp), modifier = Modifier.semantics { contentDescription = "" })
        Text(stringResource(point), style = courant(17.sp))
    }
}
