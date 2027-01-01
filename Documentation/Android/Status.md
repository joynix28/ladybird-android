# Où en est le projet

À lire juste après [AGENTS.md](../../AGENTS.md). Ce fichier est mis à jour dans le même envoi que chaque changement, pour qu'une
autre personne ou une autre IA puisse reprendre à tout moment.

**Dernière mise à jour : 1er janvier 2027, 20 h 45 (heure de Paris).**

## En ce moment

- L'affichage des pages marche dans le téléphone virtuel (Android 16), avec et sans le bac à sable.
- Le premier APK envoyé au propriétaire (`0.1.0-dev.6`) reste sur la roue de chargement : la fenêtre du moteur arrivait avant lui.
  C'est corrigé depuis `ede4ec91a`. Le suivant est à lui envoyer, **sous forme de lien** vers GitHub Actions.
- En cours d'écriture : version complète et sécurisée, voir « La suite ».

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
| Accents, arabe, japonais, emoji | marche | téléphone virtuel |
| Onglets, menu, didacticiel, nouvel onglet | marche | téléphone virtuel |
| Bac à sable des pages et du réseau | marche, **pas encore activé** dans l'APK | téléphone virtuel |
| Toucher, défiler, écrire, suivre un lien | à vérifier (positions corrigées dans `f1d774d83`) | `device-test` |
| Messages, questions et listes des pages | écrit | `device-test` |
| Web moderne (JavaScript, CSS, WebAssembly, WebGL…) | à vérifier | `device-test`, page `modern.html` |
| Vidéo et son | écrit | `device-test`, page `media.html` |
| Caméra, micro et appels (WebRTC) | écrit | `device-test`, page `capture.html` |
| Navigation privée, zoom, version pour ordinateur | écrit | tests |
| Téléchargements, envoi de fichiers, documents de l'appareil | écrit | |
| Autorisations, notifications, position | écrit | |
| Bloqueur de publicités et de traqueurs | écrit | |
| Adresses du réseau local (Android 17) | écrit | tests |
| Widgets, raccourcis, partage, mode lecture, lecteurs d'écran | écrit | tests |
| Affichage par la carte graphique | **absent** : les images passent par la mémoire, ce qui coûte en fluidité et en batterie | |
| Décodage matériel des vidéos | **absent** : le processeur les décode | |

## La suite, dans l'ordre

1. Activer le bac à sable pour tous, et écrire ceux du son, de la caméra et de la carte graphique ([Security.md](Security.md)).
2. Essais de sécurité : pages piégées, mauvais certificats, autorisations, sortie du bac à sable.
3. Regarder les résultats de `device-test` et corriger ce qu'ils montrent.
4. Réécrire les trois fichiers qui viennent de WebKit : `AK/Checked.h`, `AK/Function.h`, `Libraries/LibWebCommon/PixelUnits.h`.
5. Lecture à voix haute dans le mode lecture, et navigation privée plus visible.
6. Dessiner avec la carte graphique dans des `AHardwareBuffer`, montrés sans copie par un `SurfaceControl`.
7. Décoder les vidéos avec `MediaCodec`.
8. Isoler les pages dans des services `isolatedProcess`.
9. Réduire la taille de l'APK : un APK par architecture, et un `ladybird-hub` sans le moteur de rendu dedans.

## Journal

| Date | Changement |
|---|---|
| 1er janvier 2027, 20 h 38 | Caméra et micro d'Android, adresses locales, ouverture de documents, essais du web moderne et des médias |
| 1er janvier 2027, 20 h 30 | Son avec AAudio, bac à sable sans Landlock, affichage corrigé |
| 1er janvier 2027, 19 h 56 | Le moteur compile entièrement ; premier APK universel |
