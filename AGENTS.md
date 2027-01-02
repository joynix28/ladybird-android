# Reprendre ce projet

Pour la personne ou l’IA qui continue. À lire en entier avant de toucher au code, puis [Status.md](Documentation/Android/Status.md)
pour savoir où en est chaque point, et [Roadmap.md](Documentation/Android/Roadmap.md) pour ce qui vient ensuite.

Le dépôt n’a qu’une branche, `android`, avec le code, ce guide et l’état du projet. Rien d’important n’existe ailleurs.

**Pour le propriétaire, si l’IA s’arrête** : ouvrir une autre IA qui a accès à ce dépôt, et lui envoyer ceci.

> Ouvre le dépôt joynix28/ladybird-android. Lis AGENTS.md, puis Documentation/Android/Status.md et Roadmap.md. Dis-moi en français
> simple où en est le projet, puis continue avec le premier point de la feuille de route.

## Ce que veut le propriétaire

- Un vrai navigateur Android, nommé **Lagon**, à utiliser au quotidien à la place de Firefox sans rien perdre.
- **Aucun code de Chromium, de Gecko (Firefox) ni de WebKit (Safari)**, ni WebView, ni copie, ni APK décompilé. Leurs fonctions servent
  d’exemple, jamais leur code. Les bibliothèques (FFmpeg, Skia, ICU…) conviennent. [Origins.md](Documentation/Android/Origins.md) tient
  le compte, et `Meta/Android/check-origins.py` bloque la construction si l’affirmation devient fausse.
