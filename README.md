# Lagon

Un navigateur pour Android avec son propre moteur. Ni Chromium, ni Gecko, ni WebKit, ni WebView.

<p align="center"><img src="Documentation/Android/Images/lagon.jpg" alt="Accueil, menu, mots de passe et personnalisation de Lagon" width="860"></p>

Lagon affiche les pages avec un moteur parti de celui de [Ladybird](https://ladybird.org), porté sur Android et complété ici :
décodage des vidéos par la puce du téléphone, contenus protégés, clés d’accès, extensions, règles par site. L’application autour
est écrite en Kotlin. Projet indépendant, tenu par [joynix28](https://github.com/joynix28), sans lien avec la Ladybird Browser
Initiative.

> [!WARNING]
> Lagon est en **bêta**. Son moteur est jeune et n’a pas été audité. Pour la banque, mieux vaut garder un autre navigateur tant que
> [la liste des limites](Documentation/Android/Security.md#ce-qui-manque) n’est pas vide.

## L’installer

1. Ouvrir les [versions publiées](https://github.com/joynix28/ladybird-android/releases).
2. Télécharger le fichier `arm64-v8a`, qui convient à presque tous les téléphones.
3. L’ouvrir, puis autoriser l’installation depuis cette source quand Android le demande.

Android 13 ou plus récent est nécessaire. Ensuite, Lagon se met à jour depuis ses propres réglages.

## Ce qu’il fait

| | |
|---|---|
| **Naviguer** | Onglets, groupes, onglets privés avec verrouillage, favoris en dossiers, historique, recherche dans la page, version pour ordinateur, 26 moteurs de recherche |
| **Protéger** | Ghostery et uBlock Origin Lite fournis, HTTPS uniquement au choix, alerte sur les sites trompeurs, DNS chiffré, proxy, effacement à la fermeture avec sites à garder |
| **Se connecter** | Mots de passe chiffrés par le téléphone, clés d’accès, vérification des mots de passe faibles, réutilisés ou divulgués |
| **Lire** | Mode lecture, lecture à voix haute, thème sombre, taille du texte, liens soulignés, texte espacé |
| **Regarder** | H.264, H.265, AV1, VP9, AAC, Opus… décodés par la puce quand elle sait le faire ; Widevine et ClearKey |
| **Déménager** | Import depuis Chrome, Firefox, Safari, Bitwarden… et fichier chiffré vers un autre téléphone |
| **Personnaliser** | Couleurs, page d’accueil, boutons choisis un par un, icônes seules, noms seuls ou les deux |

La liste complète, avec l’état de chaque point, est dans [Features.md](Documentation/Android/Features.md).

## Ce qu’il ne fait pas encore

WebGPU, l’enregistrement audio et vidéo par les sites (`MediaRecorder`), la réalité virtuelle, la synchronisation. WebGL reste à
confirmer sur de vrais téléphones. Tout ce qui est prévu est dans la [feuille de route](Documentation/Android/Roadmap.md).

## Vie privée

Lagon n’a ni compte, ni publicité, ni statistiques, ni rapport d’erreurs automatique. De lui-même, il ne contacte que ceci :

| Quoi | Où | Quand |
|---|---|---|
| Nouvelles versions de Lagon | GitHub | une fois par jour, désactivable |
| Ghostery et uBlock Origin Lite | Mozilla, GitHub | une fois par jour |
| Listes de sites dangereux | phish.co.za, GitLab | une fois par jour en Wi-Fi, désactivable |
| Mots de passe divulgués | Have I Been Pwned | seulement sur demande ; cinq caractères d’une empreinte sont envoyés |
| Catalogue d’extensions | Mozilla | seulement une fois ouvert |

Les extensions, les moteurs de recherche et les sites ont leurs propres règles.

## Documentation

| Pour… | Lire |
|---|---|
| reprendre le projet, personne ou IA | [AGENTS.md](AGENTS.md), puis [Status.md](Documentation/Android/Status.md) |
| savoir ce qui vient ensuite | [Roadmap.md](Documentation/Android/Roadmap.md) |
| comprendre l’ensemble | [Architecture.md](Documentation/Android/Architecture.md) |
| travailler sur l’application | [App.md](Documentation/Android/App.md) |
| travailler sur le moteur | [Engine.md](Documentation/Android/Engine.md) |
| construire l’APK | [Building.md](Documentation/Android/Building.md) |
| publier une version | [Releasing.md](Documentation/Android/Releasing.md) |
| connaître les protections et les limites | [Security.md](Documentation/Android/Security.md) |
| savoir d’où vient chaque morceau | [Origins.md](Documentation/Android/Origins.md) |
| réutiliser le code | [Reusing.md](Documentation/Android/Reusing.md) |
| signaler une faille | [SECURITY.md](SECURITY.md) |
| signaler un problème ou aider | [CONTRIBUTING.md](CONTRIBUTING.md) |

## Licence

[BSD à deux clauses](LICENSE). Le code peut être repris, modifié et vendu, **à condition de garder les mentions d’auteur** : celle de
joynix28 pour Lagon et celle des développeurs de Ladybird pour leur moteur. [Reusing.md](Documentation/Android/Reusing.md) donne la
phrase à copier. Le nom Lagon et son emblème désignent ce projet ; une version modifiée porte un autre nom.

## In English

Lagon is an Android browser with an engine of its own: no Chromium, Gecko, WebKit or WebView. The engine started as that of
[Ladybird](https://ladybird.org) and was ported to Android here; the app is written in Kotlin. It is a beta, and not ready for
banking. Get it from [Releases](https://github.com/joynix28/ladybird-android/releases) (Android 13 or later). The documentation is in
French, and issues in English are welcome. Report vulnerabilities in private, as [SECURITY.md](SECURITY.md) says. The code is under
the BSD 2-Clause License: keep the copyright notices, including that of joynix28.
