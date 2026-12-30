# ESVP Live pour Android

L'application Android d'[ESVP Live et Mood Swing](https://njko.github.io/esvp-live3/) : deux votes anonymes pour les ateliers et les rétrospectives.

L'app et le site participent aux mêmes sessions. On peut animer depuis l'app avec des participants sur le site, ou l'inverse, sans compte et jusqu'à 40 participants.

En plus du site, l'app :

- rejoint une session en scannant son QR code ;
- partage l'invitation par messagerie ou par e-mail ;
- enregistre l'export CSV dans le dossier de votre choix ;
- garde l'écran allumé pendant l'animation et demande confirmation avant de la quitter.

## Développement

Il faut un JDK 17 ou plus récent et le SDK Android 36.

```bash
./gradlew testDebugUnitTest lintDebug   # tests et analyse
./gradlew installDebug                  # installe l'app sur un appareil branché
npm ci && npm run bout-en-bout          # app branchée ↔ site en ligne, sessions réelles
```

Le dossier `app/src/main/assets/site/` est une copie du dossier `site/` d'[esvp-live3](https://github.com/Njko/esvp-live3). Pour la mettre à jour :

```bash
outils/synchroniser-site.sh ../esvp-live3
```

- [Publier sur Google Play](docs/publication.md)
- [Site de l'app](https://njko.github.io/esvp-live3-android/) : présentation, confidentialité et mentions légales (dossier `pages/`)
- [Consignes pour les agents de code](AGENTS.md)
