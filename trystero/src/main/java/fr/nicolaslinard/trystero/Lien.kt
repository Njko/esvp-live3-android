package fr.nicolaslinard.trystero

/** Offre, réponse ou candidat ICE échangé pour établir une liaison. type : « offer », « answer » ou « candidate ». */
internal class Signal(val type: String, val sdp: String)

/** Liaison directe avec un pair (WebRTC en vrai, une paire en mémoire dans les tests). */
internal interface Lien {
    val descriptionLocale: String?
    val descriptionDistante: String?
    val ouvert: Boolean

    /** À appeler une fois l'écouteur prêt ; [initiateur] produit une offre. */
    fun demarrer(initiateur: Boolean, ecouteur: Ecouteur)
    fun appliquer(signal: Signal)
    fun envoyer(octets: ByteArray)
    fun fermer()

    /** Appelé dans le fil des salles, et plus du tout après fermer(). */
    interface Ecouteur {
        fun signal(signal: Signal)
        fun ouverture()
        fun trame(octets: ByteArray)
        fun fermeture()
    }
}
