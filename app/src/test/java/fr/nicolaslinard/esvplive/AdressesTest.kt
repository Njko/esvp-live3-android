package fr.nicolaslinard.esvplive

import fr.nicolaslinard.esvplive.Adresses.Invitation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdressesTest {
    @Test
    fun `seuls les fichiers du site sont servis`() {
        assertEquals("index.html", Adresses.fichier("/esvp-live3/"))
        assertEquals("js/app.js", Adresses.fichier("/esvp-live3/js/app.js"))
        assertNull(Adresses.fichier("/prono-party/index.html"))
        assertNull(Adresses.fichier("/esvp-live3-android/confidentialite.html"))
        assertNull(Adresses.fichier("/esvp-live3/../pont/android.js"))
        assertNull(Adresses.fichier(null))
    }

    @Test
    fun `un lien d'invitation ouvre la session, tout autre lien l'accueil`() {
        assertEquals("https://njko.github.io/esvp-live3/#/rejoindre/K7PX4M", Adresses.page("https://njko.github.io/esvp-live3/#/rejoindre/k7px4m"))
        assertEquals("https://njko.github.io/esvp-live3/#/mood-swing", Adresses.page("https://njko.github.io/esvp-live3/#/mood-swing"))
        assertEquals(Adresses.ACCUEIL, Adresses.page("https://njko.github.io/esvp-live3/#/rejoindre/';alert(1)"))
        assertEquals(Adresses.ACCUEIL, Adresses.page("https://njko.github.io/esvp-live3/"))
        assertEquals(Adresses.ACCUEIL, Adresses.page(null))
    }

    @Test
    fun `lecture d'un QR code`() {
        val session = Invitation.Session("K7PX4M")
        assertEquals(session, Adresses.invitation("https://njko.github.io/esvp-live3/#/rejoindre/K7PX4M"))
        assertEquals(session, Adresses.invitation(" k7px4m "))
        val ailleurs = "https://vote.example.org/#/rejoindre/K7PX4M"
        assertEquals(Invitation.AutreServeur("vote.example.org", ailleurs), Adresses.invitation(ailleurs))
        for (inconnu in listOf("", "bonjour", "K7PX4O", "https://example.org/", "WIFI:S:abc;;", "javascript://x/#/rejoindre/K7PX4M")) {
            assertEquals(inconnu, Invitation.Inconnue, Adresses.invitation(inconnu))
        }
    }
}
