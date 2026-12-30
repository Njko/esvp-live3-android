plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Protocole de Trystero 0.27.0 (stratégie Nostr) réécrit en Kotlin : voir AGENTS.md.
android {
    namespace = "fr.nicolaslinard.trystero"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 26 }
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    api("com.squareup.okhttp3:okhttp:5.5.1")
    // Moteur WebRTC de Google compilé pour Android (BSD 3 clauses) et signature Schnorr de Bitcoin Core (Apache 2.0).
    implementation("io.github.webrtc-sdk:android:150.7871.10")
    implementation("fr.acinq.secp256k1:secp256k1-kmp-jni-android:0.26.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("fr.acinq.secp256k1:secp256k1-kmp-jni-jvm:0.26.0")
}
