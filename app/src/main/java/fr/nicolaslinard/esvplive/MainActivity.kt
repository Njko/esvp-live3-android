package fr.nicolaslinard.esvplive

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.util.Locale

/** Unique écran : l'interface du site, et ce que le navigateur ferait autrement (pont, liens, retour, veille). */
class MainActivity : ComponentActivity() {
    private lateinit var vue: WebView
    private lateinit var site: SiteEmbarque
    private var langue = Locale.getDefault().language
    private var aEnregistrer: ByteArray? = null

    private val enregistrement = registerForActivityResult(CreateDocument("text/csv")) { destination ->
        if (destination != null) ecrire(destination)
        aEnregistrer = null
    }

    private val lecture = registerForActivityResult(ScanContract()) { resultat ->
        when {
            resultat.contents != null -> suivre(Adresses.invitation(resultat.contents))
            // Appareil photo absent ou refusé. Sans cet extra, l'utilisateur a juste fermé le lecteur.
            resultat.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true -> prevenir(R.string.scan_failed)
        }
    }

    private val retour = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (Adresses.animation(vue.url)) confirmerDepart() else reculer()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val barres = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(barres, barres)
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        site = SiteEmbarque(assets)
        vue = creerVue()
        val cadre = FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.surface))
            addView(vue, MATCH_PARENT, MATCH_PARENT)
        }
        ViewCompat.setOnApplyWindowInsetsListener(cadre) { v, marges ->
            val m = marges.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(m.left, m.top, m.right, m.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(cadre)
        onBackPressedDispatcher.addCallback(this, retour)
        // Après un arrêt par Android, on revient sur l'écran quitté ; sessions et votes sont dans le stockage.
        vue.loadUrl(savedInstanceState?.getString(ADRESSE) ?: Adresses.page(intent.dataString))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) vue.loadUrl(Adresses.page(intent.dataString))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ADRESSE, vue.url)
    }

    override fun onDestroy() {
        vue.destroy()
        super.onDestroy()
    }

    // JavaScript : seul le site embarqué est chargé, sa CSP interdit tout autre script.
    @SuppressLint("SetJavaScriptEnabled")
    private fun creerVue() = WebView(this).apply {
        setBackgroundColor(getColor(R.color.surface))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        addJavascriptInterface(Pont(), "EsvpAndroid")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = site.repondre(request)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.toString().startsWith(Adresses.ACCUEIL)) return false
                ouvrirAilleurs(request.url)
                return true
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                val anime = Adresses.animation(url)
                retour.isEnabled = anime || view.canGoBack()
                // L'écran éteint couperait la liaison de l'animateur avec les participants.
                if (anime) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                recreate()
                return true
            }
        }
    }

    private fun reculer() {
        if (vue.canGoBack()) vue.goBack() else vue.loadUrl(Adresses.ACCUEIL)
    }

    private fun confirmerDepart() {
        AlertDialog.Builder(this)
            .setTitle(texte(R.string.leave_title))
            .setMessage(texte(R.string.leave_text))
            .setPositiveButton(texte(R.string.leave)) { _, _ -> reculer() }
            .setNegativeButton(texte(R.string.stay), null)
            .show()
    }

    private fun scanner() {
        lecture.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(texte(R.string.scan_prompt))
                .setBeepEnabled(false)
                .setOrientationLocked(false)
                .addExtra(Intents.Scan.SHOW_MISSING_CAMERA_PERMISSION_DIALOG, false)
        )
    }

    private fun suivre(invitation: Adresses.Invitation) {
        when (invitation) {
            is Adresses.Invitation.Session -> vue.loadUrl(Adresses.rejoindre(invitation.code))
            is Adresses.Invitation.AutreServeur -> AlertDialog.Builder(this)
                .setTitle(texte(R.string.scan_other_title))
                .setMessage(texte(R.string.scan_other_text, invitation.hote))
                .setPositiveButton(texte(R.string.open)) { _, _ -> ouvrirAilleurs(invitation.lien.toUri()) }
                .setNegativeButton(texte(R.string.cancel), null)
                .show()
            Adresses.Invitation.Inconnue -> prevenir(R.string.scan_unknown)
        }
    }

    private fun ouvrirAilleurs(adresse: Uri) {
        if (adresse.scheme != "https" && adresse.scheme != "http") return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, adresse))
        } catch (_: ActivityNotFoundException) {
            prevenir(R.string.no_app)
        }
    }

    private fun ecrire(destination: Uri) {
        val ecrit = runCatching {
            // Contenu perdu si Android a arrêté l'app pendant le choix du dossier : on le dit, l'export se relance.
            contentResolver.openOutputStream(destination, "wt")!!.use { it.write(aEnregistrer!!) }
        }.isSuccess
        prevenir(if (ecrit) R.string.saved else R.string.save_failed)
    }

    /** Texte dans la langue choisie sur le site, qui peut différer de celle du téléphone. */
    private fun texte(id: Int, vararg parametres: Any): String {
        val reglages = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(langue)) }
        return createConfigurationContext(reglages).getString(id, *parametres)
    }

    private fun prevenir(id: Int) = Toast.makeText(this, texte(id), Toast.LENGTH_LONG).show()

    /** Fonctions appelées par assets/pont/android.js, sur un autre fil que l'écran. */
    private inner class Pont {
        @JavascriptInterface
        fun langue(choisie: String) = runOnUiThread { langue = if (choisie == "fr") "fr" else "en" }

        @JavascriptInterface
        fun scanner() = runOnUiThread { this@MainActivity.scanner() }

        @JavascriptInterface
        fun partager(message: String) = runOnUiThread {
            val envoi = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
            startActivity(Intent.createChooser(envoi, null))
        }

        @JavascriptInterface
        fun copier(texte: String) = runOnUiThread {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ESVP Live", texte))
            // Android 13 et suivants confirment déjà la copie à l'écran.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) prevenir(R.string.copied)
        }

        @JavascriptInterface
        fun enregistrer(nom: String, base64: String) = runOnUiThread {
            aEnregistrer = Base64.decode(base64, Base64.DEFAULT)
            try {
                enregistrement.launch(nom)
            } catch (_: ActivityNotFoundException) {
                aEnregistrer = null
                prevenir(R.string.save_failed)
            }
        }
    }

    private companion object {
        const val ADRESSE = "adresse"
    }
}
