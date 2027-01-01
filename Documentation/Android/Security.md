# Sécurité

Un navigateur exécute du code écrit par des inconnus. Ce document dit ce qui protège la personne qui s'en sert, et surtout
**ce qui ne la protège pas encore**. Il est à mettre à jour dans le même envoi que le code qui le rend faux.

## Ce qui est en place

| Protection | Où |
|---|---|
| Chaque site est affiché par un processus à part ; le réseau, les images et le dessin ont les leurs | moteur, `Services/Hub` |
| Ces processus sont dans un bac à sable : ils ne voient pas les fichiers du navigateur et n'ont droit qu'à peu d'appels au système | `Libraries/LibSandbox` |
| Un programme à part, lui aussi limité à peu d'appels, ouvre pour eux les seuls fichiers de leur liste. Chacun donne la sienne avant de s'enfermer, et ne peut plus la changer ensuite | `Libraries/LibSandbox/FileBroker.cpp` |
| Les pubs, les traqueurs et les sites connus pour être dangereux sont bloqués par le moteur | `settings/FilterLists.kt`, moteur |
| Le centre de protection coupe au choix le JavaScript, les pages non chiffrées, WebRTC, WebSocket, ce qui vient d'autres sites et les cookies, pour tous les sites ou pour un seul | `settings/Protection.kt`, `settings/FilterLists.kt` |
| Les cookies des autres sites sont gardés à part pour chaque site visité, ou refusés | `Libraries/LibWebView/CookieJar.cpp` |
| Les listes ajoutées par l'utilisateur ne peuvent venir que d'une adresse `https`, et le nom d'un site ne peut pas écrire une règle | `settings/Protection.kt`, `ProtectionTest` |
| Le certificat du site est consultable, avec sa chaîne, ses dates et ses empreintes. Il est relu par une connexion à part, vérifiée par Android | `pages/SiteCertificate.kt` |
| Les mises à jour viennent des versions publiées sur GitHub ; leur empreinte, leur numéro et leur signature sont vérifiés avant qu'Android ne les vérifie à son tour | `updates/Updater.kt` |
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

1. Le processus du son, celui de la caméra et le processus central (`ladybird-hub`) ne sont pas dans un bac à sable. Ceux des
   pages, du réseau, des images et du dessin le sont, avec les limites décrites dans `Libraries/LibSandbox/Seccomp.cpp`.
2. Les pages ne sont pas affichées dans des processus isolés au sens d'Android (`android:isolatedProcess`), qui les
   priverait de tout accès aux fichiers de l'application même sans bac à sable.
3. Le moteur est jeune et n'a pas été audité. Ladybird est lui-même en version alpha.
4. Les sites dangereux viennent de listes publiques (`FilterLists.kt`), mises à jour chaque jour : un site tout neuf n'y est pas.
5. Un certificat révoqué par son autorité est encore accepté (essai `revoked` de badssl.com). Les dix autres mauvais certificats
   essayés sont refusés.

**Tant que le moteur est aussi jeune, mieux vaut ne pas s'en servir pour la banque.**

## Ce qui est essayé à chaque construction

Dans un téléphone virtuel, `UI/Android/device-test` ouvre des pages piégées (`attacks.html` : vol de cookies, cadres, scripts
refusés par la page, types de fichiers trompeurs, adresses du système, autorisations…), une page pleine de publicités et de
traqueurs connus, et les mauvais certificats de badssl.com. Le même essai tourne avec le bac à sable.

## Signaler une faille

En privé, par l'onglet *Security → Report a vulnerability* du dépôt. Une faille du moteur qui existe aussi dans Ladybird est
à signaler au projet d'origine, selon son fichier [SECURITY.md](../../SECURITY.md).
