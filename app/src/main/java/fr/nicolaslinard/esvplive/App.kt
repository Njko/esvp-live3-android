package fr.nicolaslinard.esvplive

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import fr.nicolaslinard.esvplive.Adresses.Lien
import fr.nicolaslinard.esvplive.ecrans.Accueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAccueil
import fr.nicolaslinard.esvplive.ecrans.ActionsAnimation
import fr.nicolaslinard.esvplive.ecrans.Aide
import fr.nicolaslinard.esvplive.ecrans.Animation
import fr.nicolaslinard.esvplive.ecrans.Attente
import fr.nicolaslinard.esvplive.ecrans.Confirmation
import fr.nicolaslinard.esvplive.ecrans.Creation
import fr.nicolaslinard.esvplive.ecrans.FaceAuGroupe
import fr.nicolaslinard.esvplive.ecrans.Feuille
import fr.nicolaslinard.esvplive.ecrans.Lecteur
import fr.nicolaslinard.esvplive.ecrans.Licences
import fr.nicolaslinard.esvplive.ecrans.ListeSessions
import fr.nicolaslinard.esvplive.ecrans.Message
import fr.nicolaslinard.esvplive.ecrans.Vote
import fr.nicolaslinard.esvplive.ecrans.VueAnimation
import fr.nicolaslinard.esvplive.ecrans.nomProfil
import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.PROFILS
import fr.nicolaslinard.esvplive.session.Participant.Statut
import fr.nicolaslinard.esvplive.session.Seance
import fr.nicolaslinard.esvplive.session.SeanceAnimateur
import fr.nicolaslinard.esvplive.session.SeanceParticipant
import fr.nicolaslinard.esvplive.session.TextesCsv
import fr.nicolaslinard.esvplive.session.exporterCsv
import fr.nicolaslinard.esvplive.session.lireCode
import fr.nicolaslinard.esvplive.session.nomFichierCsv
import fr.nicolaslinard.esvplive.session.total
import fr.nicolaslinard.esvplive.ui.Genre
import fr.nicolaslinard.esvplive.ui.Levier
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.ThemeAtelier
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Au-delà, on explique que le code ou le réseau peut être en cause. Même délai que le site. */
private const val LIAISON_LENTE_MS = 20_000L
private const val COURBE_MS = 15_000L

private fun Context.prevenir(texte: Int) = Toast.makeText(this, texte, Toast.LENGTH_LONG).show()

private fun Context.ouvrir(adresse: String) = try {
    startActivity(Intent(Intent.ACTION_VIEW, adresse.toUri()))
} catch (_: ActivityNotFoundException) {
    prevenir(R.string.sans_app)
}

/** Enchaînement des écrans. Tout ce qui doit survivre à l'écran est dans [Modele]. */
@Composable
fun App(m: Modele) {
    val contexte = LocalContext.current
    val seance by m.seance.collectAsState()
    val page by m.page.collectAsState()
    val demande by m.demande.collectAsState()
    val portee = rememberCoroutineScope()
    val recul = remember { Animatable(0f) }

    PredictiveBackHandler(seance != null || page != Page.ACCUEIL) { gestes ->
        try {
            gestes.collect { recul.snapTo(it.progress) }
            m.reculer()
        } catch (e: CancellationException) {
            throw e
        } finally {
            portee.launch { recul.animateTo(0f) }
        }
    }
    AnimatedContent(
        seance to page, Modifier.fillMaxSize().background(Rouage.surface).graphicsLayer { scaleX = 1 - .1f * recul.value; scaleY = scaleX; alpha = 1 - .3f * recul.value },
        transitionSpec = { fadeIn(tween(260)) + scaleIn(tween(260), .96f) togetherWith fadeOut(tween(160)) }, label = "ecran",
    ) { (s, p) ->
        when {
            s is SeanceAnimateur -> EcranAnimateur(m, s)
            s is SeanceParticipant -> EcranParticipant(m, s)
            p == Page.LICENCES -> Licences(m::reculer)
            p == Page.LECTEUR -> Lecteur(m::reculer, { contexte.prevenir(R.string.scan_failed); m.aller(Page.ACCUEIL) }) { lu ->
                if (Adresses.lire(lu) == Lien.Inconnu) contexte.prevenir(R.string.scan_unknown) else { m.aller(Page.ACCUEIL); m.suivre(Adresses.lire(lu)) }
            }
            p == Page.ESVP || p == Page.HUMEUR -> (if (p == Page.ESVP) Outil.ESVP else Outil.HUMEUR).let { o -> Creation(o, m::reculer) { m.creer(it, o) } }
            else -> EcranAccueil(m)
        }
    }
    when (val d = demande) {
        null -> {}
        is Demande.Quitter -> Confirmation(
            stringResource(R.string.quitter_titre), stringResource(R.string.quitter_texte), stringResource(R.string.quitter), stringResource(R.string.rester),
            false, m::renoncer, m::confirmer,
        )
        is Demande.Ailleurs -> Confirmation(
            stringResource(R.string.autre_titre), stringResource(R.string.autre_texte, d.lien.hote), stringResource(R.string.ouvrir), stringResource(R.string.annuler),
            false, m::renoncer,
        ) { m.renoncer(); contexte.ouvrir(d.lien.lien) }
    }
}

