package fr.nicolaslinard.trystero

import android.content.Context
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/** Serveur TURN : relaie les données quand aucun chemin direct n'existe. */
class ServeurTurn(val adresses: List<String>, val utilisateur: String, val motDePasse: String)

/** Moteur WebRTC, commun à toutes les liaisons de l'app. */
internal class MoteurWebRtc private constructor(contexte: Context) {
    private val fabrique: PeerConnectionFactory

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(contexte).createInitializationOptions())
        fabrique = PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    fun creer(turn: List<ServeurTurn>, observateur: PeerConnection.Observer): PeerConnection {
        val serveurs = STUN.map { PeerConnection.IceServer.builder(it).createIceServer() } +
            turn.map { PeerConnection.IceServer.builder(it.adresses).setUsername(it.utilisateur).setPassword(it.motDePasse).createIceServer() }
        val reglages = PeerConnection.RTCConfiguration(serveurs).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            // Continue à chercher des chemins après l'ouverture : passer du Wi-Fi à la 4G ne coupe pas forcément.
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            turnPortPrunePolicy = PeerConnection.PortPrunePolicy.PRUNE_BASED_ON_PRIORITY
        }
        return checkNotNull(fabrique.createPeerConnection(reglages, observateur))
    }

    companion object {
        // Les mêmes serveurs que Trystero : ils donnent à un appareil son adresse vue d'Internet.
        private val STUN = listOf("stun", "stun1", "stun2").map { "stun:$it.l.google.com:19302" } + "stun:stun.cloudflare.com:3478"

        @Volatile private var commun: MoteurWebRtc? = null
        fun obtenir(contexte: Context) = commun ?: synchronized(this) {
            commun ?: MoteurWebRtc(contexte.applicationContext).also { commun = it }
        }
    }
}

internal class LienWebRtc(moteur: MoteurWebRtc, private val turn: List<ServeurTurn>, private val scope: CoroutineScope) : Lien {
    private var ecouteur: Lien.Ecouteur? = null
    private var canal: DataChannel? = null
    private var ferme = false
    private var coupure: Job? = null
    private var decrit = false
    private var complet = false // le chemin le plus long à obtenir est là
    private var limiteChemins: Job? = null
    private var calme: Job? = null
    private val candidatsEnAttente = mutableListOf<IceCandidate>()
    private val pc = moteur.creer(turn, Observateur())

    override val descriptionLocale get() = if (ferme) null else pc.localDescription?.description
    override val descriptionDistante get() = if (ferme) null else pc.remoteDescription?.description
    override val ouvert get() = !ferme && canal?.state() == DataChannel.State.OPEN

    override fun demarrer(initiateur: Boolean, ecouteur: Lien.Ecouteur) {
        this.ecouteur = ecouteur
        if (!initiateur) return
        brancher(pc.createDataChannel("data", DataChannel.Init()))
        pc.createOffer(Etape { description -> decrireLocalement(checkNotNull(description)) }, MediaConstraints())
    }

    override fun appliquer(signal: Signal) {
        if (ferme) return
        when (signal.type) {
            "offer" -> pc.setRemoteDescription(Etape {
                viderCandidats()
                pc.createAnswer(Etape { description -> decrireLocalement(checkNotNull(description)) }, MediaConstraints())
            }, SessionDescription(SessionDescription.Type.OFFER, signal.sdp))
            "answer" -> pc.setRemoteDescription(Etape { viderCandidats() }, SessionDescription(SessionDescription.Type.ANSWER, signal.sdp))
            "candidate" -> {
                val candidat = lireCandidat(signal.sdp) ?: return
                if (pc.remoteDescription != null) pc.addIceCandidate(candidat)
                else if (candidatsEnAttente.size < 128) candidatsEnAttente += candidat
            }
        }
    }

    override fun envoyer(octets: ByteArray) {
        if (ouvert) canal?.send(DataChannel.Buffer(ByteBuffer.wrap(octets), true))
    }

    override fun fermer() {
        if (ferme) return
        ferme = true
        ecouteur = null
        coupure?.cancel()
        limiteChemins?.cancel()
        calme?.cancel()
        canal?.unregisterObserver()
        canal?.close()
        canal?.dispose()
        pc.dispose()
    }

    private fun decrireLocalement(description: SessionDescription) = pc.setLocalDescription(Etape {
        limiteChemins = scope.launch { delay(CHEMINS_MAX_MS); decrire() }
    }, description)

