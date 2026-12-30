package fr.nicolaslinard.esvplive

import fr.nicolaslinard.esvplive.session.Outil
import fr.nicolaslinard.esvplive.session.lireCode
import java.net.URI

/** Adresses du site et lecture des invitations. Sans dépendance à Android, donc testable seul. */
object Adresses {
    private const val HOTE = "njko.github.io"
    private const val DOSSIER = "/esvp-live3/"
    const val SITE = "https://$HOTE$DOSSIER"
    const val SITE_AFFICHE = "njko.github.io/esvp-live3"
    private const val DEPOT = "https://$HOTE/esvp-live3-android/"
    const val CONFIDENTIALITE = "${DEPOT}confidentialite.html"
    const val MENTIONS = "${DEPOT}mentions-legales.html"
    const val SOURCES = "https://github.com/Njko/esvp-live3-android"

    fun invitation(code: String) = "$SITE#/rejoindre/$code"

    sealed interface Lien {
        data class Session(val code: String) : Lien
        data class Creation(val outil: Outil) : Lien
        /** Session d'une instance en mode serveur : son code n'existe que là-bas. */
        data class AutreServeur(val hote: String, val lien: String) : Lien
        data object Inconnu : Lien
    }

    /** Lit un lien ouvert depuis Android, ou le contenu d'un QR code : lien d'invitation, ou code seul. */
    fun lire(contenu: String?): Lien {
        val texte = contenu?.trim().orEmpty()
        if (!texte.contains("://")) {
            // Un code seul s'écrit d'un bloc : « 6 lettres au milieu d'une phrase » n'en est pas un.
            return lireCode(texte)?.takeIf { it.length == texte.length }?.let(Lien::Session) ?: Lien.Inconnu
        }
        val adresse = runCatching { URI(texte) }.getOrNull() ?: return Lien.Inconnu
        val hote = adresse.host ?: return Lien.Inconnu
        if (adresse.scheme !in listOf("http", "https")) return Lien.Inconnu
        val ici = hote == HOTE && adresse.path.orEmpty().startsWith(DOSSIER)
        val morceaux = adresse.fragment.orEmpty().removePrefix("/").split('/')
        return when (morceaux[0]) {
            "rejoindre" -> {
                val code = morceaux.getOrNull(1)?.let(::lireCode) ?: return Lien.Inconnu
                if (ici) Lien.Session(code) else Lien.AutreServeur(hote, texte)
            }
            "esvp" -> if (ici) Lien.Creation(Outil.ESVP) else Lien.Inconnu
            "mood-swing" -> if (ici) Lien.Creation(Outil.HUMEUR) else Lien.Inconnu
            else -> Lien.Inconnu
        }
    }
}
