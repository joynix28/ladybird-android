# Où en est le projet

Ce tableau dit ce qui a été **vérifié**, et comment. « Écrit » veut dire que le code est là mais que personne ne l'a encore
vu marcher sur un téléphone. À mettre à jour à chaque envoi.

Dernière mise à jour : 1er janvier 2027.

| Partie | État | Vérifié par |
|---|---|---|
| Le moteur compile pour ARM 64 et x86 64 | fait | GitHub Actions |
| L'application compile, sans avertissement ni erreur lint | fait | GitHub Actions |
| APK universel en version release | fait | GitHub Actions |
| Tests de l'application | fait, environ 950 | GitHub Actions |
| Afficher une page | à vérifier | `device-test` |
| Toucher, défiler, zoomer, écrire | écrit | `device-test` |
| Onglets, session, favoris, historique | écrit | tests, `device-test` |
| Téléchargements, envoi de fichiers | écrit | |
| Autorisations, notifications, position | écrit | |
| Widgets, raccourcis, partage | écrit | |
| Mode lecture, lecteurs d'écran | écrit | tests |
| Didacticiel | écrit | tests |
| Bac à sable | adapté à Android, **pas activé** | |
| Son | **absent** : le moteur n'a pas encore de sortie audio pour Android | |
| Vidéo | sans accélération matérielle | |
| Affichage par la carte graphique | **absent** : les images passent par la mémoire, ce qui coûte en fluidité et en batterie | |
| Caméra et micro | demandés à l'utilisateur, mais pas encore reliés au moteur | |

## La suite

1. Activer le bac à sable ([Security.md](Security.md)).
2. Le son, avec AAudio (`Libraries/LibAudio`, puis `Meta/CMake/audio.cmake`).
3. Dessiner avec la carte graphique dans des `AHardwareBuffer`, montrés sans copie par un `SurfaceControl`.
4. Décoder les vidéos avec `MediaCodec`.
5. Isoler les pages dans des services `isolatedProcess`.
6. Réduire la taille de l'APK : un APK par architecture, et un `ladybird-hub` sans le moteur de rendu dedans.
7. Demander l'accès au réseau local (`ACCESS_LOCAL_NETWORK`, Android 17) quand une adresse locale est ouverte.
