package fr.nicolaslinard.esvplive.session

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.serialization.json.Json

/** Sessions animées et votes de cet appareil : un fichier JSON par session, jamais sauvegardé ailleurs. */
class Stockage(private val dossier: File) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun animation(code: String) = File(dossier, "anim-$code.json")
    private fun participation(code: String) = File(dossier, "part-$code.json")

    fun session(code: String): Session? = lire(animation(code))
    fun profil(code: String): Profil? = lire(participation(code))
    fun sauver(session: Session) = ecrire(animation(session.code), json.encodeToString(session))
    fun sauver(profil: Profil) = ecrire(participation(profil.code), json.encodeToString(profil))
    fun effacer(session: Session) = !animation(session.code).exists() || animation(session.code).delete()

    /** De la plus récente à la plus ancienne. */
    fun sessions(): List<Session> = dossier.listFiles { f -> f.name.startsWith("anim-") && f.extension == "json" }.orEmpty()
        .sortedByDescending(File::lastModified).mapNotNull { lire(it) }

    private inline fun <reified T> lire(fichier: File): T? = runCatching { json.decodeFromString<T>(fichier.readText()) }.getOrNull()

    /** Écrit à côté puis remplace : un arrêt brutal laisse l'ancienne version, jamais un fichier tronqué. */
    private fun ecrire(fichier: File, texte: String) = runCatching {
        Files.createDirectories(dossier.toPath())
        val brouillon = File(dossier, "${fichier.name}.tmp")
        FileOutputStream(brouillon).use { it.write(texte.toByteArray()); it.fd.sync() }
        Files.move(brouillon.toPath(), fichier.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }.isSuccess
}
