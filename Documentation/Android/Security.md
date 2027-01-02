# Sécurité : ce qui protège, ce qui manque

Un navigateur exécute du code écrit par des inconnus. Cette page dit ce que Lagon leur oppose, et surtout **ce qu’il ne leur oppose
pas encore**. Un changement qui rend une ligne fausse la corrige dans le même envoi. Pour signaler une faille :
[SECURITY.md](../../SECURITY.md).

**Tant que la section [Ce qui manque](#ce-qui-manque) est aussi longue, Lagon n’est pas fait pour la banque.**

## Ce qui protège

### Les programmes séparés

| Protection | Où |
|---|---|
| Chaque site est affiché par un programme à part. Une page ne partage pas sa mémoire avec un autre site | `Services/WebContent`, `Services/Hub` |
| Les programmes des pages, du réseau, des images, des conteneurs audio et vidéo et des appels sont dans un **bac à sable** : une liste courte d’appels au système, et aucun accès aux fichiers du navigateur | `Libraries/LibSandbox/Seccomp.cpp`, `Services/*/SandboxLinux.cpp` |
| Un programme spécialisé ouvre les fichiers à leur place, dans une liste que chacun donne avant de s’enfermer et ne peut plus changer | `Libraries/LibSandbox/FileBroker.cpp` |
| L’application lit les messages du moteur avec méfiance : un message incomplet ou absurde est ignoré | `engine/EngineEvent.kt`, `EngineEventRobustnessTest` |
| Le code C++ est compilé avec contrôle de la pile, variables mises à zéro, appels à risque vérifiés. Sur ARM 64, les adresses de retour sont signées quand le processeur sait le faire | `Meta/CMake/compile_options.cmake` |

### Les connexions

| Protection | Où |
|---|---|
| HTTPS est essayé d’abord. **HTTPS uniquement** refuse le reste, partout ou dans les onglets privés, avec une liste d’exceptions | `settings/Protection.kt`, `Libraries/LibFetch/Rust/src/site_rules.rs` |
| TLS 1.0 et les chiffrements cassés (RC4, DH 480 bits, chiffrement nul) sont refusés, ce qu’un essai vérifie | `Services/RequestServer`, `device-test.py` |
| L’échange de clés hybride X25519MLKEM768, qui résiste aussi aux futurs ordinateurs quantiques, est proposé en premier. Il sert quand le site l’accepte | `Services/RequestServer/Rust/src/tls.rs` |
| Seules les autorités de certification du système comptent. Celles ajoutées à la main sont ignorées, car elles servent surtout à espionner | `engine/EngineFiles.kt` |
| Le certificat d’un site se consulte, avec sa chaîne, ses dates et ses empreintes | `pages/SiteCertificate.kt` |
| DNS chiffré (DNS over HTTPS) au choix, proxy HTTP ou SOCKS, script de proxy | `settings/DnsProvider.kt`, `settings/ProxySettings.kt` |

### Les sites

| Protection | Où |
|---|---|
| Ghostery et uBlock Origin Lite sont fournis tels que leurs auteurs les publient. Ghostery attend un accord avant de bloquer | `extensions/` |
| Les sites signalés comme trompeurs ou dangereux sont refusés avant d’être chargés, et leurs téléchargements arrêtés. Le téléphone compare lui-même les adresses avec des listes libres : aucune adresse visitée n’en sort | `danger/`, `site_rules.rs` |
| Les cookies des autres sites sont gardés à part pour chaque site visité, ou refusés | `Libraries/LibWebView/CookieJar.cpp` |
| JavaScript, WebRTC, WebSocket et ce qui vient d’autres sites se coupent, pour tous les sites ou un seul | `settings/Protection.kt` |
| Chaque autorisation nomme le site qui la demande, et peut valoir une seule fois | `ui/QuestionDialogs.kt` |
| L’adresse affichée est celle du site seul, en ASCII, pour qu’une lettre ne passe pas pour une autre | `pages/PageAddress.kt` |
| Une extension n’est installée que si Mozilla l’a signée, et après accord | `extensions/Extensions.kt` |
| Un PDF est dessiné par Android dans un processus isolé, sans fichiers ni réseau | `documents/PdfService.kt` |

### Mots de passe et clés d’accès

| Protection | Où |
|---|---|
| Les mots de passe sont chiffrés (AES-256) avec une clé que la puce sécurisée du téléphone garde | `logins/LoginCipher.kt` |
| Les voir demande l’empreinte, le visage ou le code du téléphone. Aucune capture d’écran n’est possible à ce moment | `logins/PasswordGate.kt`, `ui/PasswordsScreen.kt` |
| Un mot de passe n’est rempli que sur le site pour lequel il a été enregistré, selon l’origine donnée par le moteur et non par la page | `logins/Logins.kt`, `logins/LoginSite.kt` |
| Une clé d’accès ne signe qu’après une vérification par le téléphone, une fois par connexion | `logins/PasskeySecret.kt` |
| La recherche de mots de passe divulgués envoie cinq caractères d’une empreinte, jamais le mot de passe | `logins/LeakedPasswords.kt` |
| Le fichier de transfert est chiffré (AES-256-GCM). Son code de 80 bits s’affiche à l’écran et ne part pas avec lui | `transfer/SealedFile.kt`, `transfer/TransferCode.kt` |

### Onglets privés, données, mises à jour

| Protection | Où |
|---|---|
| Un onglet privé n’est jamais écrit dans la session. Sa fermeture efface ses cookies et son cache | `tabs/SessionStore.kt`, `Services/Hub` |
| Code ou empreinte pour revoir les onglets privés. Le code n’est pas enregistré : seul son résultat par une clé de la puce sécurisée l’est | `privacy/PinVault.kt` |
| Les autres applications ne peuvent demander que des adresses `http` et `https` | `MainActivity.kt` |
| Les noms des fichiers téléchargés sont nettoyés : chemins, caractères invisibles ou qui inversent le texte | `downloads/DownloadStore.kt` |
| L’application elle-même n’utilise que des connexions chiffrées, et se présente sans le modèle du téléphone | `res/xml/network_security_config.xml`, `web/SecureReading.kt` |
| Une mise à jour n’est installée que si son empreinte, son numéro et sa signature sont les bons. Android vérifie ensuite la signature à son tour | `updates/Updater.kt` |
| Ni publicité, ni statistiques, ni rapport d’erreurs automatique | `gradle/libs.versions.toml` |

Android peut inclure l’historique, les favoris et les réglages dans sa propre sauvegarde, à condition qu’elle soit chiffrée. Les
cookies n’y sont jamais. Les mots de passe y sont illisibles, car leur clé reste dans le téléphone d’origine : le transfert de Lagon
sert à les emporter.

## Ce qui manque

1. **Quatre programmes n’ont que le bac à sable d’Android**, commun à toute l’application : le dessin (puce graphique et WebGL), le
   décodage des vidéos, le son et la caméra. Le programme central (`Hub`) non plus. Une page qui prendrait le contrôle de l’un d’eux
   atteindrait les fichiers du navigateur. Ils parlent à des services d’Android propres à chaque fabricant, ce qui demande une liste
   d’appels à part.
2. Les pages ne tournent pas dans des processus isolés au sens d’Android (`isolatedProcess`), qui ajouteraient une barrière de plus.
3. **La révocation des certificats n’est pas vérifiée.** Un certificat que son autorité a annulé est accepté jusqu’à sa date de fin.
4. Le moteur est jeune et n’a pas été audité. Il est écrit en C++ et en Rust ; le C++ n’empêche pas les erreurs de mémoire.
5. Les listes de sites dangereux ont un jour de retard sur les pièges les plus récents, et peuvent se tromper.
6. La clé des mots de passe est dans la zone sécurisée du processeur, pas encore dans la puce séparée (StrongBox) des téléphones qui
   en ont une.
7. L’étiquetage de la mémoire des processeurs ARM récents (MTE) n’est pas utilisé.
8. Le groupe d’échange de clés négocié avec un site n’est pas affiché.

La [feuille de route](Roadmap.md) dit dans quel ordre ces points sont traités.

## Ce qui est essayé à chaque construction

Un téléphone virtuel ouvre, avec le bac à sable actif :

- des **pages piégées** (`attacks.html`, 23 essais) : vol de cookies, cadres, scripts refusés par la page, types de fichiers trompeurs,
  adresses du système, autorisations ;
- les **mauvais certificats** de badssl.com : expiré, autre nom, auto-signé, autorité inconnue, chiffrements cassés, TLS 1.0. La
  révocation est essayée aussi, avec un résultat qui varie puisqu’elle n’est pas vérifiée (point 3) ;
- une page pleine de publicités et de traqueurs connus.

Les essais unitaires vérifient entre autres les règles par site, le fichier de transfert (code faux, fichier modifié), les noms de
fichiers, les messages absurdes du moteur et la reprise des réglages de chaque ancienne version.

## Quand une faille sort ailleurs

Une faille de Chromium, de Firefox ou de Safari ne concerne pas forcément Lagon, qui n’a pas leur code. Une faille d’une bibliothèque
commune, si. La marche à suivre :

1. Chercher la bibliothèque dans [Origins.md](Origins.md), avec sa version.
2. Si elle y est, lire l’avis de ses auteurs : la version corrigée, et ce qu’une page peut en faire.
3. Changer la version dans `vcpkg.json` ou `Cargo.toml`, ou ajouter le correctif dans `Meta/CMake/vcpkg/overlay-ports/`.
4. Si la faille tient à une règle du Web (protocole, format, API), chercher l’équivalent dans le moteur et écrire un essai.
5. Publier une version, et l’écrire dans ses notes.

À suivre : <https://www.cve.org>, <https://ffmpeg.org/security.html>, <https://openssl-library.org/news/vulnerabilities/>,
<https://source.android.com/docs/security/bulletin>, et les correctifs de Ladybird.
