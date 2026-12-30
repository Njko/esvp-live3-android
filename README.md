# ESVP Live pour Android

L'application Android d'[ESVP Live et Mood Swing](https://njko.github.io/esvp-live3/) : deux votes anonymes pour les ateliers et les rétrospectives.

L'app et le site participent aux mêmes sessions. On peut animer depuis l'app avec des participants sur le site, ou l'inverse, sans compte et jusqu'à 40 participants.

L'app est entièrement native (Kotlin et Jetpack Compose). Elle reprend le protocole du site et :

- s'adapte à tous les écrans : téléphone, tablette, Fold, Flip, fenêtre partagée ;
- montre l'invitation, puis les résultats, sur un écran branché ou sur l'écran externe d'un pliable, avec « Face au groupe » ;
- rejoint une session en scannant son QR code ;
- partage l'invitation et enregistre l'export CSV où vous voulez ;
- garde l'écran allumé pendant l'animation.

En arrière-plan, Android coupe le réseau de l'app au bout de quelques secondes : les votes attendent sur les téléphones des participants et arrivent au retour de l'animateur.

## Développement

Il faut un JDK 17 ou plus récent et le SDK Android 37.

```bash
./gradlew testDebugUnitTest lintDebug   # tests et analyse
./gradlew installDebug                  # installe l'app sur un appareil branché
npm ci && npm run bout-en-bout          # émulateur ↔ site en ligne, sessions réelles ; efface les données de l'app
```

`ESVP_APPAREIL=emulator-5554` choisit l'appareil, `ESVP_NAVIGATEUR=chrome` utilise le Chrome de la machine.

- [Essayer l'app sur émulateur](docs/emulateurs.md) : téléphone, Fold, Flip, tablette, deuxième écran
- [Publier sur Google Play](docs/publication.md)
- [Site de l'app](https://njko.github.io/esvp-live3-android/) : présentation, confidentialité et mentions légales (dossier `pages/`)
- [Consignes pour les agents de code](AGENTS.md)
