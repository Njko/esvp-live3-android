package fr.nicolaslinard.esvplive

import android.os.Bundle
import android.os.LocaleList
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import fr.nicolaslinard.esvplive.ecrans.Accueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAccueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAnimation
import fr.nicolaslinard.esvplive.ecrans.Animation
import fr.nicolaslinard.esvplive.ecrans.FaceAuGroupe
import fr.nicolaslinard.esvplive.ecrans.Vote
import fr.nicolaslinard.esvplive.ecrans.VueAnimation
import fr.nicolaslinard.esvplive.session.Changement
import fr.nicolaslinard.esvplive.session.Inscrit
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.Participant
import fr.nicolaslinard.esvplive.session.Profil
import fr.nicolaslinard.esvplive.session.Session
import fr.nicolaslinard.esvplive.session.compter
import fr.nicolaslinard.esvplive.ui.LocalPli
import fr.nicolaslinard.esvplive.ui.Pli
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.ThemeAtelier
import fr.nicolaslinard.esvplive.ui.suivrePli
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.launch

/** adb shell am start -n …/.MaquetteActivity --es ecran animation --es outil humeur --es pli h:400:440 --es langue en */
class MaquetteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val e = intent
        e.getStringExtra("langue")?.let { resources.configuration.setLocales(LocaleList.forLanguageTags(it)); @Suppress("DEPRECATION") resources.updateConfiguration(resources.configuration, resources.displayMetrics) }
        val outil = if (e.getStringExtra("outil") == "humeur") Outil.HUMEUR else Outil.ESVP
        val votes = if (outil == Outil.ESVP) "EEEEESSSSSSSSVVVP".map { c -> outil.choix.first { it[0] == c } }
        else listOf(5, 4, 6, 3, 6, 7, 7, 7, 8, 8, 8, 9, 8, 7, 9, 10, 8).map { "$it" }
        // --es heure 10:00 : pour les captures, l'heure de la barre d'état en mode démonstration.
        val fin = e.getStringExtra("heure")?.let { LocalTime.parse(it).atDate(LocalDate.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() } ?: System.currentTimeMillis()
        val session = Session("K7PX4M", e.getStringExtra("nom") ?: "Rétrospective d’équipe", outil, participants = votes.map { Inscrit("", "", it) },
            historique = if (outil == Outil.ESVP) emptyList() else votes.indices.map { Changement(fin - (17 - it) * 97_000L, compter(votes.take(it + 1), outil)) })
        val simule = e.getStringExtra("pli")?.split(":")?.let { (sens, a, b) -> Pli(sens[0] == 'v', sens.length > 1, a.toInt().dp, b.toInt().dp) }
        // --ez double true : vrai deuxième écran (externe ou branché), partagé avec l'écran principal.
        var montres by mutableStateOf(e.getBooleanExtra("montres", false))
        var reveles by mutableStateOf(e.getBooleanExtra("reveles", false))
        val dehors: @Composable () -> Unit = { ThemeAtelier { Box(Modifier.fillMaxSize().background(Rouage.surface)) { FaceAuGroupe(VueAnimation(session, 21, false, fin), reveles, Modifier.padding(16.dp).safeDrawingPadding()) } } }
        val face = if (e.getBooleanExtra("double", false)) Face(listOf(EcranExterne(this, dehors), EcranBranche(this, dehors)), lifecycleScope) else null
        if (face != null) lifecycleScope.launch { face.etat.collect { Log.i("Face", "$it"); if (!it.ouverte) reveles = false } }
        setContent {
            ThemeAtelier {
                val reel = suivrePli(this)
                CompositionLocalProvider(LocalPli provides (simule ?: reel)) {
                    Box(Modifier.fillMaxSize().background(Rouage.surface)) {
                        when (e.getStringExtra("ecran")) {
                            "animation", "face" -> {
                                val double = face?.etat?.collectAsState()?.value
                                val vue = VueAnimation(session, 21, montres, fin, if (double != null) double.ouverte.takeIf { double.disponible } else if (e.hasExtra("face")) e.getBooleanExtra("face", false) else null, reveles)
                                if (e.getStringExtra("ecran") == "face") FaceAuGroupe(vue, reveles, Modifier.padding(16.dp).safeDrawingPadding())
                                else Animation(vue, ActionsAnimation(montrer = { montres = it }, reveler = { reveles = it }, face = { if (it) face?.ouvrir() else face?.fermer() }), e.getIntExtra("onglet", 0))
                            }
                            "vote" -> {
                                var profil by remember { mutableStateOf(Profil("K7PX4M", nom = session.nom, outil = outil).let { p ->
                                    e.getStringExtra("choix")?.let { c -> p.voter(c).let { it.copy(recu = it.envoye, recuA = fin) } } ?: p }) }
                                Vote(profil, Participant.Statut.RELIE, false) { c -> profil = profil.voter(c).let { it.copy(recu = it.envoye, recuA = System.currentTimeMillis()) } }
                            }
                            else -> {
                                var saisie by remember { mutableStateOf(e.getStringExtra("saisie").orEmpty()) }
                                Accueil(saisie, false, listOf("Atelier produit"), ActionsAccueil(saisir = { saisie = it }))
                            }
                        }
                    }
                }
            }
        }
    }
}
