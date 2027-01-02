# Le moteur

Ce qui transforme une adresse en page : réseau, lecture du HTML et du CSS, JavaScript, dessin, vidéo, son. Il est écrit en C++ et en
Rust, et vient de [Ladybird](Origins.md). Cette page dit comment il tourne dans Lagon, ce que Lagon a changé, et comment y toucher.

Les pages de `Documentation/` décrivent ses idées générales, en anglais : [des données au dessin](../LibWebFromLoadingToPainting.md),
[les processus](../ProcessArchitecture.md), [les motifs du code](../Patterns.md), [le style](../CodingStyle.md).

## Les programmes

Chaque tâche tourne dans son propre programme. Un site qui fait tomber le sien ne touche ni l’application, ni les autres sites.

| Programme dans l’APK | Dossier | Rôle | Bac à sable |
|---|---|---|---|
| `ladybird-hub` | `Services/Hub`, `Libraries/LibWebView` | Lance et relie les autres, tient les onglets, les cookies, les autorisations | non |
| `ladybird-render` | `Services/WebContent`, `Libraries/LibWeb`, `LibJS` | Une page : HTML, CSS, JavaScript. Un programme par site | oui |
| `ladybird-net` | `Services/RequestServer` | Réseau, TLS, DNS, cache | oui |
| `ladybird-image` | `Services/ImageDecoder` | Décode les images | oui |
| `ladybird-media` | `Services/MediaServer` | Prépare vidéos et sons | oui |
| `ladybird-webrtc` | `Services/WebRTCClient` | Appels vidéo | oui |
| `ladybird-gpu` | `Services/Compositor` | Dessine, fait défiler, WebGL | à faire |
| `ladybird-video` | `Services/VideoDecoderServer` | Décodeurs du téléphone (`MediaCodec`) | à faire |
| `ladybird-audio` | `Services/AudioServer` | Haut-parleur et micro (AAudio) | à faire |
| `ladybird-camera` | `Services/CameraServer` | Appareil photo | à faire |
| `ladybird-probe` | `Services/SystemProbe` | Dit ce que le téléphone sait faire | non |

Ils portent le nom `lib<programme>.so` parce qu’Android ne laisse une application lancer que ce qui ressemble à une bibliothèque de son
APK. Android arrête les plus anciens au-delà de 32 programmes : les onglets inactifs sont mis en veille pour rester en dessous.

## Ce que Lagon a changé

13 900 lignes ajoutées ou réécrites dans 267 fichiers, signalées par `AK_OS_ANDROID` (C++), `ANDROID` (CMake) et
`target_os = "android"` (Rust). Pour tout voir :

```bash
git diff --stat d4cd3f57a android -- AK Libraries Services Meta
```

| Ajout | Fichiers |
|---|---|
| Contenus protégés (EME) : ClearKey, Widevine, PlayReady par le système d’Android | `LibWeb/EncryptedMediaExtensions`, `MediaServer/Rust/src/media_keys.rs`, `LibMedia/Rust/src/encryption.rs` |
| Vidéo et son par les décodeurs du téléphone | `LibMediaCodecs/Rust/src/media_codec/`, `VideoDecoderServer` |
| Haut-parleur, micro, appareil photo d’Android | `AudioServer/*AAudio*`, `CameraServer/AndroidCameraBackend.cpp` |
| Images des pages partagées avec la puce graphique | `LibGfx/AndroidHardwareBuffer.cpp`, `LibGfx/AndroidVulkanImage.cpp` |
| Règles par site : HTTPS, scripts, cadres, polices, sites dangereux, aides à la lecture | `LibFetch/Rust/src/site_rules.rs` |
| Bac à sable sans Landlock, qu’Android interdit | `LibSandbox/` |
| Doigts, lancer du défilement, poignées de sélection | `LibWeb/Bindings/Rust/src/page/pointers/`, `LibCompositing` |
| Remplissage des formulaires, clés d’accès | `LibWeb/Rust/src/html/autofill.rs`, `LibWebView/PlatformAuthenticatorBackendAndroid.cpp` |
| Polices d’Android | `LibGfx/Rust/src/system_fonts/matcher_android.rs` |
| Nom « Lagon » donné aux sites, page d’erreur en français | `LibWebCommon/Loader/UserAgent.h`, `LibFetch/Loader/ErrorPage.html` |

Les pages internes de Ladybird (`about:settings`, `about:history`…) ne sont pas dans l’application, qui a ses propres écrans. Seule
`about:licenses` reste.

## Ce que l’application lui demande

L’application parle au Hub par le pont de `UI/Android/native` : voir [Architecture.md](Architecture.md). Pour ajouter un ordre :

