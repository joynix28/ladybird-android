# Feuille de route

Ce qui reste à faire, dans l’ordre prévu. [Status.md](Status.md) dit ce qui est en cours aujourd’hui. Un point fait quitte cette page
et entre dans [Features.md](Features.md).

Chaque point dit ce que le propriétaire a demandé, ce qui existe déjà et par où commencer. Une personne ou une IA peut en prendre un
sans connaître l’historique.

## 1. Avant la version 1.0

| Point | Où ça en est | Par où commencer |
|---|---|---|
| **WebGL sur de vrais téléphones** | Écrit, refusé par l’émulateur (`EGL_BAD_MATCH`), jamais confirmé sur un téléphone | `Services/Compositor/OpenGLContext.cpp`, journal technique d’un téléphone |
| **Dessin par la puce graphique** | En essai dans *Réglages → En essai*, car rien ne s’affichait sur le Xiaomi 15 avec la première version | `UI/Android/native/FramePainter.cpp`, `ui/PaintingTrial.kt` |
| **Bac à sable** du dessin, des vidéos, du son et de la caméra | Absent, voir [Security.md](Security.md#ce-qui-manque) | `Services/*/SandboxAndroid.cpp`, liste des appels vus dans le journal |
| **Révocation des certificats** | Absente | Listes compressées mises à jour chaque jour, comme `danger/` |
| **StrongBox, MTE, mode « Protection avancée » d’Android** | À écrire | `logins/LoginCipher.kt`, `privacy/PinVault.kt`, `engine/EngineFiles.kt` |
| **Traduction des pages** | Le moteur sait demander une traduction, l’application ne répond pas encore | Questions `translate` et `detectLanguage` de `EngineEvent.kt`, moteur de traduction sur l’appareil |
| **Mesures face à Chrome** sur le même téléphone | À faire : démarrage, Speedometer, mémoire, batterie | `UI/Android/device-test`, tableau dans le README avec les conditions de mesure |
| **Build d’ANGLE sans les scripts de WebKit** | La compilation d’ANGLE passe par des fichiers CMake venus de WebKit, sans trace dans l’APK | `Meta/CMake/vcpkg/overlay-ports/angle` |

## 2. Transfert et comptes

- **Transfert par la caméra.** L’ancien téléphone affiche une suite de QR codes, le nouveau les filme, puis demande le code. Ni Wi-Fi,
  ni Bluetooth, ni serveur. Le contenu et le chiffrement existent (`transfer/`) ; il reste le découpage en images et la lecture en
  continu (`pages/CodeScanner.kt`).
- **Cartes bancaires et adresses**, chiffrées comme les mots de passe, remplies après l’empreinte.
- **Mot de passe du navigateur**, pour les téléphones sans verrouillage.
- **Remplir dans les autres applications** : service de saisie automatique et fournisseur d’identifiants d’Android.
- **Fusion** des mots de passe en double.

## 3. Pages et documents

- Lecteur de Word, Excel, PowerPoint et EPUB en lecture seule, dans un processus isolé. Chaque format se désactive.
- Formats de FFmpeg encore absents : MKV, AVI, DivX, AC-3.
- `MediaRecorder`, pour les sites qui enregistrent la voix ou la caméra.
- Directs (HLS, DASH) sans lecteur fourni par le site, son et vidéo en arrière-plan, image dans l’image.
- Applications web installables, pages gardées hors ligne.
- Extensions de Firefox : le catalogue existe en bêta ; il manque des API à certaines.

## 4. Vie privée et contrôle

- **Panneau vie privée** : ce qui a été bloqué, autorisations accordées, connexions du navigateur.
- **Profils** séparés, et deux comptes d’un même site côte à côte.
- Autorisations de plus : appareils du réseau local, choix du haut-parleur, redirections vers un autre site, autorisation pour une
  durée.
- **Veille de sécurité** : un écran et un contrôle hebdomadaire de GitHub Actions qui ouvre un ticket quand une faille touche une
  bibliothèque de Lagon.
- Rapport de plantage préparé par l’application et **envoyé par la personne elle-même**. Aucun envoi automatique : une clé GitHub dans
  l’application serait lisible par tout le monde.

## 5. Confort

- **Actualités** sur la page d’accueil, par flux RSS, selon le pays et la langue, sans clé ni pistage.
- Outils : pipette à couleurs, code source, console, gestionnaire de tâches, débogage à distance.
- Thèmes de Firefox, polices au choix, défilement automatique.
- Widgets refaits, plus nombreux.
- D’autres langues que le français et l’anglais.

## 6. Plus loin

- **Réalité virtuelle (WebXR).** Le moteur n’a rien pour ça. Il faut WebGL confirmé, puis l’API `navigator.xr`, les capteurs du
  téléphone et un rendu pour chaque œil (lunettes de type Cardboard).
- **WebGPU**, sur Vulkan.
- Signature de l’APK hybride, qui résiste aux futurs ordinateurs quantiques (schéma v3.2 d’Android 17).
- Remplacement du moteur, morceau par morceau : voir [Engine.md](Engine.md#prendre-de-la-distance-avec-ladybird).

## Ce qui ne se fera pas

| Demande | Raison |
|---|---|
| FairPlay | N’existe que sur les appareils d’Apple |
| Google Safe Browsing | Réservé à un usage non commercial, avec une clé Google. Lagon compare les adresses avec des listes libres, sur le téléphone |
| Statistiques envoyées à GitHub | Demanderait une clé dans l’application, que n’importe qui pourrait en extraire |
| Synchronisation par un serveur | Le projet n’a pas de serveur, et n’en veut pas : rien à pirater, rien à payer |
