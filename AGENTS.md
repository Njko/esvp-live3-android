# Consignes pour les agents de code

App Android native d'ESVP Live (Kotlin, Jetpack Compose). Elle parle le protocole du site ([esvp-live3](https://github.com/Njko/esvp-live3)) : app et site participent aux mêmes sessions.

| Chemin | Rôle |
| --- | --- |
| `trystero/` | Protocole de Trystero 0.27.0 en Kotlin : relais Nostr, chiffrement, WebRTC. Vérifié par des vecteurs tirés de l'original (`npm run vecteurs`) |
| `app/…/session/` | Règles des sessions, votes, sauvegarde, CSV ; sans interface |
| `…/Modele.kt` | Ce qui survit à l'écran : séance ouverte, page, reprise |
| `…/App.kt` | Enchaînement des écrans et actions Android |
| `…/ecrans/` | Écrans sans état : données et actions en paramètres |
| `…/ui/` | Design Rouage, mise en page selon la fenêtre et le pli (`Disposition.kt`), instruments |
| `…/Face.kt` | « Face au groupe » : écran externe d'un pliable, écran branché |
| `app/src/debug/…/MaquetteActivity.kt` | Affiche un écran avec des données fictives, pour les captures |
| `pages/` | Site du dépôt, publié tel quel sur GitHub Pages |
| `app/src/androidTest/…/FormatsTest.kt` | Tous les écrans sur dix-neuf formats, FR et EN, trois tailles de police |
| `tests/` | Essais réels, émulateur ↔ site en ligne ; mode d'emploi dans `docs/emulateurs.md` |

## Règles

- **Compatibilité** : si `liaison-p2p.js`, `relais.js`, `turn.js`, `session.js` ou la version de Trystero change dans esvp-live3, reporter le changement ici, lancer `npm run bout-en-bout` et publier l'app. Une app installée garde l'ancienne version : le protocole du site doit rester lisible par elle.
- **Écrans** : aucun défilement sur les écrans principaux à la taille de police normale, aucun texte coupé, même à 200 % (là, `Modifier.tenir()` fait défiler). Lancer `FormatsTest` après tout changement d'écran. Choisir la mise en page selon la taille de fenêtre et le pli, jamais selon le modèle.
- **Résultats privés** : rien ne s'affiche sur un deuxième écran sans action de l'animateur, sauf l'invitation.
- **targetSdk 36, pas 37**, tant que l'app ne demande pas `ACCESS_LOCAL_NETWORK` : Android 17 bloque sinon le réseau local, donc les liaisons directes en Wi-Fi.
- **`applicationId`** `fr.nicolaslinard.esvplive` : définitif.
- À chaque envoi sur Google Play, augmenter `versionCode`.
- **Clé d'envoi** : `cle.properties` et `*.jks` ne sont jamais versionnés.
- **Design** : Rouage, comme le site : `ui/Rouage.kt` dans l'app, `css/rouage.css` dans `pages/`.
- **Textes** en français et en anglais : `values-fr/` et `values/`.
- **Licences** : à chaque dépendance ou police ajoutée, retirée ou mise à jour, reporter le changement dans `app/src/main/assets/licences/` (`index.txt` et texte complet) et dans `pages/mentions-legales.html`.
- **Anonymat** : aucun compte, aucune mesure d'audience, aucune sauvegarde des votes hors de l'appareil. Tout changement se reporte dans `pages/confidentialite.html` et dans la section « Sécurité des données » de Google Play.
