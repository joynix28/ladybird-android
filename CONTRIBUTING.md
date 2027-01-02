# Participer à Lagon

## Signaler un problème

Ouvrir un [ticket](https://github.com/joynix28/ladybird-android/issues/new/choose), un seul problème à la fois. Le formulaire demande
la version de Lagon, le téléphone, l’adresse de la page et ce qui s’est passé. Une capture d’écran aide souvent plus qu’une longue
description. *Réglages → Journal technique* donne un texte à joindre ; le relire avant, car il peut contenir des adresses visitées.

Une faille de sécurité ne va jamais dans un ticket : voir [SECURITY.md](SECURITY.md).

## Proposer une modification

1. Lire [AGENTS.md](AGENTS.md) : les règles du projet, les pièges connus, les vérifications.
2. Regarder la [feuille de route](Documentation/Android/Roadmap.md), et ouvrir un ticket avant un gros travail.
3. Partir de la branche `android`, la seule du dépôt.
4. Envoyer une *pull request* courte, qui fait une chose et la vérifie par un essai.

GitHub Actions compile l’application, lance les essais et cherche les erreurs. Une modification est acceptée quand tout passe au vert.

## Les règles

- **Rien de Chromium, de Gecko ni de WebKit.** Ni code, ni traduction de leur code, ni ressource. Une idée se reprend, pas son
  écriture. `Meta/Android/check-origins.py` refuse les fichiers qui portent leurs mentions d’auteur.
- Une bibliothèque nouvelle a une licence libre, et entre dans [Origins.md](Documentation/Android/Origins.md).
- Les avertissements sont des erreurs, en Kotlin comme en C++ et en Rust.
- Les textes affichés existent en français et en anglais. En français, ils ne s’adressent pas à la personne : « Onglet fermé » plutôt
  que « Vous avez fermé l’onglet ».
- Un changement qui rend un document faux corrige ce document dans le même envoi.
- Une modification proposée est publiée sous la [licence BSD à deux clauses](LICENSE).

## Avec une IA

Le code écrit avec une IA suit les mêmes règles. La personne qui l’envoie l’a relu, le comprend et l’a essayé.
