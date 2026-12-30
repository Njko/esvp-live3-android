package fr.nicolaslinard.esvplive.ecrans

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.ui.BoutonIcone
import fr.nicolaslinard.esvplive.ui.Cote
import fr.nicolaslinard.esvplive.ui.Forme
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.Volets
import fr.nicolaslinard.esvplive.ui.affiche
import fr.nicolaslinard.esvplive.ui.courant
import fr.nicolaslinard.esvplive.ui.LocalVolet
import fr.nicolaslinard.esvplive.ui.MotsEntiers
import fr.nicolaslinard.esvplive.ui.creux
import fr.nicolaslinard.esvplive.ui.enSp
import fr.nicolaslinard.esvplive.ui.machine
import fr.nicolaslinard.esvplive.ui.plaque

class ActionsAccueil(
    val scanner: () -> Unit = {}, val saisir: (String) -> Unit = {}, val creer: (Outil) -> Unit = {},
    val reprendre: () -> Unit = {}, val aide: () -> Unit = {},
)

/** Deux gestes : rejoindre, ou animer. [sessions] : noms des sessions de cet appareil, la dernière d'abord. */
@Composable
fun Accueil(saisie: String, erreur: Boolean, sessions: List<String>, a: ActionsAccueil) {
    Volets(
        premier = { forme ->
            val serre = serre()
            Column(Modifier.fillMaxSize()) {
                    if (!serre) Marque(a)
                    if (!serre && forme != Forme.TABLE && !(erreur && LocalVolet.current.height < 330.dp)) {
                        Spacer(Modifier.weight(1f))
                        Titre(Modifier)
                    }
                    if (!serre) Spacer(Modifier.weight(1f))
                    Rejoindre(saisie, erreur, serre, a)
                    if (!serre) Spacer(Modifier.weight(1f))
            }
        },
        second = { forme -> if (!serre()) Animer(sessions, a, Modifier.fillMaxSize().padding(top = if (forme == Forme.LIGNE) 56.dp else 0.dp)) },
    ) { forme ->
        val serre = serre()
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(if (forme == Forme.PETIT) 4.dp else 12.dp)) {
            if (forme == Forme.PETIT) {
                Rejoindre(saisie, erreur, serre, a)
                if (!serre) Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    for (o in Outil.entries) Levier(stringResource(nomOutil(o)), { a.creer(o) }, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                if (!serre) {
                    Marque(a)
                    Titre(Modifier.weight(.4f))
                }
                Rejoindre(saisie, erreur, serre, a)
                if (!serre) Animer(sessions, a, Modifier.weight(1f))
            }
        }
    }
}

