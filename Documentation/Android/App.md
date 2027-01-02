# L’application

Tout ce qui se voit et se touche, dans `UI/Android`. Elle est écrite en Kotlin avec Jetpack Compose et Material 3 Expressive, et
demande les pages au [moteur](Engine.md). Cette page dit où sont les choses et comment en ajouter.

## Où sont les choses

Dans `app/src/main/kotlin/io/github/joynix28/browser/` :

| Dossier | Contenu |
|---|---|
| `Browser.kt` | Assemble tout : onglets, réglages, moteur, extensions. Le premier fichier à lire |
| `MainActivity.kt` | La fenêtre d’Android, les liens et fichiers reçus d’autres applications |
| `tabs/` | Onglets, groupes, session gardée, mise en veille |
| `pages/` | Adresse tapée, suggestions, questions des pages, QR codes, impression, partage |
| `settings/` | Chaque réglage, sa valeur de départ, sa sauvegarde |
| `engine/` | Démarrage du moteur, ordres envoyés, messages reçus |
| `logins/` | Mots de passe, clés d’accès, import et export, fuites |
| `transfer/` | Fichier chiffré qui emmène tout vers un autre téléphone |
| `danger/` | Listes de sites trompeurs, mises à jour et comparées sur le téléphone |
| `documents/` | PDF, dessinés par Android dans un processus isolé |
| `downloads/` | Téléchargements, leur avis et leur notification |
| `extensions/` | Ghostery, uBlock Origin Lite, catalogue de Mozilla |
| `drm/` | Contenus protégés, par le système d’Android |
| `privacy/` | Verrou des onglets privés |
| `reader/` | Mode lecture, lecture à voix haute |
| `updates/` | Mise à jour depuis l’application |
| `widget/`, `notifications/`, `media/`, `location/`, `home/` | Liens avec le téléphone |
| `data/` | Base de données : historique, favoris, mots de passe chiffrés |
| `ui/` | Les écrans. `ui/page/` est la zone de la page, `ui/water/` l’eau, `ui/theme/` couleurs et lettres |

Les textes sont dans `res/values/strings.xml` (anglais) et `res/values-fr/strings.xml` (français).

## L’allure de Lagon

- **L’eau** (`res/raw/water.agsl`) n’apparaît que sur l’accueil, les onglets, le verrou et la bienvenue. Les menus et les réglages sont
  du texte sur un fond uni.
- Une action principale par écran. Ni pastilles pastel, ni cartes empilées, ni phrase qui vante ce que fait un bouton.
- Titres en Bricolage Grotesque, texte en Atkinson Hyperlegible Next, dessinée pour les personnes malvoyantes.
- Les animations s’arrêtent quand le téléphone les désactive, et l’eau avec elles.
- Chaque bouton a un texte pour TalkBack et 48 dp de côté au moins.

`ui/Components.kt` et `ui/Lists.kt` contiennent les lignes, boutons, champs et titres. S’en servir évite qu’un écran ait l’air venu
d’ailleurs.

## Les textes

- Français **sans s’adresser à la personne** : ni « vous », ni « votre ». « Ce fichier n’a pas pu être ouvert », et non « Vous ne pouvez
  pas ouvrir ce fichier ». `StringsTest` le vérifie.
- Apostrophes typographiques (’), espace avant `? ! ; :`.
- Court et précis : ce qui s’est passé, et quoi faire. Les règles viennent de [stop-slop](https://github.com/hardikpandya/stop-slop).

## Ajouter…

### Un réglage

1. Un champ dans `BrowserSettings`, avec sa valeur de départ.
2. Une clé dans `SettingsRepository`, lue et écrite. **Ne jamais renommer une clé** : les réglages des personnes seraient perdus.
3. Une ligne dans l’écran de `ui/SettingsScreen.kt` (`SwitchRow`, `ChoiceRow`…).
4. S’il concerne le moteur, `toEngineSettings()`.

`SettingsOfOldVersionsTest` relit les réglages enregistrés par les anciennes versions : voir
[Releasing.md](Releasing.md#les-réglages-survivent).

### Un écran

Un objet dans `ui/Screen.kt`, une entrée dans `ui/BrowserWindow.kt`, et la fonction `@Composable`. `actions.open(Screen.…)` l’ouvre.

### Un moteur de recherche

Une ligne dans `settings/SearchEngine.kt` : nom, adresse avec `%s`, pays, particularités. Son logo est lu sur son propre site.

### Une langue

Copier `res/values/strings.xml` dans `res/values-<code>/`, puis traduire. Android ajoute la langue tout seul au choix de *Réglages →
Langues*. Les textes manquants s’affichent en anglais.

### Une icône

Une image vectorielle `ic_<nom>.xml` de 24 dp dans `res/drawable`, prise dans
[Material Symbols](https://fonts.google.com/icons) (style *Rounded*, graisse 500).

### Une règle pour les sites

Voir [Engine.md](Engine.md#les-règles-par-site), puis `settings/Protection.kt`.

## Ce qui est gardé, et où

| Quoi | Où | Sauvegarde d’Android |
|---|---|---|
| Réglages | `datastore/` | oui, chiffrée |
| Historique, favoris, onglets | `browser.db` | oui, chiffrée |
| Mots de passe, clés d’accès | `browser.db`, scellés par une clé du coffre du téléphone | oui, mais illisibles ailleurs : utiliser le transfert |
| Cookies, cache, données des sites | profil du moteur | jamais |
| Code des onglets privés | empreinte scellée par le coffre du téléphone | illisible ailleurs |

## Essayer

```bash
cd UI/Android
./gradlew :app:compileDebugKotlin :app:lintDebug :app:testDebugUnitTest
```

Les avertissements de Kotlin et de lint arrêtent la construction. Pour un vrai parcours, `device-test/device-test.py` installe l’APK,
s’en sert et garde une image de chaque étape : voir [Building.md](Building.md#vérifier-sur-un-téléphone-ou-un-émulateur).
