# Où en est le projet

À lire juste après [AGENTS.md](../../AGENTS.md). Ce fichier est mis à jour dans le même envoi que chaque changement, pour qu'une
autre personne ou une autre IA puisse reprendre à tout moment.

**Dernière mise à jour : 2 janvier 2027, 0 h 25 (heure de Paris).**

## En ce moment

- La **bêta 11** (`0.1.0-dev.11`) est publiée en pré-version et a été essayée par le propriétaire sur son Xiaomi 15. Ce qu'il en
  dit, et qui passe avant tout le reste :

| Son retour | Où ça en est |
|---|---|
| Le défilement fait bizarre | cause trouvée : la page allait trois fois plus vite que le doigt, et s'arrêtait trop tôt. Corrigé dans `PageGestures.kt` et `scroll_fling.rs`, à voir dans la bêta 12 |
| Le mode ordinateur ne fait rien | corrigé : il est propre à chaque onglet et donne à la page la largeur d'un écran d'ordinateur (`Viewport.forDesktopSite`) |
| L'apparence est trop basique, peu de choix | refaite : police Inter, barre flottante translucide, icônes fines, onglets en cartes, accueil bord à bord, menu en tuiles de couleur ; studio (`ui/Studio*.kt`, `settings/Look.kt`) pour tout changer |
| Choisir ce qui est bloqué : pubs, cookies, vie privée, protocoles | écrit : centre de protection (`ui/ProtectionScreen.kt`, `settings/Protection.kt`, `settings/FilterLists.kt`) |
| Le moteur de recherche n'est pas dans le didacticiel | écrit : nouveau didacticiel (`ui/WelcomeScreen.kt`), 26 moteurs et un à soi (`settings/SearchEngine.kt`) |
| Voir la sécurité et le certificat d'un site | écrit : cadenas, puis « Certificat » (`ui/CertificateScreen.kt`, `pages/SiteCertificate.kt`) |
| Aucun DRM | à faire, après le décodage des vidéos par `MediaCodec` |
| WebGL absent | ANGLE est construit pour Android depuis cet envoi, à voir dans la bêta 12 |
| Image dans l'image, son et vidéo en arrière-plan, directs | image dans l'image écrite (`media/PictureInPicture*.kt`, `HubConnection::pip_open`), pour la bêta 13 ; le son en arrière-plan passe par `media/PlaybackService.kt` |

- Il veut aussi **tout ce que Chrome, Edge, Firefox et Safari savent faire, refait à notre façon**. La liste est dans
  [Features.md](Features.md) : 1009 fonctions et l'état de chacune. Elle est à tenir à jour à chaque bêta
  (`Features/features.txt`, puis `python3 Documentation/Android/Features/write-features.py`).
- Sa façon de faire : d'abord construire, puis l'APK par GitHub Actions, **et les essais seulement une fois l'APK produit**.
- Les APK sont signés avec la clé du propriétaire (secret `ANDROID_SIGNING_KEY`, voir [Releasing.md](Releasing.md)).
- Les bêtas vont en **pré-version** GitHub (`beta-12`, `beta-13`…), les versions finies en version normale (`android-v…`). L'APK
  lui est aussi envoyé directement : les artefacts de GitHub Actions se téléchargent trop lentement chez lui.

## Comment savoir si tout marche

1. Onglet **Actions** du dépôt, workflow **Android** sur la branche `android` : il construit le moteur, l'APK, puis s'en sert
   dans un téléphone virtuel.
2. L'artefact `device-test-36` contient une capture d'écran par étape, le journal du téléphone et un fichier de résultats par page
   d'essai. Les pages d'essai sont dans `UI/Android/device-test/pages`.
3. L'artefact `apk` est celui à donner au propriétaire.

## Ce qui est vérifié, et comment

« Écrit » veut dire que le code est là, mais que personne ne l'a encore vu marcher sur un téléphone.