@Composable
private fun EcranAccueil(m: Modele) {
    val contexte = LocalContext.current
    val sessions by m.sessions.collectAsState()
    var saisie by rememberSaveable { mutableStateOf("") }
    var feuille by rememberSaveable { mutableStateOf<String?>(null) }
    Accueil(saisie, saisie.length == 6 && lireCode(saisie) == null, sessions.map { it.nom }, ActionsAccueil(
        scanner = { m.aller(Page.LECTEUR) },
        saisir = { saisie = it; lireCode(it)?.let { code -> saisie = ""; m.voter(code) } },
        creer = { m.aller(if (it == Outil.ESVP) Page.ESVP else Page.HUMEUR) },
        reprendre = { if (sessions.size == 1) m.animer(sessions[0].code) else feuille = "sessions" },
        aide = { feuille = "aide" },
    ))
    when (feuille) {
        "aide" -> Feuille(R.string.aide, { feuille = null }) { Aide(contexte::ouvrir) { feuille = null; m.aller(Page.LICENCES) } }
        "sessions" -> Feuille(R.string.sessions, { feuille = null }) { ListeSessions(sessions) { feuille = null; m.animer(it) } }
    }
}

@Composable
private fun EcranParticipant(m: Modele, s: SeanceParticipant) {
    val e by s.etat.collectAsState()
    val isolee by s.isolee.collectAsState()
    var lente by remember(s) { mutableStateOf(false) }
    LaunchedEffect(s) { delay(LIAISON_LENTE_MS); lente = true }
    // Un téléphone déjà invité garde de quoi voter sous les yeux pendant une coupure.
    val invite = e.profil.salle != null && e.profil.nom.isNotBlank()
    val message = when (e.statut) {
        Statut.RELIE -> null
        Statut.PLEIN -> Message.PLEIN
        Statut.FINIE -> Message.FINIE
        Statut.RECHERCHE, Statut.ABSENT -> if (invite) null else if (e.echecLiaison) Message.ECHEC else if (isolee) Message.PANNE else if (lente) Message.LENTE else Message.RECHERCHE
    }
    if (message == null) Vote(e.profil, e.statut, lente, s::voter) else Attente(message, s.code, m::accueil, m::rouvrir)
}

