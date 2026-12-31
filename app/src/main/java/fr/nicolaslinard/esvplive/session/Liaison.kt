package fr.nicolaslinard.esvplive.session

import android.content.Context
import fr.nicolaslinard.trystero.Salle
import fr.nicolaslinard.trystero.ServeurTurn
import fr.nicolaslinard.trystero.Trystero
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Accès aux salles d'une session, avec les mêmes réglages que le site (js/relais.js, js/turn.js). */
class Liaison(
    val rejoindre: (String) -> Salle, val reveiller: () -> Unit = {}, val fermer: () -> Unit = {},
    /** Faux quand aucun relais ne répond : personne ne peut entrer, mais les liaisons déjà ouvertes tiennent. */
    val joignable: StateFlow<Boolean> = MutableStateFlow(true),
) {

    companion object {
        private const val APP_ID = "njko.github.io/esvp-live"
        private val RELAIS = listOf(
            "wss://relay.primal.net",
            "wss://relay.nostr.net",
            "wss://relay.snort.social",
            "wss://nostr-pub.wellorder.net",
            "wss://relay.ditto.pub",
        )

        // Clé publique par nature, déjà dans le JavaScript du site : elle ne donne que des identifiants TURN.
        private const val TURN = "https://prono-party.metered.live/api/v1/turn/credentials?apiKey=91cc5302388a11d2151bb7ce5e06ebaa342e"
        private const val TURN_VALIDITE_MS = 6 * 3600 * 1000L

        private val client by lazy { OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build() }
        @Volatile private var turn: Pair<Long, List<ServeurTurn>>? = null

        /** Le code sert de mot de passe à la mise en relation. [scope] : un seul fil. */
        suspend fun ouvrir(contexte: Context, code: String, scope: CoroutineScope) =
            Trystero(contexte, APP_ID, code, RELAIS, serveursTurn(), client, scope).let { t ->
                Liaison({ nom -> t.rejoindre("$code-$nom") }, t::reveiller, t::fermer, t.joignable)
            }

        /** Sans TURN (panne, quota épuisé), la liaison se fait quand même si un chemin direct existe. */
        private suspend fun serveursTurn(): List<ServeurTurn> = withContext(Dispatchers.IO) {
            turn?.takeIf { System.currentTimeMillis() < it.first }?.let { return@withContext it.second }
            try {
                client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build().newCall(Request.Builder().url(TURN).build()).execute().use { reponse ->
                    if (!reponse.isSuccessful) return@use emptyList()
                    lireTurn(Json.parseToJsonElement(reponse.body.string()))
                        .also { if (it.isNotEmpty()) turn = System.currentTimeMillis() + TURN_VALIDITE_MS to it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

        internal fun lireTurn(reponse: JsonElement): List<ServeurTurn> = (reponse as? JsonArray).orEmpty().mapNotNull { s ->
            fun texte(v: JsonElement?) = (v as? JsonPrimitive)?.takeIf { it.isString }?.content
            val o = s as? JsonObject ?: return@mapNotNull null
            val adresses = ((o["urls"] as? JsonArray) ?: listOfNotNull(o["urls"])).mapNotNull(::texte)
                .filter { it.startsWith("turn:", true) || it.startsWith("turns:", true) }
            if (adresses.isEmpty()) null
            else ServeurTurn(adresses, texte(o["username"]) ?: return@mapNotNull null, texte(o["credential"]) ?: return@mapNotNull null)
        }.take(8)
    }
}
