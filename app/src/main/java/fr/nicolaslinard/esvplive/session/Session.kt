package fr.nicolaslinard.esvplive.session

import java.security.SecureRandom
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

// Règles d'une session, identiques à js/session.js et js/humeur.js du site. Kotlin pur.

const val PARTICIPANTS_MAX = 40
const val NOM_MAX = 60
val PROFILS = listOf("EXPLORER", "SHOPPER", "VACATIONER", "PRISONER")
val NIVEAUX = (1..10).map(Int::toString)

/** Un vote est toujours l'un des [choix], écrit en texte (« EXPLORER », « 7 »). */
@Serializable
enum class Outil(val cle: String, val choix: List<String>) {
    @SerialName("esvp") ESVP("esvp", PROFILS),
    @SerialName("humeur") HUMEUR("humeur", NIVEAUX);

    /** Sur le réseau, une note est un nombre et un profil un texte. */
    fun versJson(choix: String): JsonElement = if (this == HUMEUR) JsonPrimitive(choix.toInt()) else JsonPrimitive(choix)

    fun depuisJson(valeur: JsonElement?): String? {
        val p = valeur as? JsonPrimitive ?: return null
        return when {
            this == ESVP -> p.takeIf { it.isString }?.content
            p.isString -> null
            else -> p.doubleOrNull?.takeIf { it % 1 == 0.0 }?.toInt()?.toString()
        }?.takeIf { it in choix }
    }

    companion object {
        /** ESVP Live pour les sessions du site créées avant Mood Swing. */
        fun lire(valeur: JsonElement?) = entries.firstOrNull { it.cle == (valeur as? JsonPrimitive)?.content } ?: ESVP
    }
}

typealias Totaux = Map<String, Int>

@Serializable
data class Inscrit(val jeton: String, val salle: String, val vote: String? = null)

/** Totaux de Mood Swing après un changement, à l'instant [t] (ms). */
@Serializable
data class Changement(val t: Long, val totaux: Totaux)

/** Session telle que l'appareil de l'animateur l'enregistre. */
@Serializable
data class Session(
    val code: String,
    val nom: String,
    val outil: Outil,
    val hote: String = nouveauJeton(),
    val participants: List<Inscrit> = emptyList(),
    val historique: List<Changement> = emptyList(),
) {
    val totaux: Totaux get() = compter(participants.map { it.vote }, outil)
    val complete get() = participants.size >= PARTICIPANTS_MAX
}

@Serializable
data class Envoi(val choix: String, val n: Int)

/** Ce que garde l'appareil d'un participant. */
@Serializable
data class Profil(
    val code: String,
    val jeton: String = nouveauJeton(),
    val hote: String? = null,
    val nom: String = "",
    val outil: Outil = Outil.ESVP,
    val salle: String? = null,
    val envoye: Envoi? = null,
    val recu: Envoi? = null,
    val recuA: Long? = null,
) {
    val enAttente get() = envoye != null && envoye.n != recu?.n
    fun voter(choix: String) = copy(envoye = Envoi(choix, (envoye?.n ?: 0) + 1))
}

// Sans 0/O, 1/I/L : un code se dicte et se tape sans ambiguïté.
private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
private const val LONGUEUR_CODE = 6
private val hasard = SecureRandom()

fun nouveauCode() = String(CharArray(LONGUEUR_CODE) { ALPHABET[hasard.nextInt(ALPHABET.length)] })

fun lireCode(saisie: String): String? = saisie.uppercase(Locale.ROOT)
    .filter { it in 'A'..'Z' || it in '0'..'9' }
    .takeIf { it.length == LONGUEUR_CODE && it.all { c -> c in ALPHABET } }

/** Jeton aléatoire (24 caractères hexadécimaux) : appareil d'un participant, salle ou clé d'animateur. */
fun nouveauJeton() = ByteArray(12).also(hasard::nextBytes).joinToString("") { "%02x".format(it) }

