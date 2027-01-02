# Construire l’APK

## Avec GitHub Actions, sans rien installer

Un envoi sur la branche `android` lance deux workflows :

| Workflow | Ce qu’il fait | Durée |
|---|---|---|
| **Android application** | Compile le Kotlin, cherche les erreurs (lint), lance les essais | 6 min |
| **Android** | Vérifie les origines du code, construit le moteur pour ARM et x86, construit les APK, s’en sert dans un téléphone virtuel | 25 min, 1 h si le moteur a changé |

En bas de la page d’un passage, *Artifacts* contient :

| Artefact | Contenu |
|---|---|
| `apk` | Les APK signés, leurs empreintes et `update.json` |
| `device-test-36` | Une image par étape de l’essai, le journal du téléphone, le résultat de chaque page d’essai |
| `engine-logs-…` | Journal de compilation du moteur, en-têtes générés |
| `android-app-reports` | Rapports de lint et des essais |
| `r8-mapping` | Noms d’origine du code, pour lire un rapport de plantage |

Le moteur est reconnu à l’empreinte de tous les fichiers dont il dépend : une modification de l’application seule reprend celui qui
existe. Sinon, les caches (ccache pour le C++, sccache pour le Rust, vcpkg pour les bibliothèques) évitent de tout refaire.

Une branche `android-…` lance les deux workflows, une branche `app-…` le premier seul. Un changement dans `Documentation/` ou un fichier
`.md` à la racine ne lance rien.

## Sur un ordinateur

### L’application seule

Il faut un JDK 21 et le SDK d’Android (Android Studio installe les deux). Le moteur construit par GitHub Actions se reprend tel quel :

```bash
gh run download --name engine-arm64-v8a --dir UI/Android/engine/arm64-v8a
cd UI/Android
./gradlew :app:assembleDebug        # l’APK
./gradlew :app:lintDebug            # la recherche d’erreurs
./gradlew :app:testDebugUnitTest    # les essais
```

Sans moteur, l’application s’ouvre et dit qu’il n’a pas pu être démarré. Ghostery et uBlock Origin Lite s’ajoutent avec
`Meta/Android/fetch-extensions.py UI/Android/app/src/main/assets/extensions`.

### Le moteur

Il faut un Linux x86 64 bits (ou WSL 2), 16 Go de mémoire, environ 60 Go de disque et plusieurs heures la première fois.

```bash
sudo apt install autoconf autoconf-archive automake ccache gettext glslang-tools libltdl-dev libtool nasm ninja-build \
                 pkg-config curl zip unzip tar git python3 cmake
curl https://sh.rustup.rs | sh                  # puis rouvrir le terminal
Meta/install-make.sh ~/.local                   # la version de make que demandent certaines bibliothèques
export ANDROID_NDK_HOME=…/android-sdk/ndk/29.0.14206865

Meta/Android/build-engine.sh all arm64-v8a      # ou x86_64 pour un téléphone virtuel
```

Les étapes se lancent aussi séparément : `configure` (bibliothèques), `build`, `package` (copie dans `UI/Android/engine/`).

## Vérifier sur un téléphone ou un émulateur

```bash
python3 UI/Android/device-test/device-test.py app-release.apk resultats --online
```

Le script installe l’APK et s’en sert comme une personne : ouvrir, toucher, écrire, faire défiler, changer d’onglet. Il garde une image
de chaque étape et signale les arrêts brutaux. Il **efface les données** du navigateur présent, sauf avec `--keep`.

Un passage au vert ne dit pas que la page est belle : regarder les images.

## Mesurer la vitesse

Le workflow **Android measure** se lance à la main (*Actions → Android measure → Run workflow*) avec le numéro d’un passage du workflow
**Android**. Il ouvre cinq sites dans un téléphone virtuel et garde, pour chacun :

| Fichier | Contenu |
|---|---|
| `busy-<site>.txt` | ce que chaque programme du navigateur prend au processeur, demi-seconde par demi-seconde |
| `profile-<site>-1.txt`, `-2.txt` | où passe le temps, par programme puis par fonction |
| `frames-<site>.txt` | le rythme des images de l’application pendant le défilement |
| `popup-<extension>-….png` | ce qu’ouvre le bouton de chaque extension |
| `logcat.txt` | le journal, avec les erreurs des scripts |

Le nom des fonctions vient de l’artefact `engine-symbols-x86_64`, que garde chaque construction du moteur.

## Vérifier du C++ sans tout construire

`engine-logs-<abi>` contient `headers.tar.zst` : les en-têtes générés et `compile_commands.json`. Avec eux et un NDK,
`clang++ -fsyntax-only` vérifie un fichier en quelques secondes.

## Les pièges connus

- **`lib<programme>.so`** : ce sont des programmes, pas des bibliothèques. `useLegacyPackaging = true` les pose sur le disque, d’où ils
  sont lancés.
- **Programmes lancés pendant la construction** : ils sont faits pour la machine qui construit. `RUNS_IN_BUILD` dans
  `build_rust_binary()` s’en charge.
- **Appels système interdits** : Android tue (`SIGSYS`) une application qui utilise un appel absent de sa liste, comme ceux de Landlock ou
  `execveat`. Le journal dit alors `Cause: seccomp prevented call to disallowed … system call`.
- **Nombre de programmes** : au-delà de 32, Android arrête les plus anciens (« Trimming phantom processes »).
