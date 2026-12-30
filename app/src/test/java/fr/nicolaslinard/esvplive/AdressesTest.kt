package fr.nicolaslinard.esvplive

import fr.nicolaslinard.esvplive.Adresses.Lien
import fr.nicolaslinard.esvplive.session.Outil
import org.junit.Assert.assertEquals
import org.junit.Test

class AdressesTest {
    private fun verifier(attendu: Lien, vararg contenus: String?) = contenus.forEach { assertEquals(it, attendu, Adresses.lire(it)) }

    @Test fun `une invitation ouvre la session`() =
        verifier(Lien.Session("K7PX4M"), "https://njko.github.io/esvp-live3/#/rejoindre/K7PX4M", "https://njko.github.io/esvp-live3/#/rejoindre/k7px4m", " k7px4m ", Adresses.invitation("K7PX4M"))

    @Test fun `un lien d'outil ouvre la création`() {
        verifier(Lien.Creation(Outil.ESVP), "https://njko.github.io/esvp-live3/#/esvp")
        verifier(Lien.Creation(Outil.HUMEUR), "https://njko.github.io/esvp-live3/#/mood-swing")
    }

    @Test fun `la session d'un autre serveur n'est pas cherchée ici`() {
        val ailleurs = "https://vote.example.org/#/rejoindre/K7PX4M"
        verifier(Lien.AutreServeur("vote.example.org", ailleurs), ailleurs)
        val voisin = "https://njko.github.io/prono-party/#/rejoindre/K7PX4M"
        verifier(Lien.AutreServeur("njko.github.io", voisin), voisin)
    }

    @Test fun `le reste est ignoré`() = verifier(
        Lien.Inconnu, null, "", "bonjour", "K7PX4O", "https://example.org/", "https://example.org/#/esvp", "https://njko.github.io/esvp-live3/",
        "https://njko.github.io/esvp-live3/#/rejoindre/';alert(1)", "WIFI:S:abc;;", "javascript://x/#/rejoindre/K7PX4M",
    )
}
