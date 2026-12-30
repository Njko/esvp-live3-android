import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Clé d'envoi vers Google Play : fichier cle.properties, jamais versionné (voir docs/publication.md).
val cle = Properties().apply {
    val fichier = rootProject.file("cle.properties")
    if (fichier.exists()) fichier.inputStream().use { load(it) }
}

android {
    namespace = "fr.nicolaslinard.esvplive"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        // Définitif dès le premier envoi sur Google Play.
        applicationId = "fr.nicolaslinard.esvplive"
        minSdk = 26
        // 36 et pas 37 : à partir de 37, Android bloque par défaut le réseau local, donc les liaisons
        // directes entre appareils du même Wi-Fi, tant que l'utilisateur n'a pas donné une permission.
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (cle.isNotEmpty()) {
            create("envoi") {
                storeFile = rootProject.file(cle.getProperty("fichier"))
                storePassword = cle.getProperty("motDePasse")
                keyAlias = cle.getProperty("alias")
                keyPassword = cle.getProperty("motDePasse")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("envoi")
        }
    }

    // La langue se choisit dans l'app : les deux doivent être installées, quelle que soit celle du téléphone.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    lint {
        abortOnError = true
        // Choix assumé, expliqué plus haut.
        disable += listOf("OldTargetApi", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

dependencies {
    implementation(project(":trystero"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.window:window:1.5.1")
    // Lecture du QR code sur le téléphone. Celui de Google Play envoie des identifiants d'appareil à Google,
    // ce qui demanderait un consentement (article 82 de la loi Informatique et Libertés).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
