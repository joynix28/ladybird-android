# Élytre — un navigateur Android avec son propre moteur

Élytre est un navigateur web pour Android qui n'utilise **ni Chromium, ni Gecko, ni WebView**. Les pages sont affichées par
le moteur de [Ladybird](https://ladybird.org), écrit de zéro à partir des standards du Web, porté ici de Linux et macOS
vers Android. L'application autour est écrite en Kotlin, avec Jetpack Compose et Material 3 Expressive.

> [!IMPORTANT]
> Ce projet est **jeune et expérimental**. Certains sites s'affichent mal, et il lui arrive de s'arrêter. Tant que
> [la liste de ce qui reste à sécuriser](Documentation/Android/Security.md) n'est pas vide, mieux vaut garder un autre
> navigateur pour la banque et les mots de passe importants.
>
> C'est un projet indépendant : il n'est ni fait ni approuvé par la Ladybird Browser Initiative.

## L'installer

1. Ouvrir la page [Releases](https://github.com/joynix28/ladybird-android/releases), ou le dernier passage réussi de
   [GitHub Actions](https://github.com/joynix28/ladybird-android/actions/workflows/android.yml).
2. Télécharger l'APK **universel** : il convient aux téléphones (ARM 64 bits) comme aux émulateurs (x86 64 bits).
3. L'ouvrir sur le téléphone, et autoriser l'installation depuis cette source quand Android le demande.

Il faut **Android 13 ou plus récent**.

## Ce qu'il fait

| | |
|---|---|
| **Navigation** | Onglets et onglets privés, favoris, historique, recherche dans la page, zoom, version pour ordinateur |
| **Lecture** | Mode lecture, taille du texte, thème sombre, lecteurs d'écran |
| **Fichiers** | Téléchargements avec pause et reprise, envoi de fichiers et de photos vers les sites |
| **Téléphone** | Widgets, notifications des sites, partage, raccourcis, navigateur par défaut |
| **Vie privée** | Traqueurs bloqués, HTTPS d'abord, DNS chiffré au choix, aucune donnée envoyée au projet |

L'état exact de chaque point est tenu à jour dans [Status.md](Documentation/Android/Status.md).

## Comment il est fait

```
UI/Android/app/      l'application Kotlin : écrans, onglets, téléchargements, widgets
UI/Android/native/   le pont en C++ entre l'application et le moteur
Meta/Android/        la construction du moteur pour Android, et les tests sur appareil
Libraries/ Services/ le moteur de Ladybird, avec les adaptations à Android
```

Chaque page est affichée par un processus à part, et le réseau, les images et le dessin ont chacun le leur.
[Architecture.md](Documentation/Android/Architecture.md) explique qui parle à qui.

## Le construire

Tout est construit par GitHub Actions, sans rien installer : chaque envoi sur la branche `android` produit un APK, le
vérifie, puis s'en sert dans un émulateur. [Building.md](Documentation/Android/Building.md) explique aussi comment le faire
sur son propre ordinateur, et [Releasing.md](Documentation/Android/Releasing.md) comment publier une version signée.

## Reprendre le projet

Pour une personne comme pour une IA, tout commence par [AGENTS.md](AGENTS.md) : ce qui est fait, ce qui reste, les pièges
déjà rencontrés et la façon de travailler.

## Licence et remerciements

Le code est sous [licence BSD à deux clauses](LICENSE), comme celui de Ladybird. Merci aux contributeurs de
[Ladybird](https://github.com/LadybirdBrowser/ladybird), ainsi qu'à ceux des premiers portages vers Android, dont plusieurs
idées et correctifs sont repris ici : voir [NOTICE](NOTICE).

La présentation du moteur lui-même, en anglais, est sur la page du
[projet Ladybird](https://github.com/LadybirdBrowser/ladybird#readme).
