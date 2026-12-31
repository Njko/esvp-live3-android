package fr.nicolaslinard.esvplive.ecrans

import android.content.res.AssetManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.ui.BoutonIcone
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant

/** Logiciel ou police embarqué dans l'app : une ligne de assets/licences/index.txt. */
class Composant(val nom: String, val auteurs: String, val licence: String, val textes: List<String>)

fun lireComposants(index: String) = index.lines().filter { it.isNotBlank() }.map { l -> l.split("|").let { Composant(it[0], it[1], it[2], it[3].split(",")) } }

/** Paragraphes d'une licence. Les retours à la ligne d'origine, prévus pour 80 colonnes, sont défaits. */
fun paragraphes(texte: String) = texte.replace("\r", "").trim().split(Regex("\\n\\s*\\n")).map { it.replace(Regex("(?<=[^\\n]{45})\\n[ \\t]*+(?![*•-]|\\(?[a-z0-9]{1,2}[.)])"), " ").trim() }

private fun AssetManager.lire(nom: String) = open("licences/$nom.txt").bufferedReader().use { it.readText() }

/** Licences de tout ce que l'app embarque, lisibles sans connexion. */
@Composable
fun Licences(retour: () -> Unit) {
    val fichiers = LocalContext.current.assets
    val composants = remember { lireComposants(fichiers.lire("index")) }
    var ouvert by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp).wrapContentWidth().widthIn(max = 720.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BoutonIcone(R.drawable.ic_retour, stringResource(R.string.retour), retour)
            Text(stringResource(R.string.licences), Modifier.semantics { heading() }, style = affiche(28.sp))
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(stringResource(R.string.licences_texte), Modifier.padding(bottom = 8.dp), style = courant(17.sp)) }
            for (c in composants) {
                val deplie = ouvert == c.nom
                val basculer = { ouvert = if (deplie) null else c.nom }
                item(c.nom) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = basculer)
                            .semantics { if (deplie) collapse { basculer(); true } else expand { basculer(); true } }.padding(vertical = 8.dp),
                    ) {
                        Text(c.nom, color = if (deplie) Rouage.laiton else Rouage.encre, style = courant(18.sp, FontWeight.Bold))
                        Text(c.auteurs, color = Rouage.encreDouce, style = courant(15.sp))
                        Cote(if (c.licence == "Domaine public") stringResource(R.string.domaine_public) else c.licence)
                    }
                }
                if (deplie) items(c.textes.flatMap { paragraphes(fichiers.lire(it)) }) { Text(it, Modifier.padding(start = 12.dp), style = courant(15.sp)) }
            }
        }
    }
}
