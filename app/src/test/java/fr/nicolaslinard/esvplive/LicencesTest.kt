package fr.nicolaslinard.esvplive

import fr.nicolaslinard.esvplive.ecrans.lireComposants
import fr.nicolaslinard.esvplive.ecrans.paragraphes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicencesTest {
    private val dossier = File("src/main/assets/licences")

    @Test fun chaqueComposantASonTexteEtAucunTexteNeTraine() {
        val cites = lireComposants(File(dossier, "index.txt").readText()).flatMap { it.textes }.toSet()
        assertEquals(dossier.list()!!.map { it.removeSuffix(".txt") }.toSet() - "index", cites)
        for (c in cites) assertTrue(c, paragraphes(File(dossier, "$c.txt").readText()).all { it.isNotEmpty() })
    }

    @Test fun lesLignesSontRecolleesMaisPasLesListes() {
        val long = "Redistributions in binary form must reproduce the above"
        assertEquals(listOf("$long copyright notice\n* une liste", "fin"), paragraphes("$long\n   copyright notice\n* une liste\r\n\r\n fin\n"))
        assertEquals(listOf("$long\n   * une liste"), paragraphes("$long\n   * une liste"))
    }
}
