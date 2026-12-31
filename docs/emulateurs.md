# Essayer l'app sur émulateur

Quatre appareils virtuels sont prêts sur le PC de développement. Ils apparaissent dans Android Studio, dans le Device Manager.

| Appareil | Ce qu'il montre |
| --- | --- |
| `esvp_essai` | Téléphone : onglets « Inviter » et « Résultats » |
| `esvp_fold` | Fold : deux volets, un seul écran une fois fermé |
| `esvp_flip` | Flip : demi plié, le haut s'adresse au groupe et le bas à l'animateur |
| `esvp_tablette` | Tablette : invitation et résultats côte à côte |

## Lancer l'app

Le plus simple : ouvrir le dépôt dans Android Studio, choisir l'appareil dans la liste en haut, puis cliquer sur Run.

En ligne de commande PowerShell, depuis la racine du dépôt, avec le Fold pour exemple :

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd esvp_fold -port 5582
```

Puis, dans une deuxième fenêtre, une fois Android démarré :

```powershell
.\gradlew assembleDebug
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5582 install -r app\build\outputs\apk\debug\app-debug.apk
```

L'icône ESVP Live est dans la liste des applications. Pour voter en face, ouvrir https://njko.github.io/esvp-live3/ dans le navigateur du PC et saisir le code affiché.

Démarrer un seul émulateur à la fois : ils prennent beaucoup de mémoire.

## Plier

Dans la fenêtre de l'émulateur : bouton « … », puis « Virtual sensors » et « Device Pose ». Le curseur de la charnière règle l'angle. En ligne de commande :

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5582 emu sensor set hinge-angle0 90
```

`180` ouvre l'appareil, `90` le plie à moitié, `0` ferme le Fold.

Le Flip se lance avec `-avd esvp_flip -port 5584` ; remplacer alors `emulator-5582` par `emulator-5584`. Deux limites viennent de l'image d'Android, pas de l'app :

- ce modèle numérote mal ses positions. Dans `esvp_flip.avd/config.ini`, `hw.sensor.posture_list=3, 1, 2` rétablit la position demi pliée. À refaire si l'appareil est recréé ;
- fermé, il ne montre pas son petit écran. Pour voir l'app à cette taille : `adb -s emulator-5584 shell wm size 1080x1060`, puis `wm size reset`.

## Voir un deuxième écran

L'émulateur Fold n'allume pas ses écrans intérieur et extérieur en même temps. L'app le détecte et ne propose pas « Face au groupe ». Un écran branché simulé montre la même chose :

1. Ouvrir une session en animateur.
2. Ajouter l'écran, qui apparaît dans une petite fenêtre :

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5582 shell settings put global overlay_display_devices 1920x1080/320
   ```

3. L'invitation s'affiche seule sur le deuxième écran. Les résultats n'y vont qu'avec « Révéler au groupe ».
4. Le retirer :

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5582 shell settings delete global overlay_display_devices
   ```

## Essais automatiques

`ESVP_APPAREIL` choisit l'émulateur, `ESVP_NAVIGATEUR=chrome` utilise le Chrome du PC, `ADB` donne le chemin d'adb s'il n'est pas dans le `PATH`. Installer l'app avant, avec `adb -s <appareil> install` : `installDebug` vise tous les appareils branchés. Ces essais effacent les données de l'app sur l'émulateur visé.

| Essai | Ce qu'il vérifie |
| --- | --- |
| `npm run bout-en-bout` | Parcours complet des deux outils, l'app face au site en ligne |
| `node tests/deux-ecrans.mjs` | Écran branché et pli pendant une séance (Fold) |
| `node tests/coupures.mjs` | Mode avion pendant une séance |
| `node tests/relais-en-panne.mjs` | Relais injoignables, puis revenus |
| `node tests/quarante.mjs` | 40 participants, le 41e refusé ; charge les relais publics, à lancer rarement |
| `FormatsTest` | Chaque écran sur dix-neuf formats, en français et en anglais, avec la police à 100, 130 et 200 % |

`FormatsTest` et `coupures.mjs` demandent aussi l'APK de test (`assembleDebugAndroidTest`). Pour `FormatsTest` :

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5580 shell am instrument -w -e class fr.nicolaslinard.esvplive.FormatsTest fr.nicolaslinard.esvplive.test/androidx.test.runner.AndroidJUnitRunner
```
