# Sécurité

Cette page dit comment signaler une faille de Lagon. Ce qui protège l’application, et ce qui manque encore, est dans
[Documentation/Android/Security.md](Documentation/Android/Security.md).

## Signaler une faille

En privé, sur la page du dépôt : onglet **Security**, puis **Report a vulnerability**. Un ticket public ou un message sur Discord
mettrait en danger les personnes qui utilisent Lagon avant la correction.

Un bon signalement contient :

- la version de Lagon (*Réglages → À propos*), le modèle du téléphone et la version d’Android ;
- ce qu’une personne malveillante peut obtenir ;
- les étapes, et si possible une page ou un fichier qui suffit à reproduire le problème.

Français ou anglais, les deux conviennent.

## Versions corrigées

Seule la dernière version publiée reçoit des corrections, bêta comprise. Lagon propose la mise à jour de lui-même.

## Ce qui se passe ensuite

1. Le problème est reproduit sur la dernière version, puis discuté en privé dans le signalement.
2. La correction est publiée dans une nouvelle version, avec un essai automatique qui empêche le retour du problème.
3. La faille est rendue publique une fois la version disponible, avec le nom de la personne qui l’a trouvée si elle le souhaite.

Lagon est tenu par une seule personne : il n’y a ni délai garanti, ni récompense.

## Ce qui compte comme une faille

- une page qui lit ou écrit en dehors de ce qui lui est permis : fichiers, mots de passe, clés d’accès, onglets ou données d’un autre
  site ;
- une corruption de la mémoire déclenchée par une page, une image, une vidéo, une police ou une extension ;
- une sortie du bac à sable ;
- une adresse affichée qui n’est pas celle de la page, ou un écran du navigateur qu’une page peut imiter ou recouvrir ;
- une connexion présentée comme sûre alors qu’elle ne l’est pas ;
- une mise à jour ou une extension acceptée sans la bonne signature ;
- des traces d’un onglet privé qui restent après sa fermeture ;
- une autre application du téléphone qui obtient des données de Lagon, ou lui fait faire ce que la personne n’a pas demandé.

Un onglet qui s’arrête sans autre effet, un site mal affiché ou une fonction absente sont des
[problèmes ordinaires](CONTRIBUTING.md#signaler-un-problème).

## Failles venues d’ailleurs

Une partie du moteur vient de Ladybird. Une faille présente aussi chez eux est à signaler ici **et** chez eux, selon leur propre
[politique de sécurité](https://github.com/LadybirdBrowser/ladybird/blob/master/SECURITY.md). Une faille d’une bibliothèque (FFmpeg,
Skia, OpenSSL…) est à signaler à ses auteurs ; Lagon reprend ensuite leur correction. Une faille de Ghostery ou d’uBlock Origin Lite
relève de leurs auteurs.

## In English

Report vulnerabilities in private: **Security** tab, then **Report a vulnerability**. Please name the version of Lagon, the phone and
the version of Android, and give the steps or a page that shows the problem. Only the latest release gets fixes. One person maintains
Lagon, so there is no guaranteed response time and no bounty. Flaws that Ladybird has too should go to both projects.
