# Comment tout se tient

L’application et le moteur sont deux mondes qui se parlent par messages. [App.md](App.md) décrit la première, [Engine.md](Engine.md) le
second ; cette page décrit ce qu’il y a entre les deux.

```
┌──────────────────────── programme de l’application ─────────────────────────┐
│  Kotlin (fil principal)                                                      │
│    MainActivity → BrowserWindow → écrans Compose                             │
│    Browser : onglets, téléchargements, réglages, base de données             │
│        │ ordres (JSON)                       ▲ événements (JSON)             │
│        ▼                                     │                               │
│  libandroidui.so (fil « Engine »)                                            │
│    Engine → HubConnection → Tab, PageSurface                                 │
└────────┬─────────────────────────────────────▲──────────────────────────────┘
         │ messages (IPC)                      │ images des pages
┌────────▼─────────────────────────────────────┴──────────────────────────────┐
│  ladybird-hub, qui lance et relie les autres                                 │
│    ladybird-render ×N   ladybird-net    ladybird-image   ladybird-media      │
│    ladybird-gpu         ladybird-video  ladybird-audio   ladybird-camera …   │
└─────────────────────────────────────────────────────────────────────────────┘
```

## Du doigt à l’image

1. Le doigt touche `ui/page/Page.kt`. `PageGestures` reconnaît le geste et l’envoie au moteur.
2. La page peut le refuser ou le garder pour elle : tant qu’elle n’a pas répondu, le geste n’appartient à personne.
3. `ladybird-gpu` fait défiler l’image sans attendre la page, ce qui garde le mouvement régulier même sur un site lourd.
4. L’image arrive dans `PageSurface`, qui la donne à Android : par la mémoire quand le processeur dessine, directement
   (`AHardwareBuffer`) quand la puce graphique dessine.

## Le pont

`UI/Android/native` traduit, et décide le moins possible.

| Fichier | Rôle |
|---|---|
| `Engine.cpp` | Démarre le Hub, exécute les ordres de l’application |
| `HubConnection.cpp` | Reçoit ce que dit le Hub, en fait des événements ou des questions |
| `Tab.cpp` | État d’une page, touches, défilement |
| `PageSurface.cpp`, `FramePainter.cpp` | Images des pages |
| `EngineEntryPoints.cpp` | Fonctions appelées par `NativeEngine.kt` |
| `JavaApplication.cpp` | Appels vers Kotlin |

Les ordres sont dans `EngineCommands.kt`, les événements dans `EngineEvent.kt`. Une **question** est un événement qui attend une réponse,
comme une demande d’autorisation : elle porte un numéro, que la réponse reprend.

Ce qui vient du moteur a traversé un programme qui lit des pages : l’application ne lui fait pas confiance. Un événement incomplet ou
absurde est ignoré, ce que vérifie `EngineEventRobustnessTest`.

## Les fichiers du moteur

`EngineFiles.kt` prépare, dans le stockage privé de l’application :

- les ressources (polices, page des licences), copiées de `assets/engine-resources.zip` à chaque mise à jour ;
- les certificats d’Android, écrits dans un fichier. Ceux ajoutés à la main dans le téléphone sont laissés de côté, car ils servent le
  plus souvent à espionner ;
- le profil : cookies, cache, données des sites, extensions.

## Ce qui arrive au démarrage

1. `BrowserApplication` crée `Browser`, qui lit les réglages.
2. `Engine.start` lance `ladybird-hub` avec l’écran, la langue, les règles de protection et les polices.
3. Le Hub lance le réseau et le dessin, puis un `ladybird-render` par site ouvert.
4. L’accueil s’affiche sans attendre le moteur : il est dessiné par l’application.

Si un programme s’arrête, le Hub le dit : l’onglet propose de recharger, et le reste continue. Si le Hub lui-même s’arrête, l’application
le relance et rouvre les onglets.