/** Clavier ouvert et peu de place : il ne reste que le champ du code, jamais recréé pour garder la saisie. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun serre() = WindowInsets.isImeVisible && LocalVolet.current.height < 440.dp

@Composable
private fun Marque(a: ActionsAccueil) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Image(painterResource(R.drawable.ic_manometre), null, Modifier.offset(x = (-10).dp).size(48.dp))
    Text("ESVP LIVE", Modifier.weight(1f).offset(x = (-6).dp), style = affiche(24.sp, 800))
    BoutonIcone(R.drawable.ic_aide, stringResource(R.string.aide), a.aide, Modifier.offset(x = 12.dp), teinte = Rouage.encreDouce)
}

@Composable
private fun Titre(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.CenterStart) {
    val taille = if (LocalVolet.current.height < 330.dp) 26.sp else 36.sp
    Text(stringResource(R.string.accueil_titre).uppercase(), style = affiche(taille, 800), autoSize = MotsEntiers(taille))
}

@Composable
private fun Rejoindre(saisie: String, erreur: Boolean, serre: Boolean, a: ActionsAccueil) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    if (!serre) Levier(stringResource(R.string.scanner), a.scanner, Modifier.fillMaxWidth().heightIn(min = 56.dp), Genre.LAITON, R.drawable.ic_scanner, taille = 20.sp)
    Cote(stringResource(if (serre) R.string.rejoindre_code else R.string.ou_code), Modifier.align(Alignment.CenterHorizontally))
    ChampCode(saisie, erreur, a.saisir)
    if (erreur) Text(stringResource(R.string.rejoindre_erreur), color = Rouage.signal, style = courant(15.sp, FontWeight.Bold))
}

/** Six cases, comme une plaque de machine. La session s'ouvre dès le sixième caractère. */
@Composable
private fun ChampCode(saisie: String, erreur: Boolean, saisir: (String) -> Unit) {
    val description = stringResource(R.string.rejoindre_code)
    val taille = with(LocalDensity.current) { 26.sp.toDp() }.coerceAtMost(40.dp).enSp() // les cases ne grandissent pas
    BasicTextField(
        saisie, { saisir(it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(6)) },
        Modifier.fillMaxWidth().semantics { contentDescription = description },
        singleLine = true, cursorBrush = SolidColor(androidx.compose.ui.graphics.Color.Transparent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Ascii, ImeAction.Go),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(6) { i ->
                    val bord = when { erreur -> Rouage.signal; i == saisie.length -> Rouage.laiton; else -> Rouage.traitFort }
                    Box(Modifier.weight(1f).height(56.dp).creux().border(2.dp, bord, RoundedCornerShape(4.dp)), Alignment.Center) {
                        Text(saisie.getOrNull(i)?.toString().orEmpty(), style = machine(taille, 0.sp))
                    }
                }
            }
        },
    )
}

@Composable
private fun Animer(sessions: List<String>, a: ActionsAccueil, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    Cote(stringResource(R.string.animer))
    for (o in Outil.entries) Row(
        Modifier.weight(1f, false).heightIn(max = 220.dp).fillMaxSize().plaque().clickable(role = Role.Button) { a.creer(o) }.padding(24.dp, 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(nomOutil(o)), style = affiche(28.sp))
            Text(stringResource(if (o == Outil.ESVP) R.string.esvp_moment else R.string.humeur_moment), color = Rouage.encreDouce, style = courant())
        }
        Emblème(o, Modifier.padding(vertical = 4.dp).fillMaxHeight().heightIn(max = 88.dp).width(64.dp))
    }
    if (sessions.isNotEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = a.reprendre), verticalAlignment = Alignment.CenterVertically) {
        Text(if (sessions.size == 1) sessions[0] else "${sessions[0]} + ${sessions.size - 1}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = courant())
        Text(stringResource(R.string.reprendre).uppercase(), color = Rouage.laiton, style = affiche(18.sp))
    }
}

/** Quatre barres ou un cadran : l'outil se reconnaît avant d'être lu. */
@Composable
private fun Emblème(o: Outil, modifier: Modifier) = androidx.compose.foundation.Canvas(modifier) {
    if (o == Outil.ESVP) listOf(.45f, .9f, .65f, .3f).forEachIndexed { i, h ->
        val l = size.width / 5.5f
        val x = i * l * 1.5f
        val haut = size.height.coerceAtMost(size.width * 1.1f)
        val y0 = (size.height + haut) / 2
        drawRect(Rouage.creux, androidx.compose.ui.geometry.Offset(x, y0 - haut), androidx.compose.ui.geometry.Size(l, haut))
        drawRect(Rouage.cuivre, androidx.compose.ui.geometry.Offset(x, y0 - haut * h), androidx.compose.ui.geometry.Size(l, haut * h))
    } else {
        val r = minOf(size.width, size.height) / 2
        drawCircle(Rouage.creux, r)
        drawCircle(Rouage.laiton, r * .92f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * .14f))
        drawLine(Rouage.laiton, center, center + androidx.compose.ui.geometry.Offset(r * .42f, -r * .42f), r * .1f, androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(Rouage.laiton, r * .13f)
    }
}
