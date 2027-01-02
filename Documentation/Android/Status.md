# Où en est le projet

À lire juste après [AGENTS.md](../../AGENTS.md). Ce fichier change dans le même envoi que le code, pour qu’une autre personne ou une
autre IA puisse reprendre à tout moment. Ce qui vient ensuite est dans la [feuille de route](Roadmap.md).

**Dernière mise à jour : 2 janvier 2027, 18 h 40 (heure de Paris).**

## En ce moment

La **bêta 15** est écrite. Il reste à la construire, à lire les essais du téléphone virtuel, à corriger ce qu’ils montrent, puis à
l’envoyer au propriétaire. Aucune bêta 15 n’a encore tourné sur un vrai téléphone.

Reprendre ici :

1. Regarder le dernier passage du workflow **Android** sur la branche `android`.
2. Lire `device-test-36`, images comprises. Les étapes de `device-test.py` qui échouent sur un bouton introuvable datent de l’ancienne
   interface : mettre à jour leur repère, et non l’interface.
3. Corriger, envoyer, recommencer jusqu’à ce que les images soient bonnes.
4. Envoyer l’APK `arm64-v8a` au propriétaire avec ce qui marche et ce qui manque, puis le lien de publication
   ([Releasing.md](Releasing.md#publier)).

### Ce qu’il y a de neuf dans la bêta 15

| Sujet | État |
|---|---|
| Interface refaite (accueil, bienvenue, onglets, menus, réglages), boutons en icône, texte ou les deux | vue en images, et en partie dans le téléphone virtuel |
| Mots de passe et clés d’accès : enregistrer, remplir, générer, importer, exporter, fuites | écrans vus en images, essais unitaires ; remplissage à voir sur de vrais sites |
| Transfert par fichier chiffré | essais unitaires |
| HTTPS uniquement, effacement à la fermeture, sites à garder, durée de l’historique | essais unitaires du moteur et de l’application |
| Alerte sur les sites trompeurs et les téléchargements dangereux | essais unitaires ; pas encore vue avec les vraies listes |
| PDF dessinés par Android dans un processus isolé, à la place de pdf.js | écrit, jamais lancé |
| Catalogue d’extensions de Firefox, en bêta, désactivé au départ | essais unitaires |
| Rappel « Ghostery attend un accord » sur l’accueil | écrit. À vérifier : les bandeaux de cookies partent après l’accord |
| Widevine, PlayReady, ClearKey | ClearKey et Widevine vus dans le téléphone virtuel. PlayReady dépend du téléphone |
| Aides à la lecture : liens soulignés, texte espacé, police du téléphone, pages immobiles | essais unitaires du moteur |

### Ce qu’on sait ne pas marcher

- **WebGL** : refusé par le téléphone virtuel. Le propriétaire l’a vu en panne sur son Xiaomi 15 (bêta 12). Rien n’a été confirmé
  depuis.
- **Dessin par la puce graphique** : rien ne s’affichait sur le Xiaomi 15 (bêta 14). Le processeur dessine donc les pages. *Réglages → En
  essai* propose la puce, et revient en arrière si l’image n’arrive pas.
- `MediaRecorder` et WebGPU n’existent pas dans le moteur. La traduction non plus.
- La révocation des certificats n’est pas vérifiée, et quatre programmes n’ont pas de bac à sable : voir
  [Security.md](Security.md#ce-qui-manque).

### Ce que le propriétaire a dit des bêtas

| Son retour | Où ça en est |
|---|---|
| Interface banale, lourde, « écrite par une IA » (bêtas 11 à 13) | refaite pour la bêta 15, son avis est attendu |
| Aucun DRM ne marche | bêta 15 : Widevine par le système d’Android. Essai : <https://kinescope.com/tools/drm-test> |
| WebGL ne marche pas | voir plus haut |
| Pages grises (bêta 14) | corrigé dans la 14.1 par le dessin au processeur |
| Bandeaux de cookies malgré les extensions | Ghostery attend son accord : le rappel de la bêta 15 y mène |
| Réglages perdus à la mise à jour | `SettingsOfOldVersionsTest` relit ceux des bêtas 13 à 15 |
| Défilement saccadé | zone de la page de hauteur fixe ; la suite dépend de la puce graphique |
| Widgets qui chargent sans fin | récrits, pas encore confirmés, et à embellir |
| Menu envahissant sur un mot, un seul mot copiable | deux poignées et la petite barre du système |

## Comment savoir si tout marche

1. Onglet **Actions** du dépôt, workflow **Android** : il construit le moteur, l’APK, puis s’en sert dans un téléphone virtuel.
2. L’artefact `device-test-36` contient une image par étape, le journal du téléphone et un résultat par page d’essai. Les pages d’essai
   sont dans `UI/Android/device-test/pages`.
3. L’artefact `apk` est celui à donner au propriétaire.

Les messages du moteur sont dans le journal sous l’étiquette `Serenity`, ce que ses programmes écrivent sous `Engine`.

## Journal

| Quand | Quoi |
|---|---|
| 1er janvier | Port du moteur, pont, application, premiers APK. Bêtas 11 et 12 |
| 1er janvier, 19 h 46 | Derniers fichiers venus de WebKit réécrits, `fdlibm` retiré |
| 2 janvier, 0 h 17 | Liste de 1009 fonctions de navigateur |
| 2 janvier, 11 h 35 | Bêta 14 : pages grises sur le Xiaomi 15. Bêta 14.1 : dessin au processeur |
| 2 janvier, 15 h 47 | Bêta 15 en cours : interface, mots de passe, transfert, règles par site, sites dangereux |
| 2 janvier, 15 h 50 | Le propriétaire garde une seule branche, `android` |
| 2 janvier, 18 h 40 | pdf.js et l’interface pour ordinateur retirés. Contrôle automatique des origines. Documentation refaite |