1. Le décrire dans `Services/Hub/HubServer.ipc`, et dans `Services/Hub/Rust/src/commands.rs`.
2. L’exécuter dans `Services/Hub/Operations.cpp`.
3. L’envoyer depuis `UI/Android/native/Engine.cpp`, qui reçoit du JSON.
4. Lui donner une fonction dans `engine/EngineCommands.kt`, et un essai dans `EngineCommandsTest`.

Dans l’autre sens : `HubClient.ipc`, puis `HubConnection.cpp`, puis `engine/EngineEvent.kt`.

## Les règles par site

`site_rules.rs` reçoit une règle par ligne : `<sujet> on|off [site]`. Une règle pour un site l’emporte sur la règle générale.

| Sujet | Effet quand il est `off` |
|---|---|
| `unencrypted`, `unencrypted-in-private` | les pages sans chiffrement sont refusées, partout ou en privé |
| `dangers` | les adresses signalées sont refusées ; `dangers /chemin` donne la liste |
| `scripts`, `scripts-of-others` | JavaScript, ou celui des autres sites |
| `frames-of-others`, `fonts-of-others` | cadres et polices des autres sites |
| `calls`, `websockets`, `pings` | appels vidéo, connexions ouvertes, mesures de clics |

`underlined-links`, `spaced-text`, `system-font` et `stillness` marchent à l’envers : ils ajoutent une aide à la lecture quand ils sont
`on`.

La liste des dangers est un fichier trié d’empreintes de 8 octets (SHA-256 du nom du site, puis de l’adresse). L’application la
fabrique (`danger/DangerIndex.kt`), le moteur y cherche par dichotomie.

## Le construire et le vérifier

[Building.md](Building.md) donne les commandes. Sans tout construire, l’artefact `engine-logs-…` permet de vérifier un fichier C++ en
quelques secondes, et `cargo check` un paquet Rust.

Les essais du moteur sont dans `Tests/`. Ils viennent de Ladybird et se lancent sur un ordinateur sous Linux
([Testing.md](../Testing.md)) :

```bash
Meta/ladybird.py test
```

Ceux qui pilotaient le navigateur pour ordinateur sont partis avec lui. Les autres n’ont pas été relancés depuis ce retrait : c’est à
faire avant de s’y fier. Dans Lagon, ce sont les pages d’essai de `UI/Android/device-test/pages`, ouvertes sur un téléphone virtuel,
qui disent si le moteur marche.

## Reprendre les corrections de Ladybird

Le dépôt n’a qu’une branche, `android`. Les nouveautés de Ladybird se prennent à la source :

```bash
git remote add ladybird https://github.com/LadybirdBrowser/ladybird.git
git fetch ladybird master
git switch -c reprise android
git merge ladybird/master
```

- **Fichiers retirés ici et modifiés là-bas** (interface Qt, outils, essais) : les retirer de nouveau.
  ```bash
  git status --porcelain | sed -n 's/^DU //p' | xargs -r git rm --quiet
  ```
- **Autres conflits** : ils touchent surtout `vcpkg.json`, `Meta/CMake` et les fichiers du tableau ci-dessus. Garder les deux
  intentions.
- **Ce que Ladybird ajoute** : lancer `Meta/Android/check-origins.py`, puis comparer `HubClient.ipc` et `HubServer.ipc` avec le pont.
- Envoyer sur une branche `android-reprise` : GitHub Actions construit l’APK et l’essaie. La fusion dans `android` vient après.

Un clone incomplet (`git clone --depth`) fait perdre du code pendant une fusion, sans prévenir :
`git rev-parse --is-shallow-repository` doit répondre `false`.

À faire au moins une fois par mois, et dès qu’une faille est annoncée.

## Prendre de la distance avec Ladybird

Le propriétaire veut un moteur de plus en plus à lui. Refaire un moteur entier demande des années à une équipe : Ladybird compte environ
2,5 millions de lignes. Lagon avance donc morceau par morceau, là où un téléphone gagne quelque chose à une autre solution :

| Morceau | Pourquoi | État |
|---|---|---|
| Vidéo, son, appareil photo | Les décodeurs du téléphone usent moins la batterie | fait |
| Contenus protégés | Ladybird n’a rien | fait |
| Blocage et règles par site | Règles lisibles, sans bibliothèque | `site_rules.rs` fait, `adblock` encore là pour les listes |
| Lecture des PDF | Retrait de pdf.js | fait, par Android |
| Affichage et défilement | Sans copie, au rythme de l’écran | en cours |
| Réseau | DNS, certificats révoqués, liste HTTPS propre à Lagon | à faire |
| Dessin | Skia est partagé avec Chrome. Un dessin par Vulkan direct reste une étude | à étudier |

La règle pour choisir : le nouveau morceau est plus sûr, plus rapide ou plus sobre, et une mesure le montre. Sinon, celui de Ladybird
reste, car ses auteurs le corrigent.