- Le moteur est celui de Ladybird, le seul autorisé, et Lagon s’en éloigne morceau par morceau
  ([Engine.md](Documentation/Android/Engine.md#prendre-de-la-distance-avec-ladybird)).
- **La sécurité passe avant le reste.** Puis la fluidité, puis le soin de l’interface.
- Une interface légère **et** belle, qui ne ressemble à aucune autre. Il rejette ce qui a l’air banal ou écrit par une IA.
- Kotlin, Compose, Material 3 Expressive. Android 13 au minimum. Il essaie sur un Xiaomi 15 sous Android 17 ; Samsung, Pixel et les
  autres comptent aussi.
- Une mise à jour ne fait perdre aucun réglage.
- Ghostery et uBlock Origin Lite tels que leurs auteurs les publient. Extensions de Firefox en bêta.
- Tout est construit et vérifié par GitHub Actions. L’APK lui est envoyé directement, et les bêtas vont en pré-version GitHub.
- La documentation dit vrai, pour lui, pour les développeurs et pour les IA. Elle change dans le même envoi que le code.
- Il est cité partout où le code sert : voir [Reusing.md](Documentation/Android/Reusing.md).

Il ne connaît pas bien le développement : les réponses lui sont faites en français, simplement, sans jargon, avec un « non » clair
quand une chose est impossible. Ses essais ont lieu sur son téléphone, d’où il dicte ses messages.

## Où travailler

| Pour changer… | Regarder |
|---|---|
| un écran | `UI/Android/app/src/main/kotlin/…/ui/` |
| un comportement du navigateur | `Browser.kt`, `tabs/`, `pages/`, `downloads/` |
| un texte | `res/values/strings.xml` **et** `res/values-fr/strings.xml` |
| ce que l’application demande au moteur | `EngineCommands.kt` et `UI/Android/native/Engine.cpp` |
| ce que le moteur dit à l’application | `UI/Android/native/HubConnection.cpp` et `EngineEvent.kt` |
| la construction | `Meta/Android/build-engine.sh`, `.github/workflows/` |

| Lire… | Pour |
|---|---|
| [App.md](Documentation/Android/App.md) | l’application, et comment ajouter un réglage, un écran, une langue |
| [Engine.md](Documentation/Android/Engine.md) | le moteur, ce qui a changé, comment reprendre les corrections de Ladybird |
| [Architecture.md](Documentation/Android/Architecture.md) | ce qui relie les deux |
| [Building.md](Documentation/Android/Building.md) | construire et vérifier |
| [Security.md](Documentation/Android/Security.md) | ce qui protège, et ce qui manque |
| [Releasing.md](Documentation/Android/Releasing.md) | publier une version |
| [Features.md](Documentation/Android/Features.md) | la liste des fonctions et leur état |

## Comment travailler

1. Construire, produire l’APK par GitHub Actions, **puis** essayer. Une bêta à chaque lot, avec ce qui marche et ce qui manque.
2. Une modification de l’application seule se vérifie en six minutes. Une modification du moteur ou du pont demande le workflow complet :
   vérifier d’abord la syntaxe avec les en-têtes de `engine-logs-…`.
3. Regarder les images de `device-test-36` : un passage au vert ne dit pas que la page est belle.
4. Les avertissements sont des erreurs, en Kotlin, dans lint et en C++. Les corriger plutôt que les taire.
5. Le C++ et le Rust suivent le style de Ladybird (`Documentation/CodingStyle.md`), messages de commit compris :
   `Partie: Ce que fait le changement`.
6. Les textes français ne s’adressent pas à la personne (`StringsTest`) et suivent les règles d’[App.md](Documentation/Android/App.md#les-textes).
7. Mettre à jour `Status.md`, et selon le cas `Security.md`, `Origins.md`, `Features.md`, dans le même envoi que le code. N’y écrire que
   ce qui est vérifié : « écrit » n’est pas « marche ».

## Ce qu’il ne faut pas faire

- Désactiver le bac à sable (`--disable-sandbox`), même pour un essai.
- Écrire la clé de signature ou son mot de passe dans le dépôt, un journal ou un message.
- Modifier Ghostery ou uBlock Origin Lite, ou répondre à leur place à la question de leur premier démarrage.
- Renommer une clé de réglage.
- Ajouter une bibliothèque sans la noter dans `Origins.md`.

## Les pièges déjà rencontrés

- `AK_OS_LINUX` **et** `AK_OS_ANDROID` sont tous deux définis en C++. En CMake, `LINUX` ne l’est pas sous Android. En Rust,
  `target_os = "linux"` est faux sous Android : il faut écrire `any(target_os = "linux", target_os = "android")`.
- Le système tue (`SIGSYS`) un processus d’application qui utilise un appel système hors de sa liste. Landlock et `execveat`
  en font partie.
- **Android arrête les plus vieux programmes d’une application dès qu’il y en a plus de 32** (« Trimming phantom processes » dans le
  journal), et le moteur entier avec eux. Chaque site affiché en est un. Un seul programme ouvre les fichiers pour tous ceux du
  bac à sable (`start_shared_file_broker`, lancé par le Hub avant son premier fil), et `TabManager.putTabsToSleep` limite les
  onglets éveillés. Ne pas lancer de programme de plus sans y penser.
- Dans l’émulateur, `-gpu swiftshader_indirect` s’arrête avec tout le téléphone sur les ombres : `start-emulator.sh` utilise
  `swangle_indirect`. WebGL y est refusé (`EGL_BAD_MATCH`), ce qui ne dit rien des vrais téléphones.
- Sur le Xiaomi 15, les images faites par la puce graphique n’arrivaient pas à l’écran (bêta 14). Le processeur dessine donc, et *Réglages
  → En essai* propose la puce.
- `_FORTIFY_SOURCE=3` affaiblit les contrôles de la bibliothèque C d’Android, qui ne connaît que 1 et 2.
- Le défilement continue tout seul dans le Compositor : l’application ne doit pas le simuler (`reports_scroll_momentum`).
- Un événement tactile que la page refuse arrive dans `PageGestures.onTouchHandled` : tant qu’il n’est pas arrivé, le doigt
  n’appartient encore à personne.
- L’eau de l’accueil bouge : les essais automatiques coupent les animations du téléphone, sans quoi `uiautomator` n’attend jamais la fin.
- Les bibliothèques (`vcpkg`) demandent environ 25 minutes la première fois.