| Partie | État | Vérifié par |
|---|---|---|
| Moteur pour ARM 64 et x86 64, APK universel | marche | GitHub Actions |
| Application sans avertissement ni erreur lint | marche | GitHub Actions |
| Tests de l'application | environ 975 passent | GitHub Actions |
| Afficher une page, sites en HTTPS | marche | téléphone virtuel |
| VP8, VP9, AV1, Opus, Vorbis, MP3, FLAC, WAV, Web Audio, lecture en flux (MSE) | marche | téléphone virtuel, `media.html` |
| H.264, H.265 et AAC | marche | téléphone virtuel, `media.html` (12 essais sur 12) |
| Accents, arabe, japonais, emoji | marche | téléphone virtuel |
| Onglets, menu, didacticiel, nouvel onglet | marche | téléphone virtuel |
| Bac à sable des pages et du réseau | marche, activé depuis la bêta 12 | téléphone virtuel, mode `sandbox` |
| Pages piégées (cookies, cadres, CSP, adresses du système…) | 22 essais sur 23 réussis, le dernier tenait à l'essai lui-même | `device-test`, page `attacks.html` |
| Mauvais certificats | 10 sur 11 refusés : un certificat **révoqué** est encore accepté | `device-test`, badssl.com |
| Toucher, écrire, suivre un lien | marche | `device-test` |
| Défilement fidèle au doigt, élan, arrêt d'un doigt | réécrit, à vérifier sur un vrai téléphone | `PageGesturesTest`, `scroll_fling.rs` |
| Mode ordinateur par onglet | réécrit, à vérifier | `TabManagerTest` |
| Messages, questions et listes des pages | marche | `device-test` |
| Web moderne (JavaScript, CSS, WebAssembly…) | 39 essais sur 42 réussis ; manquaient le tactile et WebGL (ajoutés, à vérifier) et WebGPU | `device-test`, page `modern.html` |
| Caméra, appel vidéo (WebRTC) entre deux pages | marche sans bac à sable ; un blocage corrigé dans `Seccomp.cpp`, à vérifier avec | `device-test`, page `capture.html` |
| Micro | écrit | `device-test`, page `capture.html` |
| Navigation privée, zoom, version pour ordinateur | écrit | tests |
| Téléchargements, envoi de fichiers, documents de l'appareil | écrit | |
| Autorisations, notifications, position | écrit | |
| Bloqueur de publicités, de traqueurs et de sites dangereux (listes de uBlock Origin et EasyList) | marche | `device-test`, page `advertising.html` |
| Studio de personnalisation | écrit | tests |
| Adresses du réseau local (Android 17) | écrit | tests |
| Widgets, raccourcis, partage, mode lecture, lecteurs d'écran | écrit | tests |
| Affichage par la carte graphique | **absent** : les images passent par la mémoire, ce qui coûte en fluidité et en batterie | |
| Décodage matériel des vidéos | **absent** : le processeur les décode | |

## La suite, dans l'ordre

1. **Bêta 12** : nouvelle apparence, défilement, mode ordinateur, bac à sable, WebGL, studio, centre de protection, didacticiel,
   moteurs de recherche, certificat. L'envoyer au propriétaire en APK, avec le lien prérempli de la pré-version, et lui dire ce
   qui manque encore.
2. **Bêta 13** : un seul programme pour ouvrir les fichiers du bac à sable, onglets en veille avec leur historique, bouton pour
   redémarrer le moteur, image dans l'image. À vérifier dans le journal du téléphone virtuel : plus de « Trimming phantom
   processes », et au plus une vingtaine de programmes. WebGL reste à voir dans l'émulateur.
3. Dossiers de favoris et sites épinglés à l'accueil, applications web
   installables, mots de passe et clés d'accès, image dans l'image, son et vidéo en arrière-plan, directs. Le moteur sait déjà
   demander une petite fenêtre (`pip_open`).
4. Au moins 30 widgets. Élément à masquer du doigt. Barre qui se réduit en défilant.
5. uBlock Origin lui-même : le moteur accepte de vraies extensions (`install_extension_from_file`), l'application doit encore
   montrer leurs questions et leurs fenêtres.
6. Décoder les vidéos avec `MediaCodec`, puis DRM (Widevine par `MediaDrm`), qui en dépend.
7. Dessiner avec la carte graphique dans des `AHardwareBuffer`, montrés sans copie par un `SurfaceControl`.
8. Certificats révoqués, pages dans des services `isolatedProcess`, bac à sable du son, de la caméra et de la carte graphique.
9. Deux comptes à la fois, page à écouter, et les idées proposées au propriétaire : autorisation à durée, position au choix, onglet à
   plus tard, pages gardées hors ligne, bouton panique.
10. Réduire la taille de l'APK : un `ladybird-hub` sans le moteur de rendu dedans.

## Journal

| Date | Changement |
|---|---|
| 2 janvier 2027, 0 h 25 | Mises à jour dans l'application, un APK par type d'appareil, onglets mis en veille : Android arrêtait le moteur au-delà d'une dizaine d'onglets |
| 2 janvier 2027, 0 h 15 | Nouvelle apparence, centre de protection, didacticiel, 26 moteurs de recherche, certificat du site, liste des 1009 fonctions |
| 1er janvier 2027, 23 h 25 | Retours de la bêta 11 : défilement, mode ordinateur, studio, WebGL, bac à sable activé, essais de sécurité |
| 1er janvier 2027, 21 h 15 | Noms des sites trouvés hors du bac à sable, H.264 et AAC, derniers fichiers venus de WebKit réécrits |
| 1er janvier 2027, 21 h 10 | Listes du bloqueur, pages accessibles remises à jour, signature avec la clé du propriétaire |
| 1er janvier 2027, 20 h 55 | Défilement et zoom : le moteur répond aux touchers ; page d'erreur en français |
| 1er janvier 2027, 20 h 38 | Caméra et micro d'Android, adresses locales, ouverture de documents, essais du web moderne et des médias |
| 1er janvier 2027, 20 h 30 | Son avec AAudio, bac à sable sans Landlock, affichage corrigé |
| 1er janvier 2027, 19 h 56 | Le moteur compile entièrement ; premier APK universel |
