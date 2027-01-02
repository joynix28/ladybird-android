# Où en est le projet

À lire juste après [AGENTS.md](../../AGENTS.md). Ce fichier change dans le même envoi que le code, pour qu’une autre personne ou une
autre IA puisse reprendre à tout moment. Ce qui vient ensuite est dans la [feuille de route](Roadmap.md).

**Dernière mise à jour : 2 janvier 2027, 18 h 55 (heure de Paris).**

## En ce moment

La **bêta 15** est chez le propriétaire depuis 18 h 34 (construite à partir de `38b6ec487`). La **bêta 16** se construit.

Ce qu’il a dit de la bêta 15 sur son Xiaomi 15, et où ça en est :

| Son retour | Où ça en est |
|---|---|
| Pages très lentes à charger et à faire défiler | avec *Réglages → En essai → Défilement plus fluide*, la puce graphique dessine enfin sur son téléphone, mais la lenteur reste. Le workflow **Android measure** cherche où passe le temps |
| Aucune extension ne marche, uBlock Origin Lite ne s’ouvre pas | reproduit : la page d’accueil de Ghostery reste blanche dans le téléphone virtuel aussi. Cause cherchée avec le même workflow |
| Vague dans la barre d’adresse et la barre des onglets, espace en trop | retirés dans la bêta 16. L’eau reste sur l’accueil, la bienvenue et le verrou |
| Un test le dit « Chrome » | la bêta 16 se présente comme Lagon, compatible Firefox, sans le nom de Chrome |

Reprendre ici :

1. Lire le dernier passage d’**Android measure** (artefact `measure`) : `busy-*.txt` dit quel programme occupe le processeur, `profile-*.txt`
   dans quelles fonctions, `popup-*.png` et `logcat.txt` ce que font les extensions.
2. Corriger la lenteur et les extensions. C’est la priorité, avant toute nouveauté.
3. Quand l’APK de la bêta 16 est construit, l’envoyer **tout de suite** au propriétaire, qui l’essaie pendant que les essais automatiques
   tournent. C’est lui qui l’a demandé.
4. Mettre à jour `device-test.py`, dont les repères datent de l’ancienne interface.

### Ce qu’il y a de neuf

| Sujet | Version | État |
|---|---|---|
| Interface refaite (accueil, bienvenue, onglets, menus, réglages), boutons en icône, texte ou les deux | 15 | chez le propriétaire |
| Mots de passe et clés d’accès : enregistrer, remplir, générer, importer, exporter, fuites | 15 | essais unitaires ; remplissage à voir sur de vrais sites |
| Transfert par fichier chiffré | 15 | essais unitaires |
| Widevine, PlayReady, ClearKey | 15 | ClearKey et Widevine vus dans le téléphone virtuel |
| Catalogue d’extensions de Firefox, en bêta, désactivé au départ | 15 | essais unitaires |
| Transfert par une suite de QR codes, historique compris | 16 | essais unitaires ; jamais filmé d’un vrai téléphone |
| HTTPS uniquement, effacement à la fermeture, sites à garder, durée de l’historique | 16 | essais unitaires du moteur et de l’application |
| Alerte sur les sites trompeurs et les téléchargements dangereux | 16 | essais unitaires ; pas encore vue avec les vraies listes |
| PDF dessinés par Android dans un processus isolé, à la place de pdf.js | 16 | écrit, jamais lancé |
| Aides à la lecture : liens soulignés, texte espacé, police du téléphone, pages immobiles | 16 | essais unitaires du moteur |

### Ce qu’on sait ne pas marcher

- **WebGL** : refusé par le téléphone virtuel. Le propriétaire l’a vu en panne sur son Xiaomi 15 (bêta 12). Rien n’a été confirmé
  depuis.
- **Dessin par la puce graphique** : rien ne s’affichait sur le Xiaomi 15 avec la bêta 14, et ça marche avec la 15. Le processeur dessine
  encore par défaut. *Réglages → En essai* propose la puce, et revient en arrière si l’image n’arrive pas.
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
| 2 janvier, 18 h 31 | pdf.js et l’interface pour ordinateur retirés. Contrôle automatique des origines. Documentation refaite |
| 2 janvier, 18 h 34 | Bêta 15 envoyée au propriétaire |
