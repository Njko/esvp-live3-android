package fr.nicolaslinard.esvplive

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import fr.nicolaslinard.esvplive.ui.LocalPli
import fr.nicolaslinard.esvplive.ui.ThemeAtelier
import fr.nicolaslinard.esvplive.ui.suivrePli

class MainActivity : ComponentActivity() {
    private val modele: Modele by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val barres = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(barres, barres)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) suivre(intent)
        setContent { ThemeAtelier { CompositionLocalProvider(LocalPli provides suivrePli(this)) { App(modele) } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        suivre(intent)
    }

    override fun onStart() {
        super.onStart()
        modele.revenir()
    }

    override fun onStop() {
        super.onStop()
        modele.partir()
    }

    private fun suivre(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) modele.suivre(Adresses.lire(intent.dataString))
    }
}
