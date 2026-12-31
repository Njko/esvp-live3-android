package fr.nicolaslinard.trystero

import fr.acinq.secp256k1.Secp256k1
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Clé jetable qui signe les messages passant par les relais Nostr (BIP-340). */
internal class Signataire {
    private val secret = generateSequence { ByteArray(32).also(hasard::nextBytes) }.first(Secp256k1::secKeyVerify)
    private val public = hex(Secp256k1.pubkeyCreate(secret).copyOfRange(1, 33)) // coordonnée x seule

    /** Événement Nostr prêt à envoyer. */
    fun evenement(sujet: String, contenu: String, secondes: Long = System.currentTimeMillis() / 1000): String {
        val genre = genre(sujet)
        val id = empreinte(public, secondes, genre, sujet, contenu)
        return buildJsonArray {
            add("EVENT")
            add(buildJsonObject {
                put("kind", genre)
                putJsonArray("tags") { addJsonArray { add("x"); add(sujet) } }
                put("created_at", secondes)
                put("content", contenu)
                put("pubkey", public)
                put("id", hex(id))
                put("sig", hex(Secp256k1.signSchnorr(id, secret, ByteArray(32).also(hasard::nextBytes))))
            })
        }.toString()
    }

    companion object {
        fun hex(octets: ByteArray) = octets.joinToString("") { "%02x".format(it) }

        /** Genre d'événement, dans la plage que les relais transmettent sans conserver. */
        fun genre(sujet: String): Int {
            var h = 2166136261u
            for (c in sujet) h = (h xor c.code.toUInt()) * 16777619u
            return (h % 10_000u).toInt() + 20_000
        }

        fun empreinte(public: String, secondes: Long, genre: Int, sujet: String, contenu: String) = sha256(
            buildJsonArray {
                add(0); add(public); add(secondes); add(genre)
                addJsonArray { addJsonArray { add("x"); add(sujet) } }
                add(contenu)
            }.toString()
        )
    }
}

/** Voie par laquelle des pairs qui ne sont pas encore reliés s'échangent de courts messages. */
internal interface Voie {
    fun abonner(sujet: String, ecouteur: Ecouteur)
    fun desabonner(sujet: String)
    fun publier(sujet: String, contenu: String, signataire: Signataire)

    interface Ecouteur {
        fun message(voie: Voie, sujet: String, contenu: String)
        /** La voie vient de s'ouvrir, ou de se rouvrir après une coupure. */
        fun ouverte(voie: Voie)
    }
}

/** Un relais Nostr, partagé par les salles d'une session. Tout s'exécute dans [scope], à un seul fil. */
internal class Relais(private val url: String, private val client: OkHttpClient, private val scope: CoroutineScope, private val change: () -> Unit = {}) : Voie {
    private val abonnement = identifiant(64)
    private val sujets = LinkedHashMap<String, Voie.Ecouteur>()
    private var socket: WebSocket? = null
    var ouvert = false
        private set(value) { if (field != value) { field = value; change() } }
    private var ferme = false
    private var reprise = REPRISE_MS
    private var attente: Job? = null
    private var envoiAbonnement: Job? = null
    private var pause = 0L // limite de débit annoncée par le relais
    private var pauseJusqua = 0L

    init {
        connecter()
    }

    override fun abonner(sujet: String, ecouteur: Voie.Ecouteur) {
        sujets[sujet] = ecouteur
        if (!ouvert) return
        planifierAbonnement()
    }

    override fun desabonner(sujet: String) {
        if (sujets.remove(sujet) != null && ouvert) planifierAbonnement()
    }

    override fun publier(sujet: String, contenu: String, signataire: Signataire) {
        if (ouvert && System.currentTimeMillis() >= pauseJusqua) socket?.send(signataire.evenement(sujet, contenu))
    }

    /**
     * Repart d'une connexion neuve (réseau revenu, app de retour au premier plan). Même si la précédente paraît
     * ouverte : après une coupure, elle est souvent morte sans le savoir, et le prochain contrôle peut être à 30 s.
     */
    fun reveiller() {
        if (ferme) return
        reprise = REPRISE_MS
        attente?.cancel()
        ouvert = false
        socket?.cancel()
        connecter()
    }

