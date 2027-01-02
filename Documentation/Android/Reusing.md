# Réutiliser Lagon

Le code est libre : il peut être copié, modifié, publié et vendu. En échange, la [licence BSD à deux clauses](../../LICENSE) demande
une chose : **garder les mentions d’auteur et le texte de la licence**, dans le code comme dans l’application publiée.

## La phrase à garder

Dans un écran « À propos », une page de licences ou la documentation :

> Contient du code de Lagon, Copyright (c) 2027-présent, joynix28, https://github.com/joynix28/ladybird-android, et du moteur de
> Ladybird, Copyright (c) 2018-présent, les développeurs de Ladybird. Licence BSD à deux clauses.

Le texte complet de [LICENSE](../../LICENSE) l’accompagne, avec ce que demandent les autres morceaux : [NOTICE](../../NOTICE) et
[Origins.md](Origins.md) en donnent la liste.

## Un nom à soi

Lagon, la raie et l’icône d’eau désignent ce projet. Une version modifiée porte un autre nom et une autre icône, pour que personne ne
la prenne pour celle-ci. À changer :

| Quoi | Où |
|---|---|
| Nom affiché | `app_name` dans `UI/Android/app/src/main/res/values/strings.xml` et `values-fr/` |
| Identifiant de l’application | `applicationId` dans `UI/Android/app/build.gradle.kts` |
| Icône | `res/drawable/ic_launcher_*`, `res/mipmap-anydpi/` |
| Nom donné aux sites | `BROWSER_NAME` dans `Libraries/LibWebCommon/Loader/UserAgent.h` |
| Adresse des mises à jour | `Updater.PROJECT` dans `updates/Updater.kt` |
| Clé de signature | la sienne, voir [Releasing.md](Releasing.md#la-clé-de-signature) |

## Partir de Lagon

1. Faire un *fork* de la branche `android`, la seule.
2. Changer le nom et les adresses ci-dessus.
3. Créer une clé et le secret `ANDROID_SIGNING_KEY`.
4. Envoyer un changement : GitHub Actions construit l’APK, rien à installer.

Citer le projet dans un article ou un mémoire : bouton *Cite this repository* de la page GitHub, tiré de
[CITATION.cff](../../CITATION.cff).