private val JETON = Regex("[0-9a-f]{24}")
fun lireJeton(valeur: JsonElement?): String? = (valeur as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(JETON::matches)

private val ESPACES = Regex("[\\s\\p{Z}\\uFEFF]+")
fun nettoyerNom(saisie: String) = saisie.replace(ESPACES, " ").trim().take(NOM_MAX).trim()

fun compter(votes: List<String?>, outil: Outil): Totaux = outil.choix.associateWith { choix -> votes.count { it == choix } }

val Totaux.total get() = values.sum()

/** Moyenne au centième ; null sans vote. */
fun moyenne(totaux: Totaux): Double? {
    val votes = totaux.total
    if (votes == 0) return null
    return Math.round(100.0 * totaux.entries.sumOf { (note, n) -> note.toInt() * n } / votes) / 100.0
}

private const val MINUTE = 60_000L
/** Au-delà d'une heure sans vote, les relevés s'arrêtent : l'atelier est fini ou en pause. */
private const val RELEVES_MAX = 60

/** Changements complétés par un relevé par minute, jusqu'à l'instant donné. */
fun releves(historique: List<Changement>, jusqua: Long): List<Changement> = historique.flatMapIndexed { i, c ->
    val fin = historique.getOrNull(i + 1)?.t ?: jusqua
    listOf(c) + (1..RELEVES_MAX).map { c.t + it * MINUTE }.takeWhile { it < fin }.map { c.copy(t = it) }
}

/** Titres de colonnes et noms de profils, dans la langue de l'app. */
class TextesCsv(
    val nom: String, val date: String, val heure: String, val participants: String, val profil: String, val votes: String,
    val niveau: String, val moyenne: String, val instant: String, val nombre: String, val profils: Map<String, String>,
)

private fun champ(valeur: Any): String {
    var texte = valeur.toString()
    // Un texte n'est jamais lu comme une formule par un tableur.
    if (valeur is String && valeur.isNotEmpty() && valeur[0] in "=+-@\t\r") texte = "'$texte"
    return if (texte.any { it in "\",\n\r" }) "\"${texte.replace("\"", "\"\"")}\"" else texte
}

private fun nombre(n: Double) = if (n % 1 == 0.0) n.toLong().toString() else n.toString()

/** Même fichier que l'export du site. La marque d'encodage en tête évite qu'Excel lise mal les accents. */
fun exporterCsv(session: Session, t: TextesCsv, maintenant: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    fun ecrire(instant: Long, format: String) = DateTimeFormatter.ofPattern(format, Locale.ROOT).format(Instant.ofEpochMilli(instant).atZone(zone))
    val totaux = session.totaux
    val lignes = buildList<List<Any>> {
        add(listOf(t.nom, t.date, t.heure, t.participants))
        add(listOf(session.nom, ecrire(maintenant, "dd/MM/yyyy"), ecrire(maintenant, "HH:mm"), totaux.total))
        add(emptyList())
        if (session.outil == Outil.ESVP) {
            add(listOf(t.profil, t.votes))
            PROFILS.forEach { add(listOf(t.profils.getValue(it), totaux.getValue(it))) }
        } else {
            add(listOf(t.niveau, t.votes))
            NIVEAUX.forEach { add(listOf(it, totaux.getValue(it))) }
            add(listOf(t.moyenne, moyenne(totaux)?.let(::nombre).orEmpty()))
            add(emptyList())
            add(listOf(t.instant, t.moyenne, t.nombre) + NIVEAUX.map { "${t.niveau} $it" })
            releves(session.historique, maintenant).forEach { r ->
                add(listOf(ecrire(r.t, "dd/MM/yyyy HH:mm:ss"), moyenne(r.totaux)?.let(::nombre).orEmpty(), r.totaux.total) + NIVEAUX.map { r.totaux[it] ?: 0 })
            }
        }
    }
    return "\uFEFF" + lignes.joinToString("\n") { it.joinToString(",", transform = ::champ) } + "\n"
}

fun nomFichierCsv(session: Session, maintenant: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    val base = Normalizer.normalize(session.nom, Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^A-Za-z0-9]+"), "_").removePrefix("_").removeSuffix("_").ifEmpty { "session" }
    val prefixe = if (session.outil == Outil.ESVP) "esvp" else "mood_swing"
    return "${prefixe}_${base}_${Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()}.csv"
}
