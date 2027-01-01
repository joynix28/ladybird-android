# Construire l'APK

## Avec GitHub Actions (rien à installer)

Deux vérifications partent à chaque envoi sur la branche `android` :

| Workflow | Ce qu'il fait | Durée |
|---|---|---|
| **Android application** | Compile le Kotlin, cherche les erreurs (lint), lance les tests | 3 à 5 min |
| **Android** | Construit le moteur pour ARM et x86, puis l'APK universel, puis s'en sert dans un émulateur | 30 min à 1 h 30, quelques minutes si le moteur n'a pas changé |

L'APK est dans les « Artifacts » en bas de la page du passage, sous le nom `apk`. Les captures d'écran de l'émulateur et le
journal du téléphone sont dans `device-test-…`, et les journaux de compilation du moteur dans `engine-logs-…`.

Le moteur est reconnu à l'empreinte de tous les fichiers dont il dépend : une modification de l'application seule reprend
celui qui existe déjà. Sinon, les caches de compilation (ccache pour le C++, sccache pour le Rust) évitent de tout refaire.

Une branche nommée `app-…` ne lance que le premier workflow, ce qui est pratique pour travailler sur l'interface.

## Sur son ordinateur

### L'application seule

Il faut un JDK 21 et le SDK Android (Android Studio installe les deux).

```bash
cd UI/Android
./gradlew :app:assembleDebug        # l'APK, sans moteur s'il n'a pas été construit
./gradlew :app:lintDebug            # la recherche d'erreurs
./gradlew :app:testDebugUnitTest    # les tests
```

Sans moteur, l'application s'ouvre et dit qu'il n'a pas pu être démarré.

Le moteur déjà construit par GitHub Actions peut être repris tel quel :

```bash
gh run download --name engine-arm64-v8a --dir UI/Android/engine/arm64-v8a
```

### Le moteur

Il faut un Linux x86 64 bits (ou WSL 2), 16 Go de mémoire, environ 60 Go de disque et plusieurs heures la première fois.

```bash
sudo apt install autoconf autoconf-archive automake ccache gettext glslang-tools libltdl-dev libtool nasm ninja-build \
                 pkg-config curl zip unzip tar git python3 cmake
curl https://sh.rustup.rs | sh                  # puis rouvrir le terminal
export ANDROID_NDK_HOME=…/android-sdk/ndk/29.0.14206865

Meta/Android/build-engine.sh all arm64-v8a      # ou x86_64 pour un émulateur
```

Les trois étapes peuvent être lancées séparément : `configure` (bibliothèques externes), `build` et `package` (copie dans
`UI/Android/engine/`).

## Vérifier sur un téléphone ou un émulateur

```bash
python3 UI/Android/device-test/device-test.py app-release.apk resultats --online
```

Le script installe l'APK, s'en sert comme une personne (ouvrir, toucher, écrire, faire défiler, changer d'onglet), garde une
capture de chaque étape et signale les arrêts brutaux. Il **efface les données** du navigateur présent, sauf avec `--keep`.

## Vérifier du C++ sans tout construire

L'artefact `engine-logs-<abi>` contient `headers.tar.zst` : les en-têtes générés et `compile_commands.json`. Avec eux et un
NDK, `clang++ -fsyntax-only` vérifie un fichier en quelques secondes. C'est ainsi que le pont a été mis au point.

## Les pièges connus

- **`lib<programme>.so`** : ce sont des programmes, pas des bibliothèques. `useLegacyPackaging = true` est nécessaire pour
  qu'Android les pose sur le disque, d'où ils sont lancés.
- **Programmes lancés pendant la construction** : ils doivent être faits pour la machine qui construit. `RUNS_IN_BUILD` dans
  `build_rust_binary()` s'en charge.
- **Appels système interdits** : Android tue (`SIGSYS`) une application qui utilise un appel absent de sa propre liste, comme
  ceux de Landlock ou `execveat`. Le journal dit alors `Cause: seccomp prevented call to disallowed … system call`.
