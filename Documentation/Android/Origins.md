# D’où vient le code

Lagon n’utilise **aucun code de Chromium, de Firefox ni de Safari**. Cette page dit d’où vient le reste, et
[`Meta/Android/check-origins.py`](../../Meta/Android/check-origins.py) le vérifie à chaque construction : il lit les mentions d’auteur
des sources, la liste des bibliothèques et le contenu de l’APK. S’il trouve un morceau d’un autre navigateur, l’APK n’est pas
construit.

## Le moteur

Le moteur est celui de [Ladybird](https://github.com/LadybirdBrowser/ladybird), écrit de zéro par ses auteurs à partir des normes du
web. Lagon part de sa version `d4cd3f57a` (1er janvier 2027). Le portage vers Android s’appuie aussi sur trois travaux publics, sous la
même licence BSD :

- <https://github.com/TenLux-dev/ladybird-android>
- <https://github.com/drkai-lab/ladybird-android>
- l’ancien dossier `UI/Android` de Ladybird, avant son retrait

[Engine.md](Engine.md) dit ce que Lagon a changé ou ajouté dedans.

## L’application

Le dossier `UI/Android` est écrit pour Lagon : interface, onglets, mots de passe, téléchargements, widgets, pont avec le moteur,
essais. Aucun écran ne vient d’un autre navigateur, et rien n’est tiré d’un APK décompilé.

## Ce que Lagon a retiré de Ladybird

| Morceau | Origine | Date |
|---|---|---|
| pdf.js, le lecteur de PDF de Firefox | Mozilla | 2 janvier 2027. **Toutes les bêtas jusqu’à la 14 le contenaient.** Android dessine maintenant les PDF, dans un processus isolé |
| Derniers fichiers repris de WebKit, et fonctions mathématiques `fdlibm` | Apple, Sun | 1er janvier 2027, réécrits |
| Essais d’expressions régulières de V8 et de WebKit | Google, Apple | 2 janvier 2027. Ils ne sont jamais entrés dans l’APK |
| Interface pour ordinateur (Qt) | Ladybird | 2 janvier 2027 |

## Les bibliothèques

Une bibliothèque est un outil que beaucoup de programmes partagent. Certaines sont écrites par Google ou Mozilla et servent aussi
ailleurs que dans leurs navigateurs. Lagon s’en sert telles quelles. Leurs licences complètes sont dans l’application, *Réglages →
À propos → Licences*.

### En C et C++

| Bibliothèque | Rôle | Auteurs |
|---|---|---|
| Skia 148 | Dessin des pages | Google |
| ANGLE 8154 | WebGL sur Vulkan | Google |
| FreeType 2.13, HarfBuzz 10.2 | Lettres et mise en forme du texte | projets libres |
| ICU 78.3 | Langues, dates, tri | Consortium Unicode |
| OpenSSL 3.6.5 | Chiffrement | projet OpenSSL |
| curl 8.24, nghttp2, nghttp3, ngtcp2 | HTTP/1, HTTP/2, HTTP/3 | projets libres |
| FFmpeg 9.1, dav1d, libvpx, Opus | Vidéo et son | FFmpeg, VideoLAN, Alliance for Open Media, Xiph |
| libjpeg-turbo, libpng, libspng, libwebp, libavif, libyuv, wuffs | Images | projets libres, Google |
| SQLite 3.54 | Base de données | SQLite |
| zlib, Brotli, Zstandard, bzip2 | Compression | projets libres, Google, Meta |
| SDL 3 | Manettes de jeu | libsdl.org |
| libpsl, libidn2, libunistring | Noms de domaine | projet GNU, rockdaboot |
| simdutf, fast_float, zmij, abseil | Texte et nombres | projets libres, Google |

FFmpeg, libidn2 et libunistring sont sous licence LGPL : le code de ce dépôt permet de refaire l’application avec une version modifiée
de chacune.

### En Rust

330 paquets de [crates.io](https://crates.io), presque tous sous licence MIT ou Apache 2.0. Les plus importants :

| Paquet | Rôle | Auteurs |
|---|---|---|
| `webrtc` 0.17 | Appels vidéo | webrtc-rs |
| `rustls`, `ring` | Chiffrement des appels vidéo | rustls, Brian Smith |
| `tokio` | Tâches en parallèle | Tokio |
| `encoding_rs`, `chardetng` | Anciens codages de texte | Henri Sivonen, pour Mozilla |
| `url`, `idna` | Adresses | projet Servo |
| `adblock` 0.14 | Lecture des listes de filtres | Brave. Écrit en Rust, à part de Chromium |

### Dans l’application

AndroidX, Jetpack Compose, Material 3, Navigation 3, Room, DataStore (Google, Apache 2.0) ; Kotlin et ses bibliothèques (JetBrains,
Apache 2.0) ; ZXing, pour les QR codes (Apache 2.0).

## Extensions, polices, icônes

| Quoi | Origine | Licence |
|---|---|---|
| Ghostery | [ghostery/ghostery-extension](https://github.com/ghostery/ghostery-extension), paquet signé par Mozilla, pas modifié | GPL 3.0 |
| uBlock Origin Lite | [uBlockOrigin/uBOL-home](https://github.com/uBlockOrigin/uBOL-home), paquet signé par Mozilla, pas modifié | GPL 3.0 |
| Atkinson Hyperlegible Next | Braille Institute | OFL 1.1 |
| Bricolage Grotesque | Mathieu Triay | OFL 1.1 |
| Icônes `ic_…` | Material Symbols de Google | Apache 2.0 |
| Raie, eau, icône de l’application | dessinées pour Lagon | BSD, et voir [Reusing.md](Reusing.md#un-nom-à-soi) |

Les extensions sont des programmes séparés, que l’utilisateur peut désactiver ou retirer. Le moteur comprend les extensions de Firefox
parce qu’il suit la norme [WebExtensions](https://w3c.github.io/webextensions/), sans code de Firefox.

## Listes lues sur Internet

| Liste | Pour | Licence |
|---|---|---|
| [Phishing.Database](https://github.com/Phishing-Database/Phishing.Database) | Sites trompeurs | MIT |
| [URLhaus, par malware-filter](https://gitlab.com/malware-filter/urlhaus-filter) | Sites qui diffusent des logiciels malveillants | CC0 et MIT |

Le téléphone télécharge la liste entière et compare sur place : aucune adresse visitée n’est envoyée.

## Ce qui reste

- **Scripts de construction d’ANGLE** (`Meta/CMake/vcpkg/overlay-ports/angle`) : ils viennent de WebKit, par l’intermédiaire de vcpkg.
  Ils servent à compiler ANGLE et n’entrent pas dans l’APK. Leur remplacement est dans la [feuille de route](Roadmap.md).
- **`SkiaVulkanMemoryAllocator.cpp`** suit une classe de Skia, avec sa mention d’auteur.
- **Le nom de certains fichiers** parle encore de Ladybird (`libladybird-render.so`, `LibWebView`…). Les changer compliquerait la reprise
  des corrections de sécurité du moteur.
- **Le protocole de débogage** que le moteur sait parler est celui des outils de Firefox. C’est un langage public, réécrit par
  Ladybird.
