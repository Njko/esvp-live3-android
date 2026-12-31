# Publier sur Google Play

## Fabriquer le fichier à envoyer

1. Placer la clé d'envoi (`envoi.jks`) et `cle.properties` à la racine du dépôt. Ils ne sont pas versionnés.
2. Dans `app/build.gradle.kts`, augmenter `versionCode` et `versionName`, sauf pour le premier envoi, qui part avec `versionCode` 1.
3. Lancer `./gradlew bundleRelease`. Le fichier est `app/build/outputs/bundle/release/app-release.aab`.

`cle.properties` contient :

```properties
fichier=envoi.jks
alias=envoi
motDePasse=…
```

La clé d'envoi prouve seulement que le fichier vient de vous. Google signe l'app avec une autre clé, qu'il conserve (Play App Signing). Une clé d'envoi perdue se remplace depuis la Play Console.

## Réponses aux formulaires

| Formulaire | Réponse |
| --- | --- |
| Pays | France uniquement |
| Prix | Gratuite |
| Accès à l'app | Toutes les fonctions sont accessibles sans identifiants |
| Annonces | Non |
| Classification du contenu | « Tous les autres types d'applications », aucun contenu sensible. Partage de contenu entre utilisateurs : oui, car le nom de session saisi par l'animateur s'affiche chez les participants ; limité aux personnes invitées. Résultat : PEGI 3, « Interactivité des utilisateurs » |
| Public cible | 18 ans et plus : un outil pour le travail |
| Sécurité des données | Aucune donnée collectée ni partagée. Voir ci-dessous |
| Identifiant publicitaire | Non |
| App d'actualités, de santé, financière ou gouvernementale | Non |
| Politique de confidentialité | <https://njko.github.io/esvp-live3-android/confidentialite.html> |
| Catégorie | Professionnel |

**Sécurité des données.** Pour Google, « collecter » signifie transmettre des données hors de l'appareil. Deux exceptions s'appliquent ici : les données chiffrées de bout en bout, illisibles par le développeur et les intermédiaires, et celles traitées de façon éphémère. Le vote va, chiffré, du participant à l'animateur. Les adresses IP servent seulement à établir la liaison.

## Fiche

**Nom** : ESVP Live

**Description courte** : Sondez l'état d'esprit et l'humeur de votre groupe, par vote anonyme.

**Description complète** :

> Dans quel état d'esprit est votre groupe ? ESVP Live propose deux votes anonymes pour vos ateliers, formations et rétrospectives.
>
> ESVP LIVE, EN DÉBUT D'ATELIER
> Chacun choisit le profil qui lui ressemble aujourd'hui : Explorateur, Acheteur, Vacancier ou Prisonnier. Vous adaptez votre animation au groupe que vous avez vraiment en face de vous.
>
> MOOD SWING, PENDANT L'ATELIER
> Chacun note son humeur de 1 à 10 et peut changer d'avis à tout moment. Vous voyez la moyenne et sa courbe évoluer en direct.
>
> SIMPLE POUR TOUT LE MONDE
> • Créez une session et montrez le QR code ou le code à six caractères.
> • Les participants votent depuis l'app, ou depuis un navigateur sans rien installer.
> • Exportez les résultats au format CSV.
>
> PENSÉE POUR ANDROID
> • Téléphones, téléphones pliables et tablettes : l'écran s'organise selon la place disponible.
> • Sur un écran large, l'invitation et les résultats s'affichent côte à côte.
> • Un téléphone pliable posé à demi plié montre l'invitation en haut et vos commandes en bas.
> • Le lecteur de QR code est intégré.
> • Interface en français et en anglais.
>
> RESPECTUEUX DE CHACUN
> • Aucun compte, aucun nom demandé.
> • Seul l'animateur voit les résultats, sous forme de totaux.
> • Aucune publicité, aucune mesure d'audience.
> • Les votes vont directement à l'appareil de l'animateur, sans serveur qui les conserve.
>
> BON À SAVOIR
> • 40 participants au maximum par session.
> • L'app de l'animateur doit rester ouverte pendant l'atelier.
> • Certains réseaux d'entreprise bloquent les liaisons directes entre appareils : faites un essai avant votre atelier.

**Captures** : dans [play/captures](play/captures), prises sur émulateur avec des données fictives. Les reprendre si un de ces écrans change.

| Dossier | Champ de la Play Console | Images |
| --- | --- | --- |
| `telephone/` | Téléphone | 6, en 1080 × 1920 |
| `tablette-7/` | Tablette 7 pouces | 4, en 1920 × 1080, sur un pliable ouvert |
| `tablette-10/` | Tablette 10 pouces | 4, en 1920 × 1080 |
| `pliable/` | Appareils pliables | 6 : écran déplié ou à demi plié en 1920 × 1920 (1:1), déplié en 1920 × 1440 (4:3), écran extérieur en 1200 × 1920 (10:16) |

Ne pas annoncer l'affichage simultané sur les deux écrans d'un pliable : il n'a pas été essayé sur un vrai appareil.

## Ouvrir les invitations directement dans l'app

Sans cette étape, un lien d'invitation s'ouvre dans le navigateur, où tout fonctionne aussi. Pour qu'il ouvre l'app :

1. Dans la Play Console, page « Intégrité de l'app », copier l'empreinte SHA-256 de la clé de signature.
2. Publier dans le dépôt `Njko/njko.github.io` le fichier `.well-known/assetlinks.json` :

```json
[{
  "relation": ["delegate_permission/common.handle_all_urls"],
  "target": {
    "namespace": "android_app",
    "package_name": "fr.nicolaslinard.esvplive",
    "sha256_cert_fingerprints": ["EMPREINTE"]
  }
}]
```

3. Si ce site est construit par Jekyll, ajouter un fichier `.nojekyll` : sans lui, le dossier `.well-known` n'est pas publié.
