package fr.nicolaslinard.esvplive

import java.net.URI

/** Adresses du site embarqué et lecture des invitations. Sans dépendance à Android, donc testable seul. */
object Adresses {
    const val HOTE = "njko.github.io"
    private const val DOSSIER = "/esvp-live3/"
    const val ACCUEIL = "https://$HOTE$DOSSIER"

    // Mêmes règles que lireCode() dans js/session.js.
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private const val LONGUEUR_CODE = 6

    /** Fichier du site embarqué pour un chemin d'URL ; null si ce chemin n'est pas dans le site. */
    fun fichier(chemin: String?): String? {
        if (chemin == null || !chemin.startsWith(DOSSIER) || ".." in chemin) return null
        return chemin.removePrefix(DOSSIER).ifEmpty { "index.html" }
    }

    fun typeMime(fichier: String): String = when (fichier.substringAfterLast('.')) {
        "html" -> "text/html"
        "js" -> "text/javascript"
        "css" -> "text/css"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "woff2" -> "font/woff2"
        "webmanifest" -> "application/manifest+json"
        else -> "application/octet-stream"
    }

    fun code(saisie: String): String? =
        saisie.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
            .takeIf { it.length == LONGUEUR_CODE && it.all { c -> c in ALPHABET } }

    /** Page à ouvrir dans l'app pour un lien du site ; l'accueil si le lien ne vise pas un écran connu. */
    fun page(lien: String?): String {
        val fragment = lien?.substringAfter('#', "").orEmpty()
        val morceaux = fragment.removePrefix("/").split('/')
        return when (morceaux[0]) {
            "rejoindre" -> morceaux.getOrNull(1)?.let(::code)?.let(::rejoindre) ?: ACCUEIL
            "esvp", "mood-swing" -> "$ACCUEIL#/${morceaux[0]}"
            else -> ACCUEIL
        }
    }

    fun rejoindre(code: String) = "$ACCUEIL#/rejoindre/$code"

    /** Vrai si cette adresse est l'écran de l'animateur. */
    fun animation(adresse: String?) = adresse?.startsWith("$ACCUEIL#/animer/") == true

    sealed interface Invitation {
        data class Session(val code: String) : Invitation
        /** Session d'une instance en mode serveur : son code n'existe que là-bas. */
        data class AutreServeur(val hote: String, val lien: String) : Invitation
        data object Inconnue : Invitation
    }

    /** Lit le contenu d'un QR code : lien d'invitation, ou code seul. */
    fun invitation(contenu: String): Invitation {
        val texte = contenu.trim()
        if (!texte.contains("://")) {
            // Un code seul s'écrit d'un bloc : « 6 lettres au milieu d'une phrase » n'en est pas un.
            return code(texte)?.takeIf { it.length == texte.length }?.let(Invitation::Session) ?: Invitation.Inconnue
        }
        val adresse = runCatching { URI(texte) }.getOrNull() ?: return Invitation.Inconnue
        val hote = adresse.host ?: return Invitation.Inconnue
        val fragment = adresse.fragment.orEmpty()
        if (adresse.scheme !in listOf("http", "https") || !fragment.startsWith("/rejoindre/")) return Invitation.Inconnue
        val code = code(fragment.removePrefix("/rejoindre/")) ?: return Invitation.Inconnue
        return if (hote == HOTE && adresse.path.orEmpty().startsWith(DOSSIER.dropLast(1))) Invitation.Session(code)
        else Invitation.AutreServeur(hote, texte)
    }
}
