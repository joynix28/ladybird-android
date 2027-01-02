# Où en est le projet

À lire juste après [AGENTS.md](../../AGENTS.md). Ce fichier est mis à jour dans le même envoi que chaque changement, pour qu'une
autre personne ou une autre IA puisse reprendre à tout moment.

**Dernière mise à jour : 2 janvier 2027, 13 h 30 (heure de Paris).**

## En ce moment

- La **bêta 12** a été essayée par le propriétaire dans la nuit du 1er au 2 janvier. Il a rejeté toute l'interface et donné une
  longue liste de défauts. La **bêta 13** n'a pas été envoyée.
- La **bêta 14** répond à cette liste pour l'interface. Son moteur passe par la carte graphique. L'essai sur le téléphone virtuel
  réussit 16 étapes sur 21 ; les cinq autres sont corrigées dans cet envoi, sauf WebGL dans l'émulateur et l'enregistrement du son.
- **Sur le Xiaomi 15, les pages de la bêta 14 restent grises ou blanches** : les images faites par la puce graphique n'arrivent pas à
  l'écran, alors qu'elles y arrivent dans l'émulateur. Tant que la cause n'est pas trouvée, `Browser.ENGINE_ARGUMENTS` contient
  `--force-cpu-painting`, et le processeur dessine les pages comme dans la bêta 12 (bêta 14.1).
- La **bêta 15** ajoute les contenus protégés (DRM). Elle est sur la branche `android-drm`, qui part de `android`.

### Ce qu'il a dit de la bêta 12

| Son retour | Où ça en est |
|---|---|
| Toute l'interface est à refaire, menus plus légers | refaite sur le modèle de ses captures de Firefox : listes simples, un titre, un choix par ligne (`ui/Components.kt`) |
| Textes écrits comme par une IA | règles de <https://github.com/hardikpandya/stop-slop> appliquées aux textes de l'application |
| Aucun DRM ne marche | bêta 15 : ClearKey, Widevine par `MediaDrm`, PlayReady si le téléphone l'a. FairPlay n'existe que chez Apple |
| WebGL ne marche pas | moteur refait pour dessiner dans des `AHardwareBuffer` ; l'émulateur refuse encore, à voir sur son téléphone |
| Défilement saccadé, page qui descend puis remonte | images par la carte graphique, zone de la page de hauteur fixe |
| Widgets qui chargent sans fin | récrits avec `RemoteViews` (`widget/`), à voir sur son téléphone |
| Ghostery et uBlock Origin Lite à la place du bloqueur | en cours : le moteur accepte les extensions signées par Mozilla, leurs écrans s'écrivent |
| Menu envahissant sur un mot, un seul mot copiable | deux poignées et la petite barre du système (`ui/page/TextSelector.kt`) |
| Pas de fenêtre pendant un téléchargement | avis en bas de la page, avec un bouton Ouvrir (`ui/Notices.kt`) |
| Flèche vers la page suivante absente | à côté de Retour |
| Mots de passe, favoris en dossiers, raccourcis, écran d'accueil | faits |
| Réglages des sites, DNS over HTTPS, téléchargements, liens dans les applis, langues, accessibilité | faits |
| PDF, impression, enregistrement d'une page, traduction | en cours |
| Ne plus être un fork de Ladybird | en cours : nom, textes et dépôt |

- Il veut aussi **tout ce que Chrome, Edge, Firefox et Safari savent faire, refait à notre façon**. La liste est dans
  [Features.md](Features.md) : 1009 fonctions et l'état de chacune. Elle est à tenir à jour à chaque bêta
  (`Features/features.txt`, puis `python3 Documentation/Android/Features/write-features.py`).
- Sa façon de faire : d'abord construire, puis l'APK par GitHub Actions, **et les essais seulement une fois l'APK produit**.
- Les APK sont signés avec la clé du propriétaire (secret `ANDROID_SIGNING_KEY`, voir [Releasing.md](Releasing.md)).
- Les bêtas vont en **pré-version** GitHub (`beta-14`, `beta-15`…), les versions finies en version normale (`android-v…`). L'APK
  lui est aussi envoyé directement : les artefacts de GitHub Actions se téléchargent trop lentement chez lui.

## Comment savoir si tout marche

1. Onglet **Actions** du dépôt, workflow **Android** sur la branche `android` : il construit le moteur, l'APK, puis s'en sert
   dans un téléphone virtuel.
2. L'artefact `device-test-36` contient une capture d'écran par étape, le journal du téléphone et un fichier de résultats par page
   d'essai. Les pages d'essai sont dans `UI/Android/device-test/pages`.
3. L'artefact `apk` est celui à donner au propriétaire.

Les messages du moteur sont dans le journal sous l'étiquette `Serenity`, ce que ses programmes écrivent sous `Engine`.

## Ce qui est vérifié, et comment

« Écrit » veut dire que le code est là, mais que personne ne l'a encore vu marcher sur un téléphone.