    fun fermer() {
        ferme = true
        ouvert = false
        attente?.cancel()
        envoiAbonnement?.cancel()
        socket?.close(1000, null)
    }

    private fun connecter() {
        val ecouteur = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = ici(webSocket) { surOuverture() }
            override fun onMessage(webSocket: WebSocket, text: String) = ici(webSocket) { surMessage(text) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = ici(webSocket) { surFermeture() }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = ici(webSocket) { surFermeture() }
        }
        socket = client.newWebSocket(Request.Builder().url(url).build(), ecouteur)
    }

    private fun ici(source: WebSocket, action: () -> Unit) {
        scope.launch { if (!ferme && source === socket) action() }
    }

    private fun surOuverture() {
        ouvert = true
        reprise = REPRISE_MS
        demander()
        sujets.values.distinct().forEach { it.ouverte(this) }
    }

    private fun surFermeture() {
        ouvert = false
        socket = null
        val delai = Random.nextLong(reprise)
        reprise = minOf(reprise * 2, REPRISE_MAX_MS)
        attente = scope.launch {
            delay(delai)
            connecter()
        }
    }

    /** Regroupe les changements de sujets faits dans la même foulée. */
    private fun planifierAbonnement(delai: Long = 0) {
        if (envoiAbonnement?.isActive == true) return
        envoiAbonnement = scope.launch {
            delay(delai)
            if (ouvert) demander()
        }
    }

    private fun demander() {
        val demande = if (sujets.isEmpty()) buildJsonArray { add("CLOSE"); add(abonnement) }
        else buildJsonArray {
            add("REQ")
            add(abonnement)
            add(buildJsonObject {
                putJsonArray("kinds") { sujets.keys.map(Signataire::genre).distinct().forEach { add(it) } }
                put("since", System.currentTimeMillis() / 1000 - 60)
                putJsonArray("#x") { sujets.keys.forEach { add(it) } }
            })
        }
        socket?.send(demande.toString())
    }

    private fun surMessage(texte: String) {
        val m = runCatching { Json.parseToJsonElement(texte) }.getOrNull() as? JsonArray ?: return
        fun mot(i: Int) = (m.getOrNull(i) as? JsonPrimitive)?.contentOrNull
        when (mot(0)) {
            "EVENT" -> {
                val evenement = m.getOrNull(2) as? JsonObject ?: return
                val contenu = (evenement["content"] as? JsonPrimitive)?.contentOrNull ?: return
                val sujet = (evenement["tags"] as? JsonArray).orEmpty().filterIsInstance<JsonArray>()
                    .firstOrNull { (it.firstOrNull() as? JsonPrimitive)?.contentOrNull == "x" }
                    ?.let { (it.getOrNull(1) as? JsonPrimitive)?.contentOrNull } ?: return
                sujets[sujet]?.message(this, sujet, contenu)
            }
            "OK" -> if ((m.getOrNull(2) as? JsonPrimitive)?.booleanOrNull == false) refus(mot(3)) else pause = 0
            "CLOSED" -> if (mot(1) == abonnement) {
                refus(mot(2))
                if (!ferme) planifierAbonnement(maxOf(REABONNEMENT_MS, pauseJusqua - System.currentTimeMillis()))
            }
        }
    }

    private fun refus(raison: String?) {
        when {
            raison == null -> {}
            raison.startsWith("rate-limited:") -> {
                pause = (pause * 2).coerceIn(PAUSE_MS, PAUSE_MAX_MS)
                pauseJusqua = System.currentTimeMillis() + pause
            }
            // Refus définitif : inutile d'insister, les autres relais suffisent.
            REFUS_DEFINITIF.containsMatchIn(raison) -> fermer()
        }
    }

    private companion object {
        const val REPRISE_MS = 3333L
        const val REPRISE_MAX_MS = 60_000L
        const val REABONNEMENT_MS = 5333L
        const val PAUSE_MS = 60_000L
        const val PAUSE_MAX_MS = 900_000L
        val REFUS_DEFINITIF = Regex("^(blocked|restricted|auth-required|pow):")
    }
}