    /**
     * Les chemins trouvés partent avec l'offre ou la réponse, en un seul message. Un message par chemin, comme le fait
     * le navigateur, sature les relais dès une dizaine de participants : Android en trouve bien plus.
     */
    private fun decrire() {
        if (ferme || decrit) return
        decrit = true
        limiteChemins?.cancel()
        calme?.cancel()
        pc.localDescription?.let { ecouteur?.signal(Signal(it.type.canonicalForm(), it.description)) }
    }

    private fun cheminTrouve(sdp: String) {
        if (sdp.contains(if (turn.isEmpty()) " typ srflx" else " typ relay")) complet = true
        if (!complet) return
        calme?.cancel()
        calme = scope.launch { delay(CALME_MS); decrire() }
    }

    private fun viderCandidats() {
        candidatsEnAttente.forEach(pc::addIceCandidate)
        candidatsEnAttente.clear()
    }

    private fun lireCandidat(texte: String): IceCandidate? = runCatching {
        val o = Json.parseToJsonElement(texte).jsonObject
        IceCandidate((o["sdpMid"] as? JsonPrimitive)?.contentOrNull, (o["sdpMLineIndex"] as? JsonPrimitive)?.intOrNull ?: 0, (o["candidate"] as JsonPrimitive).content)
    }.getOrNull()

    private fun brancher(nouveau: DataChannel) {
        canal?.unregisterObserver()
        canal = nouveau
        nouveau.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(ancien: Long) {}
            override fun onStateChange() = ici {
                if (canal !== nouveau) return@ici
                when (nouveau.state()) {
                    DataChannel.State.OPEN -> signalerOuverture()
                    DataChannel.State.CLOSED -> signalerFermeture()
                    else -> {}
                }
            }
            override fun onMessage(tampon: DataChannel.Buffer) {
                val octets = ByteArray(tampon.data.remaining()).also(tampon.data::get) // tampon rendu à WebRTC au retour
                ici { if (canal === nouveau) ecouteur?.trame(octets) }
            }
        })
        if (nouveau.state() == DataChannel.State.OPEN) signalerOuverture()
    }

    private var ouvertureSignalee = false
    private fun signalerOuverture() {
        if (ouvertureSignalee) return
        ouvertureSignalee = true
        ecouteur?.ouverture()
    }

    private fun signalerFermeture() {
        val e = ecouteur
        fermer()
        e?.fermeture()
    }

    private fun ici(action: () -> Unit) {
        scope.launch { if (!ferme) action() }
    }

    /** Suite d'une opération WebRTC, ramenée dans le fil des salles. */
    private inner class Etape(private val suite: (SessionDescription?) -> Unit) : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) = ici { suite(description) }
        override fun onSetSuccess() = ici { suite(null) }
        override fun onCreateFailure(raison: String?) = ici { signalerFermeture() }
        override fun onSetFailure(raison: String?) = ici { signalerFermeture() }
    }

    private inner class Observateur : PeerConnection.Observer {
        override fun onIceCandidate(candidat: IceCandidate) = ici {
            if (!decrit) return@ici cheminTrouve(candidat.sdp)
            val json = buildJsonObject {
                put("candidate", candidat.sdp)
                put("sdpMid", candidat.sdpMid?.let(::JsonPrimitive) ?: JsonNull)
                put("sdpMLineIndex", candidat.sdpMLineIndex)
            }
            ecouteur?.signal(Signal("candidate", json.toString()))
        }

        override fun onDataChannel(recu: DataChannel) = ici { brancher(recu) }

        override fun onConnectionChange(etat: PeerConnection.PeerConnectionState) = ici {
            coupure?.cancel()
            when (etat) {
                PeerConnection.PeerConnectionState.FAILED, PeerConnection.PeerConnectionState.CLOSED -> signalerFermeture()
                PeerConnection.PeerConnectionState.DISCONNECTED -> coupure = scope.launch {
                    delay(COUPURE_MS)
                    if (!ferme) signalerFermeture()
                }
                else -> {}
            }
        }

        override fun onSignalingChange(etat: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(etat: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(recoit: Boolean) {}
        override fun onIceGatheringChange(etat: PeerConnection.IceGatheringState?) = ici {
            if (etat == PeerConnection.IceGatheringState.COMPLETE) decrire()
        }
        override fun onIceCandidatesRemoved(candidats: Array<out IceCandidate>?) {}
        override fun onAddStream(flux: MediaStream?) {}
        override fun onRemoveStream(flux: MediaStream?) {}
        override fun onRenegotiationNeeded() {}
    }

    private companion object {
        /** Une liaison interrompue moins longtemps peut reprendre d'elle-même. */
        const val COUPURE_MS = 5000L
        const val CALME_MS = 150L
        const val CHEMINS_MAX_MS = 1500L
    }
}
