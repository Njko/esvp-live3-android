# Consignes pour les agents de code

App Android d'ESVP Live. L'interface et la liaison pair-à-pair sont celles du site ([esvp-live3](https://github.com/Njko/esvp-live3)), embarquées telles quelles ; le code Kotlin ajoute ce qu'un navigateur ferait.

| Chemin | Rôle |
| --- | --- |
| `app/src/main/assets/site/` | Copie du site, jamais modifiée ici : corriger dans esvp-live3, puis `outils/synchroniser-site.sh` |
| `app/src/main/assets/pont/android.js` | Module ajouté à la page : boutons propres à l'app, relais vers Android |
| `…/SiteEmbarque.kt` | Sert le site sous `https://njko.github.io/esvp-live3/` sans aller sur le réseau |
| `…/Adresses.kt` | Adresses, codes et invitations ; Kotlin pur, testé sans Android |
| `…/MainActivity.kt` | WebView, pont, liens, retour, écran allumé |
| `pages/` | Site du dépôt sur GitHub Pages, assemblé avec le design du site embarqué par `outils/assembler-pages.sh` |
| `tests/bout-en-bout.mjs` | App sur émulateur ↔ site en ligne, par les vrais relais |

## Règles

- **Compatibilité** : si `liaison-p2p.js`, `relais.js`, `turn.js` ou `session.js` change dans esvp-live3, resynchroniser et publier l'app. Une app installée garde l'ancienne version : le protocole du site doit rester lisible par elle.
- **targetSdk 36, pas 37**, tant que l'app ne demande pas `ACCESS_LOCAL_NETWORK` : Android 17 bloque sinon le réseau local, donc les liaisons directes en Wi-Fi.
- **`applicationId`** `fr.nicolaslinard.esvplive` : définitif.
- À chaque envoi sur Google Play, augmenter `versionCode`.
- **Clé d'envoi** : `cle.properties` et `*.jks` ne sont jamais versionnés.
- **Design** : Rouage, comme le site. Réutiliser les classes de `rouage.css` (`btn`, `plaque`).
- **Textes** en français et en anglais : `values-fr/` et `values/`, plus `TEXTES` dans `pont/android.js`.
- **Anonymat** : aucun compte, aucune mesure d'audience, aucune sauvegarde des votes hors de l'appareil. Tout changement se reporte dans `pages/confidentialite.html` et dans la section « Sécurité des données » de Google Play.
