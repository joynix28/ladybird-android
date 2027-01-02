# Reprendre ce projet

Pour la personne ou l'IA qui continue. À lire en entier avant de toucher au code, puis
[Status.md](Documentation/Android/Status.md) pour savoir où en est chaque point et ce qui vient ensuite.

Tout est sur la branche `android` : le code, ce guide et l'état du projet. Rien d'important n'existe ailleurs.

**Pour le propriétaire, si l'IA s'arrête** : ouvrir une autre IA qui a accès à ce dépôt, et lui envoyer ceci.

> Ouvre le dépôt joynix28/ladybird-android sur la branche android. Lis AGENTS.md, puis Documentation/Android/Status.md. Dis-moi
> en français simple où en est le projet, puis continue avec le premier point de « La suite ».

## Ce que veut le propriétaire

- Un vrai navigateur Android, **sans Chromium, sans Gecko, sans WebView**, et sans code copié d'eux ni de Safari. Les
  bibliothèques externes (FFmpeg, Skia, ICU…) conviennent.
- Le moteur est celui de Ladybird, porté depuis ses versions Linux et macOS. La version Windows n'est pas le modèle.
- Kotlin, Compose et Material 3 Expressive pour l'application. Android 13 au minimum. L'ARM 64 bits est indispensable, le
  x86 64 bits est un plus.
- La sécurité passe avant le reste, puis la fluidité et le soin de l'interface.
- Les textes français sont à la voix passive, sans s'adresser à l'utilisateur : « cette action n'a pas pu être faite » et
  non « vous ne pouvez pas faire ça ». `StringsTest` le vérifie.
- Tout est construit et vérifié par GitHub Actions.
- Ne rien perdre en quittant Chrome, Edge, Firefox ou Safari : chaque fonction est refaite à notre façon, jamais copiée. La liste
  est [Features.md](Documentation/Android/Features.md).
- L'ordre de travail : construire, produire l'APK par GitHub Actions, **puis** faire les essais. Une bêta lui est envoyée à chaque
  lot, avec ce qui marche et ce qui manque.
- Il ne connaît pas bien le développement : les réponses lui sont faites en français, simplement, sans jargon.

## Où travailler

La branche de travail est `android`. `master` suit le projet Ladybird et n'est jamais modifiée à la main.

| Pour changer… | Regarder |
|---|---|
| un écran | `UI/Android/app/src/main/kotlin/…/ui/` |
| un comportement du navigateur | `Browser.kt`, `tabs/`, `pages/`, `downloads/` |
| un texte | `res/values/strings.xml` **et** `res/values-fr/strings.xml` |
| ce que l'application demande au moteur | `EngineCommands.kt` et `UI/Android/native/Engine.cpp` |
| ce que le moteur dit à l'application | `UI/Android/native/HubConnection.cpp` et `EngineEvent.kt` |
| la construction | `Meta/Android/build-engine.sh`, `.github/workflows/android*.yml` |

[Architecture.md](Documentation/Android/Architecture.md) explique comment tout se tient.

## Comment travailler

1. Une modification de l'application seule se vérifie en quelques minutes : l'envoyer sur une branche `app-…`.
2. Une modification du moteur ou du pont demande le workflow complet. Vérifier d'abord la syntaxe avec les en-têtes de
   l'artefact `engine-logs-…` ([Building.md](Documentation/Android/Building.md)).
3. Toujours regarder les captures d'écran de `device-test-…` : un passage au vert ne dit pas que la page est belle.
4. Les avertissements sont des erreurs, en Kotlin, dans lint et en C++. Les corriger plutôt que les taire.
5. Le style du C++ et du Rust est celui de Ladybird (`Documentation/CodingStyle.md`), messages de commit compris :
   `Partie: Ce que fait le changement`.
6. Mettre à jour `Status.md` (état, journal, heure) et `Security.md` dans le même envoi que le code. Le propriétaire compte
   dessus : c'est ce qui permet à quelqu'un d'autre de reprendre à tout moment.

## Les pièges déjà rencontrés

- `AK_OS_LINUX` **et** `AK_OS_ANDROID` sont tous deux définis en C++. En CMake, `LINUX` ne l'est pas sous Android. En Rust,
  `target_os = "linux"` est faux sous Android : il faut écrire `any(target_os = "linux", target_os = "android")`.
- Le système tue (`SIGSYS`) un processus d'application qui utilise un appel système hors de sa liste. Landlock et `execveat`
  en font partie.
- **Android arrête les plus vieux programmes d'une application dès qu'il y en a plus de 32** (« Trimming phantom processes » dans le
  journal), et le moteur entier avec eux. Chaque site affiché en est un. Un seul programme ouvre les fichiers pour tous ceux du
  bac à sable (`start_shared_file_broker`, lancé par le Hub avant son premier fil), et `TabManager.putTabsToSleep` limite les
  onglets éveillés. Ne pas lancer de programme de plus sans y penser.
- Dans l'émulateur, `-gpu swiftshader_indirect` s'arrête avec tout le téléphone sur les ombres de la nouvelle apparence :
  `start-emulator.sh` utilise `swangle_indirect`.
- Le moteur copie les images des pages par la mémoire (`view_set_presents_from_cpu_memory`), car la voie rapide de Linux
  (dma-buf) n'existe pas telle quelle sous Android. La remplaçante est `AHardwareBuffer`.
- Le défilement continue tout seul dans le Compositor : l'application ne doit pas le simuler (`reports_scroll_momentum`).
- Un événement tactile que la page refuse arrive dans `PageGestures.onTouchHandled` : tant qu'il n'est pas arrivé, le doigt
  n'appartient encore à personne.
- `vcpkg` met environ 25 minutes la première fois. Son cache dépend de `vcpkg.json` et des fichiers de
  `Meta/CMake/vcpkg` : y toucher le refait entièrement.

## Mettre à jour le moteur

Récupérer les nouveautés de Ladybird dans `master`, puis les fusionner dans `android`. Les fichiers du moteur modifiés sont
peu nombreux (`git diff --stat master...android -- AK Libraries Services Meta`), les conflits aussi. Ensuite, comparer
`Services/Hub/HubClient.ipc` et `HubServer.ipc` avec `HubConnection.cpp` et `Engine.cpp` : le compilateur signale ce qui
manque.