@Composable
private fun EcranAnimateur(m: Modele, s: SeanceAnimateur) {
    val contexte = LocalContext.current
    val e by s.etat.collectAsState()
    val enLigne by m.enLigne.collectAsState()
    val isolee by s.isolee.collectAsState()
    var montres by rememberSaveable(s.code) { mutableStateOf(false) }
    var reveles by remember(s) { mutableStateOf(false) }
    var feuille by rememberSaveable { mutableStateOf<String?>(null) }
    var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s) { while (true) { delay(COURBE_MS); maintenant = System.currentTimeMillis() } } // sans vote, seul le temps avance

    // L'écran éteint couperait la liaison avec les participants.
    val vue = LocalView.current
    DisposableEffect(vue) { vue.keepScreenOn = true; onDispose { vue.keepScreenOn = false } }
    val haptique = LocalHapticFeedback.current
    val votes = e.session.totaux.total
    val vus = remember(s) { intArrayOf(votes) }
    LaunchedEffect(votes) { if (votes > vus[0]) haptique.performHapticFeedback(HapticFeedbackType.SegmentTick); vus[0] = votes }

    val invitation by rememberUpdatedState(VueAnimation(e.session, e.relies ?: 0, false, maintenant))
    val portee = rememberCoroutineScope()
    val face = remember(s) {
        val activite = contexte as ComponentActivity
        val dehors: @Composable () -> Unit = {
            ThemeAtelier { Box(Modifier.fillMaxSize().background(Rouage.surface)) { FaceAuGroupe(invitation, reveles, Modifier.padding(16.dp).safeDrawingPadding()) } }
        }
        Face(listOf(EcranExterne(activite, dehors), EcranBranche(activite, dehors)), portee)
    }
    DisposableEffect(face) { onDispose { face.fermer() } }
    val dehors by face.etat.collectAsState()
    // Un écran qui se rallume montre l'invitation, jamais les résultats d'avant.
    LaunchedEffect(dehors.ouverte) { if (!dehors.ouverte) reveles = false }
    LaunchedEffect(dehors.echec) { if (dehors.echec) contexte.prevenir(R.string.face_echec) }

    val csv = TextesCsv(
        stringResource(R.string.csv_nom), stringResource(R.string.csv_date), stringResource(R.string.csv_heure), stringResource(R.string.csv_participants),
        stringResource(R.string.csv_profil), stringResource(R.string.csv_votes), stringResource(R.string.csv_niveau), stringResource(R.string.csv_moyenne),
        stringResource(R.string.csv_instant), stringResource(R.string.csv_nombre), PROFILS.associateWith { stringResource(nomProfil(it)) },
    )
    val enregistrer = rememberLauncherForActivityResult(CreateDocument("text/csv")) { destination ->
        if (destination != null) {
            val ecrit = runCatching { contexte.contentResolver.openOutputStream(destination, "wt")!!.use { it.write(exporterCsv(s.etat.value.session, csv).toByteArray()) } }.isSuccess
            contexte.prevenir(if (ecrit) R.string.enregistre else R.string.enregistre_echec)
        }
    }
    val lien = Adresses.invitation(s.code)
    val message = stringResource(R.string.invitation, lien)
    val alerte = when {
        e.echecLiaison -> R.string.alerte_liaison
        e.echecSauvegarde -> R.string.alerte_sauvegarde
        !enLigne -> R.string.alerte_reseau
        e.session.complete -> R.string.alerte_complet
        isolee -> R.string.alerte_relais
        else -> null
    }?.let { stringResource(it) }

    Animation(
        VueAnimation(e.session, e.relies ?: 0, montres, maintenant, if (dehors.disponible) dehors.ouverte else null, reveles, alerte),
        ActionsAnimation(
            quitter = m::reculer,
            plus = { feuille = "plus" },
            partager = { contexte.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), null)) },
            copier = {
                contexte.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ESVP Live", lien))
                // Android 13 et suivants confirment déjà la copie à l'écran.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) contexte.prevenir(R.string.copie)
            },
            montrer = { montres = it },
            reveler = { haptique.performHapticFeedback(HapticFeedbackType.LongPress); reveles = it },
            // Éteint, un écran branché recopie de nouveau celui-ci : les résultats se masquent d'abord.
            face = { if (it) face.ouvrir() else { montres = false; face.fermer() } },
        ),
    )
    when (feuille) {
        "plus" -> Feuille(R.string.plus, { feuille = null }) {
            Levier(stringResource(R.string.exporter), {
                feuille = null
                try { enregistrer.launch(nomFichierCsv(e.session)) } catch (_: ActivityNotFoundException) { contexte.prevenir(R.string.enregistre_echec) }
            }, Modifier.fillMaxWidth(), Genre.LAITON)
            Levier(stringResource(R.string.supprimer), { feuille = "supprimer" }, Modifier.fillMaxWidth(), Genre.DANGER)
        }
        "supprimer" -> Confirmation(
            stringResource(R.string.supprimer_titre), stringResource(R.string.supprimer_texte), stringResource(R.string.supprimer), stringResource(R.string.annuler), true, { feuille = null },
        ) { feuille = null; m.supprimer(s) { efface -> if (!efface) contexte.prevenir(R.string.supprimer_echec) } }
    }
}