| Partie | État | Vérifié par |
|---|---|---|
| Moteur pour ARM 64 et x86 64, APK universel | marche | GitHub Actions |
| Application sans avertissement ni erreur lint, environ 1 700 tests | marche | GitHub Actions |
| Pages en HTTPS, Wikipédia, GitHub | marche | téléphone virtuel |
| Affichage par la carte graphique (`AHardwareBuffer`) | marche | téléphone virtuel |
| Vidéo et son : H.264, H.265, VP8, VP9, AV1, AAC, Opus, Vorbis, MP3, FLAC, WAV, flux (MSE), Web Audio | marche, 12 essais sur 12 | `media.html` |
| Web moderne (JavaScript, CSS, WebAssembly…) | 40 essais sur 42 ; manquent WebGL dans l'émulateur et WebGPU | `modern.html` |
| Caméra, appel vidéo entre deux pages | marche | `capture.html` |
| Micro | l'émulateur ne donne que du silence, à voir sur un téléphone | `capture.html` |
| Enregistrement (`MediaRecorder`) | absent du moteur | `capture.html` |
| Pages piégées (cookies, cadres, CSP, adresses du système…) | 23 essais sur 23 | `attacks.html` |
| Mauvais certificats, dont un certificat révoqué | 11 refusés sur 11 | badssl.com |
| Bac à sable des pages, du réseau et des images | marche | téléphone virtuel |
| Toucher, écrire, défiler, suivre un lien, onglets, menus | marche | `device-test.py` |
| Téléchargement avec son avis, recherche dans la page, mode lecture | marche | `device-test.py` |
| Messages, questions et listes des pages | marche | `device-test.py` |
| Poignées de sélection | corrigées dans cet envoi, à voir | `device-test.py` |
| Thème sombre | textes noirs corrigés dans cet envoi, à voir | `device-test.py` |
| Widgets, mots de passe, clés d'accès, notifications, position, réseau local | écrit | tests |
| Décodage matériel des vidéos, contenus protégés | écrit, branche `android-drm` | tests |

## La suite, dans l'ordre

1. **Bêta 15** : contenus protégés. Vérifier dans l'essai `test_protected_media` (ClearKey), puis `widevine.html` et la page
   d'essai du propriétaire, <https://kinescope.com/tools/drm-test>.
2. **Extensions** : Ghostery et uBlock Origin Lite fournis avec l'application, signés par Mozilla, à la place des listes de
   filtres. L'application montre leurs boutons, leurs fenêtres et leurs questions.
3. Traduction des pages, impression et PDF à partir d'une image de la page entière, lecteur de PDF, enregistrement d'une page.
4. Nom et dépôt indépendants de Ladybird : textes, pages d'erreur, licences, étapes pour un nouveau dépôt.
5. Applications web installables, son et vidéo en arrière-plan, `MediaRecorder`, autres autorisations des sites.
6. Deux comptes à la fois, page à écouter, et les idées proposées au propriétaire : autorisation à durée, position au choix, onglet à
   plus tard, pages gardées hors ligne, bouton panique.
7. Pages dans des services `isolatedProcess`, bac à sable du son, de la caméra, de la vidéo et de la carte graphique.

## Journal

| Date | Changement |
|---|---|
| 2 janvier 2027, 13 h 30 | Bêta 14.1 : pages dessinées par le processeur, car rien ne s'affichait sur le Xiaomi 15 |
| 2 janvier 2027, 10 h 45 | Bêta 14 : thème sombre, poignées de sélection, couleur du texte sélectionné |
| 2 janvier 2027, 10 h 17 | Branche `android-drm` : décodage par `MediaCodec`, clés par `MediaDrm` |
| 2 janvier 2027, 9 h 48 | Interface refaite, mots de passe, raccourcis, réglages des sites ; réseau rétabli dans le bac à sable |
| 2 janvier 2027, 0 h 25 | Mises à jour dans l'application, un APK par type d'appareil, onglets mis en veille : Android arrêtait le moteur au-delà d'une dizaine d'onglets |
| 2 janvier 2027, 0 h 15 | Centre de protection, didacticiel, 26 moteurs de recherche, certificat du site, liste des 1009 fonctions |
| 1er janvier 2027, 23 h 25 | Retours de la bêta 11 : défilement, mode ordinateur, WebGL, bac à sable activé, essais de sécurité |
| 1er janvier 2027, 21 h 15 | Noms des sites trouvés hors du bac à sable, H.264 et AAC, derniers fichiers venus de WebKit réécrits |
| 1er janvier 2027, 21 h 10 | Listes du bloqueur, pages accessibles remises à jour, signature avec la clé du propriétaire |
| 1er janvier 2027, 20 h 55 | Défilement et zoom : le moteur répond aux touchers ; page d'erreur en français |
| 1er janvier 2027, 20 h 38 | Caméra et micro d'Android, adresses locales, ouverture de documents, essais du web moderne et des médias |
| 1er janvier 2027, 20 h 30 | Son avec AAudio, bac à sable sans Landlock, affichage corrigé |
| 1er janvier 2027, 19 h 56 | Le moteur compile entièrement ; premier APK universel |
