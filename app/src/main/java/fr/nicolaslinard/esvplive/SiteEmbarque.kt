package fr.nicolaslinard.esvplive

import android.content.res.AssetManager
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Sert le site embarqué (assets/site) sous son adresse publique. Les liens et les QR codes d'invitation
 * de l'app sont ainsi ceux du site, et les deux parlent aux mêmes relais avec la même identité.
 * Rien sous njko.github.io n'est demandé au réseau : l'app ne change que par une mise à jour.
 */
class SiteEmbarque(private val assets: AssetManager) {

    init {
        // Le site enregistre un service worker ; sans ceci, WebView irait chercher celui du site en ligne.
        ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest) = repondre(request)
        })
    }

    /** Réponse pour une requête vers njko.github.io ; null laisse passer les autres (identifiants TURN). */
    fun repondre(requete: WebResourceRequest): WebResourceResponse? {
        if (requete.url.host != Adresses.HOTE) return null
        val fichier = Adresses.fichier(requete.url.path) ?: return absent()
        return try {
            WebResourceResponse(Adresses.typeMime(fichier), "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), ouvrir(fichier))
        } catch (_: IOException) {
            absent()
        }
    }

    private fun ouvrir(fichier: String): InputStream = when (fichier) {
        PONT -> assets.open("pont/android.js")
        "index.html" -> {
            val page = assets.open("site/index.html").use { it.readBytes().decodeToString() }
            ByteArrayInputStream(page.replace("</body>", "<script type=\"module\" src=\"$PONT\"></script></body>").toByteArray())
        }
        else -> assets.open("site/$fichier")
    }

    private fun absent() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private companion object {
        /** Ajouté à la page par l'app ; dans js/ pour importer les modules du site. */
        const val PONT = "js/android.js"
    }
}
