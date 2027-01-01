# Architecture

L'application et le moteur sont deux mondes qui se parlent par messages.

```
┌────────────────────────── processus de l'application ──────────────────────────┐
│  Kotlin (fil principal)                                                         │
│    MainActivity → BrowserWindow → écrans Compose                                │
│    Browser : Engine, TabManager, DownloadManager, réglages, base de données     │
│        │ commandes (JSON)                    ▲ événements (JSON)                │
│        ▼                                     │                                  │
│  libandroidui.so (fil « Engine »)                                               │
│    Engine → HubConnection → Tab, PageSurface                                    │
└────────┬────────────────────────────────────▲──────────────────────────────────┘
         │ IPC de Ladybird (socket)            │ images des pages (mémoire partagée)
┌────────▼─────────────────────────────────────┴─────────────────────────────────┐
│  ladybird-hub : le chef d'orchestre, qui lance et relie les autres               │
│  ladybird-web-content ×N   ladybird-compositor   ladybird-request-server         │
│  ladybird-image-decoder    ladybird-media-server  …                              │
└────────────────────────────────────────────────────────────────────────────────┘
```

## Les processus

Les programmes du moteur sont rangés dans l'APK sous le nom `lib<programme>.so`, car Android n'extrait que des fichiers
nommés comme des bibliothèques, et ne laisse une application exécuter que ce qui vient de son APK. Le chemin est
`applicationInfo.nativeLibraryDir`.

L'application lance `ladybird-hub` avec une socket, lui décrit l'écran et les préférences (`--ui-info`), puis le Hub lance
les autres. Un site qui fait tomber son processus n'emporte donc ni l'application, ni les autres onglets.

## Le pont

`UI/Android/native` contient peu de logique : il traduit.

| Fichier | Rôle |
|---|---|
| `Engine.cpp` | Démarre le Hub, exécute les commandes de l'application |
| `HubConnection.cpp` | Reçoit ce que dit le Hub, et en fait des événements ou des questions |
| `Tab.cpp` | L'état d'une page, les touches, les défilements |
| `PageSurface.cpp` | Copie les images des pages dans la surface d'Android |
| `EngineEntryPoints.cpp` | Les fonctions appelées par `NativeEngine.kt` |
| `JavaApplication.cpp` | Les appels vers Kotlin |

Les **commandes** sont dans `EngineCommands.kt`, les **événements** dans `EngineEvent.kt`. Une **question** est un événement
qui attend une réponse, comme une demande d'autorisation : elle porte un numéro, que la réponse reprend.

Ce qui arrive du moteur vient de processus qui lisent des pages : l'application ne lui fait pas confiance. Un événement
incomplet ou absurde est ignoré, ce que vérifie `EngineEventRobustnessTest`.

## L'application

`Browser.kt` assemble les parties et distribue les événements. Chaque partie est une classe sans Android dedans quand c'est
possible, ce qui la rend testable sans appareil :

- `tabs/` : les onglets, leur session, et quelle vue du moteur montre quoi
- `pages/` : la lecture de ce qui est tapé, les suggestions, les questions des pages
- `downloads/` : le moteur télécharge dans le stockage privé, puis le fichier fini passe aux Téléchargements d'Android
- `notifications/`, `media/`, `location/`, `widget/` : les liens avec le téléphone
- `reader/` : le mode lecture, fait à partir de l'arbre d'accessibilité de la page
- `ui/` : les écrans ; `ui/page/` est la zone où la page est dessinée et touchée

## Les fichiers du moteur

`EngineFiles.kt` prépare, dans le stockage privé de l'application :

- les ressources du moteur (polices, thèmes, pages internes), copiées de `assets/engine-resources.zip` à chaque mise à jour ;
- les certificats du système, écrits dans un fichier au format PEM. Ceux ajoutés par l'utilisateur sont laissés de côté,
  comme le font les autres navigateurs, car ils servent le plus souvent à espionner ;
- le profil (cookies, cache, réglages du moteur).

## Ce qui a changé dans le moteur

Les adaptations sont petites et signalées par `AK_OS_ANDROID` en C++, `ANDROID` en CMake et `target_os = "android"` en Rust.
`git log --oneline d4cd3f57a..android -- AK Libraries Services Meta` en donne la liste.
