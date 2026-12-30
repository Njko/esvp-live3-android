package fr.nicolaslinard.esvplive.ecrans

import android.Manifest.permission.CAMERA
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import fr.nicolaslinard.esvplive.R
import fr.nicolaslinard.esvplive.ui.BoutonIcone
import fr.nicolaslinard.esvplive.ui.Rouage
import fr.nicolaslinard.esvplive.ui.courant

/** Lecteur de QR code dans l'app : l'image ne quitte pas l'appareil. [lu] peut être rappelé tant que l'écran reste ouvert. */
@Composable
fun Lecteur(fermer: () -> Unit, refuse: () -> Unit, lu: (String) -> Unit) {
    val contexte = LocalContext.current
    var permis by remember { mutableStateOf(contexte.checkSelfPermission(CAMERA) == PERMISSION_GRANTED) }
    val demande = rememberLauncherForActivityResult(RequestPermission()) { if (it) permis = true else refuse() }
    LaunchedEffect(Unit) { if (!permis) demande.launch(CAMERA) }
    Box(Modifier.fillMaxSize().background(Rouage.creux)) {
        if (permis) {
            val suite by rememberUpdatedState(lu)
            val vue = remember {
                BarcodeView(contexte).apply {
                    decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                    var dernier: String? = null // un même code reste longtemps dans l'image
                    decodeContinuous { r -> if (r.text != dernier) { dernier = r.text; suite(r.text) } }
                }
            }
            AndroidView({ vue }, Modifier.fillMaxSize())
            LifecycleResumeEffect(vue) {
                vue.resume()
                onPauseOrDispose { vue.pause() }
            }
            Viseur(Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            BoutonIcone(R.drawable.ic_retour, stringResource(R.string.retour), fermer, Modifier.padding(8.dp).background(Rouage.surface))
            Text(
                stringResource(R.string.scan_prompt), Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Rouage.surface).padding(16.dp),
                style = courant(18.sp), textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Viseur(modifier: Modifier) = Canvas(modifier.fillMaxSize()) {
    val r = size.minDimension * .3f
    val bras = r * .35f
    for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) {
        val coin = center + Offset(x * r, y * r)
        drawLine(Rouage.laiton, coin, coin - Offset(x * bras, 0f), 4.dp.toPx(), StrokeCap.Square)
        drawLine(Rouage.laiton, coin, coin - Offset(0f, y * bras), 4.dp.toPx(), StrokeCap.Square)
    }
}
