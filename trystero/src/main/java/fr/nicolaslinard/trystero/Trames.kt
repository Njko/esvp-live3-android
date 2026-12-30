package fr.nicolaslinard.trystero

import java.nio.ByteBuffer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * Message sur le canal de données (action-wire.mjs, version 3) : version, sorte et format, nom d'action sur
 * 32 octets, taille des métadonnées, métadonnées, contenu. Le site n'envoie que des messages courts, d'une seule
 * trame : les envois en plusieurs morceaux (plus de 16 Ko) ne sont pas repris.
 */
internal class Trame(val action: String, val contenu: JsonElement) {
    fun ecrire(): ByteArray {
        val texte = contenu is JsonPrimitive && contenu.isString
        val octets = (if (texte) (contenu as JsonPrimitive).content else contenu.toString()).toByteArray()
        val nom = action.toByteArray()
        require(nom.size in 1..32 && ENTETE + octets.size <= MAX)
        return ByteBuffer.allocate(ENTETE + octets.size)
            .put(VERSION).put(if (texte) 0 else FORMAT_JSON).put(nom).position(ENTETE).let { it as ByteBuffer }.put(octets).array()
    }

    companion object {
        private const val VERSION: Byte = 3
        private const val FORMAT_JSON: Byte = 0x10
        private const val ENTETE = 36
        const val MAX = 16384

        /** null pour une trame qui n'est pas un message court ; exception si elle est mal formée. */
        fun lire(octets: ByteArray): Trame? {
            require(octets.size >= 2 && octets[0] == VERSION) { "version de trame inconnue" }
            val sorte = octets[1].toInt() and 0xff
            if (sorte != 0 && sorte != FORMAT_JSON.toInt()) return null
            require(octets.size in ENTETE..MAX)
            val debut = ENTETE + (ByteBuffer.wrap(octets).getShort(34).toInt() and 0xffff)
            require(debut <= octets.size)
            val action = String(octets, 2, 32).replace("\u0000", "")
            val texte = String(octets, debut, octets.size - debut)
            return Trame(action, if (sorte == 0) JsonPrimitive(texte) else Json.parseToJsonElement(texte))
        }
    }
}
