# Sécurité

Un navigateur exécute du code écrit par des inconnus. Ce document dit ce qui protège la personne qui s'en sert, et surtout
**ce qui ne la protège pas encore**. Il est à mettre à jour dans le même envoi que le code qui le rend faux.

## Ce qui est en place

| Protection | Où |
|---|---|
| Chaque site est affiché par un processus à part ; le réseau, les images et le dessin ont les leurs | moteur, `Services/Hub` |
| Les certificats du système sont vérifiés, ceux ajoutés par l'utilisateur sont ignorés | `EngineFiles.kt` |
| HTTPS est essayé d'abord, et une connexion non sécurisée est signalée devant l'adresse | `AddressInput.kt`, `BrowserScreen.kt` |
| L'adresse affichée est celle du site seul, en ASCII, pour qu'aucune lettre ne passe pour une autre | `PageAddress.kt` |
| Les autres applications ne peuvent ouvrir que des adresses `http` et `https` ; `javascript:`, `file:` et `content:` sont refusés | `MainActivity.kt`, `AddressInput.kt` |
| Chaque autorisation nomme le site qui la demande, et peut être donnée une seule fois | `QuestionDialogs.kt` |
| Ce qui vient du moteur est lu avec méfiance : un message absurde est ignoré | `EngineEvent.kt`, `Json.kt` |
| Les noms des fichiers téléchargés sont nettoyés (chemins, caractères invisibles ou qui inversent le texte) | `DownloadStore.kt` |
| Les onglets privés ne sont jamais écrits dans la session, et sont masqués des captures d'écran | `SessionStore.kt`, `MainActivity.kt` |
| Aucune sauvegarde des données du navigateur par Android, aucun trafic en clair de l'application elle-même | `res/xml/` |
| Aucune bibliothèque de publicité, de statistiques ou de rapport d'erreurs | `gradle/libs.versions.toml` |
| Les bibliothèques et les actions sont à des versions fixes | `libs.versions.toml`, `.github/workflows/` |

## Ce qui manque

1. **Le bac à sable des processus n'est pas actif** (`--disable-sandbox` dans `Browser.kt`). Les processus sont séparés, mais
   tous ont les droits de l'application : un site qui exploiterait une faille du moteur pourrait lire les données des autres.
   Le moteur sait s'enfermer lui-même (`Libraries/LibSandbox`) ; il reste à l'adapter à ce qu'Android interdit déjà.
   **Tant que ce point est ouvert, pas de banque ni de mot de passe important dans ce navigateur.**
2. Les pages ne sont pas affichées dans des processus isolés au sens d'Android (`android:isolatedProcess`), qui les
   priverait de tout accès aux fichiers de l'application même sans bac à sable.
3. Le moteur est jeune et n'a pas été audité. Ladybird est lui-même en version alpha.
4. Les sites dangereux viennent de listes publiques (`FilterLists.kt`), mises à jour chaque jour : un site tout neuf n'y est pas.
5. Le blocage des sites dangereux et les essais de pages piégées n'ont pas encore tourné sur un téléphone.

## Signaler une faille

En privé, par l'onglet *Security → Report a vulnerability* du dépôt. Une faille du moteur qui existe aussi dans Ladybird est
à signaler au projet d'origine, selon son fichier [SECURITY.md](../../SECURITY.md).
