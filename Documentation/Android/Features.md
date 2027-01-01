# Tout ce qu'un navigateur sait faire

1009 fonctions, réglages, protocoles et détails d'affichage, relevés dans Chrome, Edge, Firefox et Safari sur mobile, et
l'état de chacun ici. Fichier écrit par `Features/write-features.py` à partir de
[Features/features.txt](Features/features.txt) : c'est ce dernier qu'il faut modifier.

| | État | Nombre |
|---|---|---|
| ✅ | marche, vérifié dans un téléphone virtuel | 74 |
| 🟢 | écrit, à vérifier sur un vrai téléphone | 348 |
| 🔧 | le moteur sait le faire, l'application doit encore le montrer | 21 |
| ⬜ | à faire | 566 |

Ce que les autres navigateurs proposent vient de leurs pages d'aide et de la connaissance qu'en a la personne ou l'IA qui
tient cette liste. Ils changent souvent : une case fausse est à corriger dès qu'elle est repérée.

## Barre et adresse (26 sur 50)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Adresse de la page dans une barre | oui | oui | oui | oui |
| 🟢 | Barre en bas de l'écran | oui | oui | oui | oui |
| 🟢 | Barre en haut de l'écran | oui | oui | oui | oui |
| 🟢 | Barre flottante, détachée du bord |  |  |  | oui |
| ⬜ | Barre qui se cache en défilant vers le bas | oui | oui | oui | oui |
| ⬜ | Barre réduite à une petite pastille en défilant |  |  |  | oui |
| 🟢 | Nom du site seul, sans le reste de l'adresse | oui | oui | oui | oui |
| 🟢 | Adresse entière au choix | en partie | en partie | en partie | en partie |
| 🟢 | Adresse centrée au choix |  |  |  | oui |
| ✅ | Cadenas qui dit si la connexion est chiffrée | oui | oui | oui | oui |
| 🟢 | Signal rouge sur une page non chiffrée | oui | oui | oui | oui |
| 🟢 | Bouton Actualiser dans la barre | oui | oui | oui | oui |
| 🟢 | Bouton Arrêter pendant le chargement | oui | oui | oui | oui |
| 🟢 | Témoin de chargement | oui | oui | oui | oui |
| ⬜ | Avancement réel du chargement | oui | oui | oui | oui |
| 🟢 | Boutons de la barre au choix |  | oui | oui |  |
| 🟢 | Nombre de boutons et ordre au choix |  |  |  | oui |
| 🟢 | Taille des boutons au choix |  |  |  | en partie |
| ✅ | Compteur d'onglets | oui | oui | oui | oui |
| 🟢 | Balayer la barre pour changer d'onglet | oui |  | oui | oui |
| ⬜ | Balayer la barre vers le haut pour voir tous les onglets | oui | oui | oui | oui |
| ⬜ | Appui long sur l'adresse : copier, coller, coller et ouvrir | oui | oui | oui | oui |
| ⬜ | Appui long sur Précédent : pages d'avant | oui | oui | oui | oui |
| ⬜ | Appui long sur le compteur : nouvel onglet, fermer l'onglet | oui | oui | oui |  |
| ⬜ | Bouton Micro pour dicter une recherche | oui | oui | oui | oui |
| ⬜ | Lecture d'un code QR depuis la barre | oui |  | oui |  |
| ✅ | Saisie d'une adresse ou d'une recherche au même endroit | oui | oui | oui | oui |
| 🟢 | Ajout de https:// à une adresse tapée | oui | oui | oui | oui |
| 🟢 | Adresses tapées sans www ni http | oui | oui | oui | oui |
| 🟢 | Accents et noms de domaine internationaux affichés sans piège | oui | oui | oui | oui |
| 🟢 | Suggestions tirées de l'historique | oui | oui | oui | oui |
| 🟢 | Suggestions tirées des favoris | oui | oui | oui | oui |
| 🟢 | Suggestions tirées des onglets ouverts | oui | oui | oui | oui |
| 🟢 | Suggestions du moteur de recherche, coupées au départ | oui | oui | oui | oui |
| 🟢 | Flèche pour reprendre une suggestion dans la barre | oui | oui | oui | oui |
| ⬜ | Retirer une suggestion par appui long | oui | oui | oui | oui |
| ⬜ | Coller l'adresse copiée proposé d'un toucher | oui | oui | oui | oui |
| ⬜ | Calculs et conversions répondus dans la barre | oui |  | oui |  |
| ⬜ | Chercher dans les favoris, l'historique ou les onglets avec un raccourci |  |  | oui |  |
| ⬜ | Changer de moteur de recherche le temps d'une recherche |  |  | oui |  |
| ⬜ | Complétion de l'adresse pendant la frappe | oui | oui | oui | oui |
| ⬜ | Autocorrection coupée pour les adresses | oui | oui | oui | oui |
| ⬜ | Réglages rapides de la page depuis la barre |  |  |  | oui |
| ⬜ | Témoin « micro ou caméra utilisés » dans la barre | oui | oui | oui | oui |
| ⬜ | Témoin « son en cours » dans la barre | oui | oui | oui | oui |
| ⬜ | Pastille du nombre d'éléments bloqués dans la barre |  | oui | oui |  |
| ⬜ | Bouton Mode lecture quand la page s'y prête |  | oui | oui |  |
| ⬜ | Bouton Traduire quand la langue est étrangère | oui | oui | oui | oui |
| ⬜ | Bande d'onglets au-dessus de la page sur grand écran | oui | oui |  |  |
| ⬜ | Barre complète sur deux rangées, adresse puis boutons |  |  |  |  |

## Onglets (23 sur 42)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Plusieurs onglets ouverts | oui | oui | oui | oui |
| ✅ | Nouvel onglet | oui | oui | oui | oui |
| ✅ | Changer d'onglet | oui | oui | oui | oui |
| ✅ | Fermer un onglet | oui | oui | oui | oui |
| 🟢 | Fermer un onglet en le balayant | oui | oui | oui | oui |
| 🟢 | Rouvrir le dernier onglet fermé | oui | oui | oui | oui |
| ⬜ | Liste des onglets fermés récemment | oui | oui | oui | oui |
| 🟢 | Fermer tous les onglets | oui | oui | oui | oui |
| ⬜ | Annuler une fermeture juste après | oui | oui | oui | oui |
| ⬜ | Fermer les autres onglets |  | oui | oui | oui |
| 🟢 | Vue en grille avec image de chaque page | oui | oui | oui | oui |
| 🟢 | Vue en liste |  | oui | oui |  |
| 🟢 | Vue en grandes cartes côte à côte |  |  |  |  |
| 🟢 | Nombre de colonnes au choix |  |  |  |  |
| 🟢 | Images des pages à montrer ou non |  |  | oui |  |
| 🟢 | Onglets du plus récent au plus ancien, au choix |  |  |  |  |
| 🟢 | Place du bouton Nouvel onglet au choix |  |  |  |  |
| 🟢 | Barre des onglets en haut ou en bas |  |  |  |  |
| ⬜ | Déplacer un onglet en le tirant | oui | oui | oui | oui |
| ⬜ | Sélectionner plusieurs onglets à la fois | oui | oui | oui | oui |
| ⬜ | Partager plusieurs onglets à la fois | oui | oui | oui | oui |
| ⬜ | Ajouter plusieurs onglets aux favoris | oui | oui | oui | oui |
| ⬜ | Rechercher parmi les onglets | oui | oui | oui | oui |
| ⬜ | Épingler un onglet | oui |  | en partie | oui |
| ⬜ | Dupliquer un onglet | oui | oui | oui | oui |
| ⬜ | Couper le son d'un onglet depuis la liste | en partie | en partie | en partie | en partie |
| ⬜ | Témoin du son sur la carte de l'onglet | oui | oui | oui |  |
| 🟢 | Onglets retrouvés après la fermeture du navigateur | oui | oui | oui | oui |
| 🟢 | Choix de ne pas retrouver les onglets |  |  | oui |  |
| ⬜ | Onglets inutilisés rangés à part après un délai | oui |  | oui | oui |
| ⬜ | Fermeture automatique après un jour, une semaine ou un mois |  |  | oui | oui |
| ✅ | Ouvrir un lien dans un nouvel onglet | oui | oui | oui | oui |
| 🟢 | Ouvrir un lien en arrière-plan | oui | oui | oui | oui |
| 🟢 | Revenir à l'onglet d'origine en fermant | oui | oui | oui | oui |
| 🟢 | Onglet propre à chaque lien venu d'une autre application | oui | oui | oui | oui |
| ⬜ | Aperçu d'un lien sans quitter la page | oui | oui | oui | oui |
| ⬜ | Deux pages côte à côte dans un même écran | oui | oui |  |  |
| 🟢 | Mémoire libérée pour les onglets qui attendent | oui | oui | oui | oui |
| 🟢 | Glisser l'onglet suivant comme une carte |  |  |  |  |
| ⬜ | Image de l'onglet qui devient la page en s'agrandissant |  |  |  | oui |
| ⬜ | Fermer un onglet ouvert par erreur avec Retour | oui | oui | oui | oui |
| ⬜ | Nombre d'onglets illimité sans ralentir | oui | oui | oui | oui |

## Groupes d'onglets (0 sur 14)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Créer un groupe d'onglets | oui | oui | oui | oui |
| ⬜ | Nom d'un groupe | oui | oui | oui | oui |
| ⬜ | Couleur d'un groupe | oui | oui | oui | en partie |
| ⬜ | Emoji ou icône d'un groupe |  |  |  |  |
| ⬜ | Ajouter un onglet à un groupe en le tirant | oui | oui | oui | oui |
| ⬜ | Ouvrir un lien dans le groupe de la page | oui | oui | oui | oui |
| ⬜ | Dissoudre un groupe | oui | oui | oui | oui |
| ⬜ | Fermer un groupe entier | oui | oui | oui | oui |
| ⬜ | Retrouver un groupe fermé | oui | oui | oui | oui |
| ⬜ | Garder un groupe pour plus tard | oui |  | oui | oui |
| ⬜ | Groupes proposés par site | oui |  | oui |  |
| ⬜ | Partager un groupe avec quelqu'un |  |  |  | oui |
| ⬜ | Passer d'un onglet du groupe à l'autre d'un toucher | oui | oui | oui | oui |
| ⬜ | Déplacer un groupe | oui | oui | oui | oui |

## Navigation privée (11 sur 18)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Onglets privés séparés des autres | oui | oui | oui | oui |
| 🟢 | Historique jamais gardé en privé | oui | oui | oui | oui |
| 🟢 | Cookies effacés à la fermeture du dernier onglet privé | oui | oui | oui | oui |
| 🟢 | Couleurs différentes en privé | oui | oui | oui | oui |
| 🟢 | Notification pour tout fermer d'un toucher |  |  | oui |  |
| 🟢 | Aperçu masqué dans la liste des applications | oui | oui | oui | oui |
| 🟢 | Captures d'écran empêchées en privé | oui |  | oui |  |
| ⬜ | Verrouillage par empreinte ou visage | oui |  | oui | oui |
| ⬜ | Moteur de recherche propre à la navigation privée |  |  | oui | oui |
| ⬜ | Toujours ouvrir les liens en privé |  |  | oui |  |
| 🟢 | Ouvrir un lien dans un onglet privé | oui | oui | oui | oui |
| 🟢 | Raccourci Onglet privé sur l'icône de l'application | oui | oui | oui | oui |
| ⬜ | Widget Onglet privé | oui | oui | oui | oui |
| 🟢 | Explication de ce que le mode privé cache et ne cache pas | oui | oui | oui | oui |
| 🟢 | Téléchargements privés absents de la liste | oui | oui | oui | oui |
| ⬜ | Traqueurs connus bloqués plus fort en privé |  |  |  | oui |
| ⬜ | Clavier sans apprentissage en privé |  |  | en partie |  |
| ⬜ | Extensions autorisées ou non en privé | oui | oui | oui | oui |

## Page d'accueil et nouvel onglet (13 sur 33)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Page de nouvel onglet | oui | oui | oui | oui |
| 🟢 | Favoris affichés en icônes | oui | oui | oui | oui |
| 🟢 | Sites les plus visités | oui | oui | oui | oui |
| ⬜ | Épingler un site à l'accueil | oui | oui | oui | oui |
| ⬜ | Retirer un site de l'accueil | oui | oui | oui | oui |
| ⬜ | Renommer un raccourci de l'accueil |  |  | oui | oui |
| ⬜ | Ranger les raccourcis en les tirant | oui | oui | oui | oui |
| ⬜ | Dossiers de raccourcis à l'accueil |  |  |  |  |
| 🟢 | Parties de l'accueil à montrer ou non |  |  |  | oui |
| 🟢 | Forme des icônes au choix |  |  |  |  |
| 🟢 | Taille des icônes au choix |  |  |  |  |
| 🟢 | Titres sous les icônes au choix |  |  |  |  |
| 🟢 | Fond animé ou uni au choix |  |  | oui | oui |
| ⬜ | Photo personnelle en fond | oui | oui | oui | oui |
| ⬜ | Fonds d'écran fournis | oui | oui | oui |  |
| ⬜ | Fond qui change chaque jour | oui | oui | oui |  |
| 🟢 | Horloge et date |  |  |  |  |
| 🟢 | Message d'accueil au choix |  |  |  |  |
| ⬜ | Salutation selon l'heure |  |  |  |  |
| 🟢 | Champ de recherche sur l'accueil | oui | oui | oui | oui |
| ⬜ | Bouton Micro sur l'accueil | oui | oui | oui |  |
| 🟢 | Reprendre le dernier onglet | oui | oui | oui | oui |
| ⬜ | Derniers favoris |  |  | oui | oui |
| ⬜ | Dernières pages lues |  |  | oui | oui |
| ⬜ | Articles du jour (flux au choix, sans compte ni pistage) | oui | oui | oui |  |
| ⬜ | Flux RSS choisis |  |  |  |  |
| ⬜ | Météo, au choix et sans compte |  | oui |  |  |
| ⬜ | Rapport des éléments bloqués |  |  | oui | oui |
| ⬜ | Notes et liste de tâches à l'accueil |  |  |  |  |
| ⬜ | Ouvrir à l'accueil, au dernier onglet ou à une adresse | oui | oui | oui | oui |
| ⬜ | Page d'accueil au choix | oui | oui | oui | oui |
| 🟢 | Bouton Accueil | oui | oui | oui | oui |
| ⬜ | Plusieurs accueils, un par moment de la journée |  |  |  |  |

## Recherche (12 sur 23)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Moteur de recherche au choix | oui | oui | oui | oui |
| 🟢 | Plus de vingt moteurs fournis, avec logo et explication |  |  |  |  |
| 🟢 | Ajouter son propre moteur | oui | oui | oui |  |
| ⬜ | Moteur ajouté depuis un site visité | oui | oui | oui |  |
| ⬜ | Moteurs affichés sous la barre au moment de chercher |  |  | oui |  |
| 🟢 | Choix du moteur à la première ouverture | oui | oui | oui | oui |
| 🟢 | Chercher le texte sélectionné dans une page | oui | oui | oui | oui |
| ⬜ | Dictée de la recherche | oui | oui | oui |  |
| ⬜ | Chercher à partir d'une image | oui | oui | oui |  |
| 🟢 | Chercher depuis une autre application, sur du texte sélectionné | oui | oui | oui | oui |
| 🟢 | Partager du texte au navigateur pour le chercher | oui | oui | oui | oui |
| ⬜ | Recherches récentes | oui | oui | oui | oui |
| ⬜ | Effacer les recherches récentes | oui | oui | oui | oui |
| 🟢 | Rechercher dans la page | oui | oui | oui | oui |
| 🟢 | Nombre de résultats dans la page | oui | oui | oui | oui |
| 🟢 | Résultat suivant et précédent | oui | oui | oui | oui |
| 🟢 | Majuscules respectées au choix |  | en partie | en partie |  |
| ⬜ | Recherche par expression dans la page |  |  |  |  |
| ⬜ | Recherche dans l'historique, les favoris et les onglets en même temps |  |  | oui |  |
| ⬜ | Recherche depuis les réglages rapides d'Android | oui | oui | oui | oui |
| 🟢 | Assistant numérique : recherche web confiée au navigateur | oui | oui | oui | oui |
| ⬜ | Recherche sur plusieurs moteurs à la fois |  |  |  |  |
| ⬜ | Raccourcis de recherche du type « w chat » pour Wikipédia |  |  |  |  |

## Menu (9 sur 15)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Menu de la page | oui | oui | oui | oui |
| 🟢 | Menu en liste ou en tuiles au choix |  | oui | oui |  |
| ⬜ | Ordre et contenu du menu au choix |  | oui | oui | oui |
| 🟢 | Actions rapides en haut du menu | oui | oui | oui | oui |
| 🟢 | Zoom dans le menu | oui | oui | oui | oui |
| 🟢 | Version pour ordinateur dans le menu | oui | oui | oui | oui |
| 🟢 | Accès aux favoris, à l'historique et aux téléchargements | oui | oui | oui | oui |
| 🟢 | Accès aux réglages | oui | oui | oui | oui |
| 🟢 | Accès au studio de personnalisation |  |  |  |  |
| 🟢 | Accès à la protection |  | oui | oui |  |
| ⬜ | Ajouter à l'écran d'accueil | oui | oui | oui | oui |
| ⬜ | Ajouter à la liste de lecture | oui | oui | oui | oui |
| ⬜ | Extensions dans le menu |  | oui | oui |  |
| ⬜ | Ouvrir dans l'application du site |  |  | oui |  |
| ⬜ | Signaler un site qui marche mal | oui | oui | oui |  |

## Favoris (5 sur 22)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Ajouter un favori | oui | oui | oui | oui |
| 🟢 | Retirer un favori | oui | oui | oui | oui |
| 🟢 | Liste des favoris | oui | oui | oui | oui |
| ⬜ | Recherche dans les favoris | oui | oui | oui | oui |
| ⬜ | Dossiers | oui | oui | oui | oui |
| ⬜ | Dossiers dans des dossiers | oui | oui | oui | oui |
| ⬜ | Déplacer un favori | oui | oui | oui | oui |
| ⬜ | Ranger les favoris en les tirant | oui | oui | oui | oui |
| 🟢 | Modifier le nom et l'adresse | oui | oui | oui | oui |
| ⬜ | Ouvrir tout un dossier | oui | oui | oui | oui |
| ⬜ | Tri par nom, date ou usage | oui | oui | oui | oui |
| ⬜ | Sélection multiple | oui | oui | oui | oui |
| ⬜ | Annuler une suppression | oui | oui | oui | oui |
| ⬜ | Étiquettes |  |  | en partie |  |
| ⬜ | Note attachée à un favori |  |  |  |  |
| ⬜ | Favori mis en avant à l'accueil | oui | oui | oui | oui |
| 🟢 | Raccourci Favoris sur l'icône de l'application | oui | oui | oui | oui |
| ⬜ | Importer depuis un fichier HTML | en partie | en partie | en partie | oui |
| ⬜ | Exporter vers un fichier HTML | en partie | en partie | en partie | oui |
| ⬜ | Liens morts repérés |  |  |  |  |
| ⬜ | Favori sur l'écran d'accueil d'Android | oui | oui | oui | oui |
| ⬜ | Collections : pages, images et notes ensemble |  | oui | oui |  |

## Historique (6 sur 15)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Historique des pages | oui | oui | oui | oui |
| ⬜ | Recherche dans l'historique | oui | oui | oui | oui |
| 🟢 | Effacer une page de l'historique | oui | oui | oui | oui |
| 🟢 | Tout effacer | oui | oui | oui | oui |
| ⬜ | Effacer la dernière heure, le dernier jour, la dernière semaine | oui | oui | oui | oui |
| 🟢 | Classement par jour | oui | oui | oui | oui |
| ⬜ | Regroupement par site | oui | oui | oui | oui |
| ⬜ | Pages fermées récemment | oui | oui | oui | oui |
| 🟢 | Effacer l'historique à chaque démarrage |  |  | oui | oui |
| ⬜ | Sites jamais notés dans l'historique |  |  |  |  |
| ⬜ | Durée de conservation au choix |  |  |  | oui |
| 🟢 | Précédent et Suivant | oui | oui | oui | oui |
| ⬜ | Retour à l'endroit exact de la page | oui | oui | oui | oui |
| ⬜ | Aperçu animé du geste Retour d'Android | oui | oui | oui | oui |
| ⬜ | Retrouver une page par un mot de son contenu |  |  |  |  |

## Lecture (3 sur 21)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Mode lecture sans menus ni publicités | oui | oui | oui | oui |
| 🟢 | Taille du texte en lecture | oui | oui | oui | oui |
| ⬜ | Police en lecture |  | oui | oui | oui |
| ⬜ | Fond clair, sombre ou sépia | oui | oui | oui | oui |
| ⬜ | Espacement des lignes et marges |  | oui | oui | oui |
| 🟢 | Temps de lecture estimé |  |  | oui |  |
| ⬜ | Sommaire de l'article |  |  |  | oui |
| ⬜ | Lecture ouverte d'office pour un site |  |  |  | oui |
| ⬜ | Liste de lecture | oui | oui | oui | oui |
| ⬜ | Lire plus tard sans connexion | oui | oui | oui | oui |
| ⬜ | Enregistrer une page entière pour plus tard | oui | oui | oui | oui |
| ⬜ | Surligner et annoter un article |  |  |  |  |
| ⬜ | Liste de lecture classée par durée |  |  |  |  |
| ⬜ | Défilement automatique en lecture |  |  |  |  |
| ⬜ | Syllabes et nature des mots colorées |  | oui | oui |  |
| ⬜ | Ligne mise en avant pendant la lecture |  | oui | oui |  |
| ⬜ | Définition d'un mot par appui long |  | oui |  |  |
| ⬜ | Impression ou partage de l'article simplifié |  |  | oui |  |
| ⬜ | Masquer un élément gênant du doigt |  |  |  | oui |
| ⬜ | Citation : lien vers un passage précis | oui | oui | oui | oui |
| ⬜ | Ancienne version de la page (archives du Web) |  |  | oui |  |

## Écoute (0 sur 10)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Écouter une page | oui | oui | oui | oui |
| ⬜ | Phrase lue mise en couleur | oui | oui | oui | oui |
| ⬜ | Vitesse de la voix | oui | oui | oui | oui |
| ⬜ | Choix de la voix | oui | oui | oui | oui |
| ⬜ | Lecture écran éteint | oui | oui | oui | oui |
| ⬜ | Commandes dans la notification et sur l'écran verrouillé | oui | oui | oui | oui |
| ⬜ | File d'attente d'articles à écouter |  |  |  |  |
| ⬜ | Arrêt automatique après un délai |  |  |  |  |
| ⬜ | Lecture dans la voiture |  |  |  |  |
| ⬜ | Article enregistré en fichier audio |  |  |  |  |

## Traduction (0 sur 10)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🔧 | Traduire la page | oui | oui | oui | oui |
| 🔧 | Revenir à la page d'origine | oui | oui | oui | oui |
| ⬜ | Traduction faite sur le téléphone, sans rien envoyer |  |  | oui |  |
| ⬜ | Toujours traduire une langue | oui | oui | oui | oui |
| ⬜ | Jamais traduire une langue | oui | oui | oui | oui |
| ⬜ | Jamais traduire un site | oui | oui | oui | oui |
| 🔧 | Langues à télécharger |  |  | oui |  |
| ⬜ | Traduire le texte sélectionné | oui | oui | oui | oui |
| ⬜ | Langues préférées annoncées aux sites | oui | oui | oui | oui |
| ⬜ | Langue de l'application séparée de celle du téléphone | oui | oui | oui | oui |

## Téléchargements (13 sur 30)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Télécharger un fichier | oui | oui | oui | oui |
| 🟢 | Liste des téléchargements | oui | oui | oui | oui |
| 🟢 | Avancement dans une notification | oui | oui | oui | oui |
| 🟢 | Mettre en pause et reprendre | oui | oui | oui |  |
| 🟢 | Annuler | oui | oui | oui | oui |
| 🟢 | Réessayer après un échec | oui | oui | oui |  |
| 🟢 | Ouvrir le fichier | oui | oui | oui | oui |
| ⬜ | Partager le fichier | oui | oui | oui | oui |
| 🟢 | Retirer de la liste | oui | oui | oui | oui |
| ⬜ | Supprimer le fichier | oui | oui | oui | oui |
| ⬜ | Renommer avant de télécharger | oui | oui | oui |  |
| ⬜ | Dossier au choix | oui | oui | oui | oui |
| ⬜ | Carte mémoire ou clé USB | oui |  | oui |  |
| 🟢 | Plusieurs connexions à la fois pour aller plus vite | oui | oui | oui |  |
| ⬜ | Télécharger plus tard ou en Wi-Fi seulement | oui |  |  |  |
| 🟢 | Télécharger une image par appui long | oui | oui | oui | oui |
| 🟢 | Télécharger la cible d'un lien | oui | oui | oui | oui |
| ⬜ | Télécharger toutes les images d'une page |  |  |  |  |
| 🟢 | Noms de fichiers nettoyés de leurs pièges | oui | oui | oui | oui |
| ⬜ | Avertissement pour un fichier dangereux | oui | oui | oui |  |
| ⬜ | Avertissement pour une application (APK) | oui | oui | oui |  |
| ⬜ | Recherche dans les téléchargements | oui | oui | oui | oui |
| ⬜ | Tri par type de fichier | oui | oui | oui |  |
| ⬜ | Demande quand un site en lance plusieurs | oui | oui | oui | oui |
| 🟢 | Téléchargement poursuivi écran éteint | oui | oui | oui | oui |
| ⬜ | Empreinte du fichier (SHA-256) |  |  |  |  |
| ⬜ | Limite de vitesse |  |  |  |  |
| ⬜ | Autre application de téléchargement au choix |  | oui |  |  |
| ⬜ | Vitesse et temps restant | oui | oui | oui | oui |
| ⬜ | Archives ouvertes sans autre application | oui | oui | oui | oui |

## Partage (8 sur 16)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Partager la page | oui | oui | oui | oui |
| 🟢 | Partager un lien | oui | oui | oui | oui |
| ⬜ | Partager une image | oui | oui | oui | oui |
| 🟢 | Copier l'adresse | oui | oui | oui | oui |
| 🟢 | Copier un lien | oui | oui | oui | oui |
| 🟢 | Copier une image | oui | oui | oui | oui |
| ⬜ | Adresse nettoyée des mouchards en la copiant |  |  |  | oui |
| ⬜ | Code QR de la page | oui | oui | oui |  |
| 🟢 | Recevoir un lien d'une autre application | oui | oui | oui | oui |
| 🟢 | Recevoir un texte à chercher | oui | oui | oui | oui |
| ⬜ | Envoyer à un appareil proche | oui | oui | oui | oui |
| ⬜ | Envoyer à un de ses autres appareils | oui | oui | oui | oui |
| ⬜ | Citation en image | oui | oui | oui |  |
| 🟢 | Partage demandé par un site (Web Share) | oui | oui | oui | oui |
| ⬜ | Site qui reçoit des partages (Share Target) | oui | oui |  |  |
| ⬜ | Notes et fichiers passés d'un appareil à l'autre |  | oui |  |  |

## PDF, impression et captures (1 sur 13)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Ouvrir un PDF dans le navigateur | oui | oui | oui | oui |
| ⬜ | Chercher dans un PDF | oui | oui | oui | oui |
| ⬜ | Zoomer dans un PDF | oui | oui | oui | oui |
| ⬜ | Annoter et signer un PDF |  | oui | en partie |  |
| ⬜ | Remplir un formulaire PDF | oui | oui | oui | oui |
| ⬜ | Imprimer une page | oui | oui | oui | oui |
| ⬜ | Enregistrer une page en PDF | oui | oui | oui | oui |
| ⬜ | En-têtes, marges et taille de l'impression |  |  |  |  |
| ⬜ | Capture de la page entière |  | oui | oui | oui |
| ⬜ | Recadrer et dessiner sur une capture | oui | oui |  |  |
| ⬜ | Capture sans publicités ni bandeaux |  |  |  |  |
| 🟢 | Code source de la page | oui | oui | oui | oui |
| ⬜ | Image ouverte seule avec zoom | oui | oui | oui | oui |

## Affichage des pages (17 sur 32)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Zoom à deux doigts | oui | oui | oui | oui |
| 🟢 | Zoom par boutons | oui | oui | oui | oui |
| ⬜ | Zoom gardé pour chaque site | oui |  | oui | oui |
| 🟢 | Zoom par défaut de toutes les pages | oui | oui | oui | oui |
| ⬜ | Zoom forcé sur les sites qui le refusent | oui | oui | oui | oui |
| ⬜ | Double toucher pour agrandir un paragraphe | oui | oui | oui | oui |
| 🟢 | Version pour ordinateur | oui | oui | oui | oui |
| 🟢 | Version pour ordinateur toujours demandée | oui | oui | oui | oui |
| ⬜ | Version pour ordinateur gardée pour un site | oui | oui | oui | oui |
| 🟢 | Pages assombries | oui | oui | oui |  |
| ⬜ | Pages assombries site par site |  | oui |  |  |
| 🟢 | Thème du téléphone transmis aux sites | oui | oui | oui | oui |
| ⬜ | Taille du texte du téléphone respectée | oui | oui | oui | oui |
| 🟢 | Plein écran demandé par un site | oui | oui | oui | oui |
| ⬜ | Lecture en plein écran de n'importe quelle page |  | oui | oui |  |
| 🟢 | Tirer vers le bas pour actualiser | oui | oui | oui | oui |
| ⬜ | Tirer pour actualiser à couper | oui | oui | oui | oui |
| 🟢 | Actualiser sans le cache | oui | oui | oui | oui |
| 🟢 | Page d'erreur claire, en français | oui | oui | oui | oui |
| 🟢 | Page qui a planté : proposer de la recharger | oui | oui | oui | oui |
| ⬜ | Jeu ou page utile sans connexion | oui | oui | oui |  |
| ⬜ | Dernière version gardée d'une page sans connexion | oui | oui | oui | oui |
| ⬜ | Orientation forcée par un site | oui | oui | oui | oui |
| 🟢 | Écran gardé allumé par un site | oui | oui | oui | oui |
| ⬜ | Images coupées pour économiser les données |  |  |  |  |
| 🟢 | Couleur de la page prolongée derrière l'heure |  |  |  | oui |
| 🟢 | Défilement fidèle au doigt | oui | oui | oui | oui |
| 🟢 | Élan naturel | oui | oui | oui | oui |
| 🟢 | Élan arrêté d'un doigt | oui | oui | oui | oui |
| ⬜ | Barre de défilement rapide sur les longues pages | oui | oui | oui | oui |
| ⬜ | Retour en haut d'un toucher sur l'heure |  |  |  | oui |
| ⬜ | Affichage à 120 images par seconde | oui | oui | oui | oui |

## Gestes et raccourcis (5 sur 21)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Toucher, appui long | oui | oui | oui | oui |
| 🟢 | Menu d'un lien par appui long | oui | oui | oui | oui |
| 🟢 | Menu d'une image par appui long | oui | oui | oui | oui |
| 🟢 | Sélection de texte par appui long | oui | oui | oui | oui |
| ⬜ | Poignées de sélection | oui | oui | oui | oui |
| ⬜ | Loupe pendant la sélection | oui | oui | oui | oui |
| 🟢 | Copier, couper, coller, tout sélectionner | oui | oui | oui | oui |
| ⬜ | Balayer les bords pour Précédent et Suivant | oui | oui | oui | oui |
| ⬜ | Gestes à deux doigts au choix |  |  |  |  |
| ⬜ | Gestes dessinés au choix |  |  |  |  |
| ⬜ | Secouer pour une action au choix |  | en partie | en partie |  |
| ⬜ | Boutons de volume pour défiler |  |  |  |  |
| ⬜ | Appui long sur un bouton : action au choix |  |  |  |  |
| ⬜ | Clavier physique : raccourcis habituels | oui | oui | oui | oui |
| ⬜ | Souris et pavé tactile | oui | oui | oui | oui |
| ⬜ | Molette et clic du milieu | oui | oui | oui | oui |
| ⬜ | Glisser-déposer entre applications | oui | oui | oui | oui |
| ⬜ | Stylet | oui | oui | oui | oui |
| ⬜ | Vibration demandée par un site | oui | oui | oui | oui |
| ⬜ | Retour haptique discret dans l'interface | oui | oui | oui | oui |
| ⬜ | Zone du pouce : tout à portée d'une main |  |  |  |  |

## Blocage et vie privée (32 sur 49)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Publicités bloquées sans rien installer | en partie | oui | en partie |  |
| ✅ | Traqueurs bloqués | en partie | oui | oui | oui |
| ✅ | Sites dangereux connus bloqués | oui | oui | oui | oui |
| 🟢 | Bandeaux de cookies masqués |  | oui | oui | en partie |
| 🟢 | Boutons de réseaux sociaux bloqués |  |  | en partie | en partie |
| 🟢 | Demandes de notifications et lettres d'information masquées |  |  |  |  |
| 🟢 | Bandeaux « ouvrir dans l'application » masqués |  |  |  |  |
| 🟢 | Niveaux de protection : légère, équilibrée, forte |  | oui | oui | oui |
| 🟢 | Protection réglée point par point |  |  | oui | oui |
| 🟢 | Plus de quarante listes de blocage à cocher |  |  | en partie |  |
| 🟢 | Listes de uBlock Origin |  |  | en partie |  |
| 🟢 | Ajouter une liste par son adresse |  |  | en partie |  |
| 🟢 | Règles personnelles |  |  | en partie |  |
| 🟢 | Masquer ou bloquer un élément par appui long |  |  | en partie | oui |
| ⬜ | Masquer un élément en le touchant sur la page |  |  |  | oui |
| 🟢 | Protection coupée pour un site |  |  | oui | oui |
| 🟢 | Nombre d'éléments bloqués sur la page |  | oui | oui | oui |
| 🟢 | Détail de ce qui a été bloqué, par site |  | oui | oui | oui |
| 🟢 | Total des éléments bloqués |  | en partie | oui | oui |
| ⬜ | Rapport de la semaine |  |  | en partie | oui |
| ✅ | Listes mises à jour chaque jour |  |  | en partie |  |
| 🟢 | Mouchards retirés des adresses |  |  | oui |  |
| 🟢 | Signal « ne pas vendre mes données » (GPC) | oui | oui | oui | oui |
| 🟢 | Référent réduit entre les sites | oui | oui | oui | oui |
| ⬜ | Protection contre l'empreinte du navigateur |  |  | oui | oui |
| ⬜ | Empreinte du navigateur brouillée à chaque site |  |  | oui |  |
| ⬜ | Adresse IP locale cachée dans les appels |  |  | oui | en partie |
| 🟢 | Appels WebRTC coupés au choix |  |  |  |  |
| 🟢 | Scripts venus d'autres sites coupés au choix |  |  | en partie |  |
| 🟢 | Cadres venus d'autres sites coupés au choix |  |  | en partie |  |
| 🟢 | Polices distantes coupées au choix |  |  | en partie |  |
| 🟢 | Connexions WebSocket coupées au choix |  |  |  |  |
| 🟢 | Signaux d'audience coupés au choix |  |  | en partie |  |
| 🟢 | JavaScript coupé partout | oui | oui | en partie | oui |
| 🟢 | JavaScript coupé pour un seul site | oui | oui |  | oui |
| ⬜ | WebAssembly coupé au choix |  |  |  |  |
| ⬜ | WebGL coupé au choix |  |  |  |  |
| ⬜ | Rebonds entre sites pisteurs défaits |  |  | en partie |  |
| ⬜ | Traqueurs cachés derrière le nom du site (CNAME) |  |  |  | oui |
| ✅ | Aucune statistique envoyée par le navigateur |  |  | en partie |  |
| ✅ | Aucun compte demandé |  |  | en partie |  |
| ⬜ | Journal des connexions, consultable sur le téléphone |  |  |  |  |
| ⬜ | Bouton d'urgence : tout effacer | oui |  | oui |  |
| ⬜ | Effacer en quittant | oui | oui | oui |  |
| ⬜ | Identité de site différente pour chaque onglet |  |  |  |  |
| ⬜ | Position approximative inventée, au choix |  |  |  |  |
| ⬜ | Autorisation qui expire après un délai choisi |  |  |  |  |
| ⬜ | Alerte quand un site change de propriétaire |  |  |  |  |
| ⬜ | Adresse e-mail masquée |  |  |  | oui |

## Cookies et données des sites (10 sur 18)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Cookies des sites intégrés séparés pour chaque site | en partie | oui | oui | oui |
| 🟢 | Cookies des autres sites refusés au choix | oui | oui | oui | oui |
| 🟢 | Tous les cookies refusés au choix | oui | oui |  | oui |
| 🟢 | Cookies effacés à chaque démarrage |  |  | oui |  |
| 🟢 | Effacer cookies et données maintenant | oui | oui | oui | oui |
| 🟢 | Effacer les données d'un seul site | oui | oui | oui | oui |
| ⬜ | Place occupée par chaque site | oui | oui | oui | oui |
| ⬜ | Liste des cookies d'un site | en partie |  |  |  |
| ⬜ | Sites qui gardent toujours leurs cookies | oui | oui | oui |  |
| ⬜ | Effacer seulement le cache | oui | oui | oui | oui |
| ⬜ | Effacer sur une durée choisie | oui | oui | oui | oui |
| ⬜ | Effacer mots de passe et autorisations | oui | oui | oui | oui |
| ✅ | Stockage local et de session | oui | oui | oui | oui |
| ✅ | Base de données des sites (IndexedDB) | oui | oui | oui | oui |
| 🟢 | Cache des applications web | oui | oui | oui | oui |
| 🟢 | Données chiffrées par Android au repos | en partie | en partie | en partie | oui |
| ⬜ | Limite de place pour un site | oui | oui | oui | oui |
| ⬜ | Copie des données d'un site dans un fichier |  |  |  |  |

## Sécurité de la connexion (30 sur 40)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | HTTPS | oui | oui | oui | oui |
| ✅ | Certificats vérifiés avec ceux d'Android | oui | oui | oui | oui |
| ✅ | Certificat périmé refusé | oui | oui | oui | oui |
| ✅ | Certificat d'un autre site refusé | oui | oui | oui | oui |
| ✅ | Certificat signé par lui-même refusé | oui | oui | oui | oui |
| ✅ | Autorité inconnue refusée | oui | oui | oui | oui |
| ✅ | Chiffrement trop faible refusé | oui | oui | oui | oui |
| ⬜ | Certificat révoqué refusé | oui |  | oui | oui |
| 🟢 | Certificat du site consultable | oui | oui | oui | oui |
| 🟢 | Autorité, dates et empreintes du certificat | oui | oui | oui | oui |
| 🟢 | Chaîne complète des certificats | en partie |  |  |  |
| 🟢 | Version du chiffrement et algorithmes | en partie |  | en partie |  |
| ⬜ | Transparence des certificats vérifiée | oui |  |  | oui |
| 🟢 | HTTPS essayé d'abord | oui | oui | oui | oui |
| 🟢 | Pages non chiffrées refusées au choix | oui |  | oui | oui |
| 🟢 | Sites mémorisés comme toujours chiffrés (HSTS) | oui | oui | oui | oui |
| ⬜ | Liste fournie de sites toujours chiffrés | oui | oui | oui | oui |
| 🟢 | Éléments non chiffrés refusés sur une page chiffrée | oui | oui | oui | oui |
| 🟢 | Mot de passe : avertissement sur une page non chiffrée | oui | oui | oui | oui |
| ⬜ | Exception pour un certificat, après avertissement |  |  | oui |  |
| ⬜ | Certificat personnel pour se connecter | oui | oui | oui | oui |
| 🟢 | Autorités ajoutées par l'utilisateur ignorées |  |  |  |  |
| ✅ | Chaque site dans son propre processus | oui | oui | oui | oui |
| ✅ | Processus enfermés dans un bac à sable | oui | oui | oui | oui |
| ⬜ | Processus isolés au sens d'Android | oui | oui | oui | oui |
| 🟢 | Réseau dans un processus à part | oui | oui | oui | oui |
| 🟢 | Images décodées dans un processus à part | oui | oui | oui | oui |
| ✅ | Règles de sécurité des sites respectées (CSP) | oui | oui | oui | oui |
| ✅ | Types de fichiers trompeurs refusés (nosniff) | oui | oui | oui | oui |
| ✅ | Cadres interdits respectés (X-Frame-Options) | oui | oui | oui | oui |
| ✅ | Lecture entre sites empêchée (CORS, CORB) | oui | oui | oui | oui |
| 🟢 | Isolation renforcée demandée par un site (COOP, COEP) | oui | oui | oui | oui |
| 🟢 | Intégrité des scripts vérifiée (SRI) | oui | oui | oui | oui |
| 🟢 | Adresses internes d'Android interdites aux pages | oui | oui | oui | oui |
| ⬜ | Bilan de sécurité en un toucher | oui | oui | oui |  |
| ⬜ | Alerte avant un site imitant un autre | oui | oui | oui |  |
| ⬜ | Vérification des fichiers téléchargés | oui | oui | oui |  |
| 🟢 | Écran « site dangereux » avec retour | oui | oui | oui | oui |
| ⬜ | Conseils pour signaler un site trompeur | oui | oui | oui | oui |
| 🟢 | Code source public et construction vérifiable |  |  |  |  |

## Autorisations des sites (13 sur 31)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Caméra, demandée site par site | oui | oui | oui | oui |
| 🟢 | Micro, demandé site par site | oui | oui | oui | oui |
| 🟢 | Position, demandée site par site | oui | oui | oui | oui |
| 🟢 | Notifications, demandées site par site | oui | oui | oui | oui |
| 🟢 | Cette fois seulement | oui | oui | oui | oui |
| 🟢 | Toujours ou jamais | oui | oui | oui | oui |
| 🟢 | Autorisations d'un site dans sa fiche | oui | oui | oui | oui |
| 🟢 | Tout réinitialiser pour un site | oui | oui | oui | oui |
| 🟢 | Refuser à tous les sites sans question | oui | oui | oui | oui |
| ⬜ | Liste de tous les sites autorisés | oui | oui | oui | oui |
| ⬜ | Autorisations retirées des sites oubliés | oui | oui | oui |  |
| ⬜ | Son autorisé ou non pour un site | oui | oui | oui | oui |
| 🟢 | Fenêtres surgissantes bloquées | oui | oui | oui | oui |
| ⬜ | Fenêtres surgissantes permises pour un site | oui | oui | oui | oui |
| ⬜ | Téléchargements automatiques par site | oui | oui | oui |  |
| ⬜ | Capteurs de mouvement | oui | oui |  |  |
| 🟢 | Presse-papiers lu après accord | oui | oui | oui | oui |
| ⬜ | Bluetooth | oui | oui |  |  |
| ⬜ | USB | oui | oui |  |  |
| ⬜ | NFC | oui | oui |  |  |
| ⬜ | Réalité virtuelle et augmentée | oui | oui |  |  |
| ⬜ | Inactivité de la personne | oui | oui |  |  |
| ⬜ | Éditeur de fichiers du téléphone | oui | oui |  |  |
| ⬜ | Contenu protégé, autorisé site par site | oui | oui | oui |  |
| 🟢 | Réseau de la maison demandé avant d'être utilisé | oui |  |  |  |
| 🟢 | Ouverture d'une autre application après accord | oui | oui | oui | oui |
| ⬜ | Lien ouvert directement dans son application, au choix | oui | oui | oui |  |
| ⬜ | Stockage durable | oui | oui | oui | oui |
| ⬜ | Partage de l'écran | oui | oui | oui | oui |
| ⬜ | Choix de la caméra avant ou arrière | oui | oui | oui | oui |
| ⬜ | Micro et caméra coupés d'un geste pour tout le navigateur |  |  |  |  |

## Mots de passe et formulaires (8 sur 35)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Mots de passe enregistrés | oui | oui | oui | oui |
| ⬜ | Mots de passe remplis | oui | oui | oui | oui |
| ⬜ | Mots de passe remplis par l'application choisie dans Android | oui | oui | oui | oui |
| 🔧 | Clés d'accès (passkeys) | oui | oui | oui | oui |
| ⬜ | Créer une clé d'accès sur un site | oui | oui | oui | oui |
| 🔧 | Clé de sécurité physique | oui | oui | oui | oui |
| 🔧 | Se connecter avec le téléphone d'à côté | oui | oui | oui | oui |
| ⬜ | Mot de passe fort proposé | oui | oui | oui | oui |
| ⬜ | Liste des mots de passe | oui | oui | oui | oui |
| ⬜ | Ouverture par empreinte ou visage | oui | oui | oui | oui |
| ⬜ | Recherche dans les mots de passe | oui | oui | oui | oui |
| ⬜ | Modifier et supprimer | oui | oui | oui | oui |
| ⬜ | Copier un mot de passe, effacé du presse-papiers ensuite | oui | oui | oui | oui |
| ⬜ | Alerte pour un mot de passe volé | oui | oui | oui |  |
| ⬜ | Mots de passe faibles ou réutilisés repérés | oui | oui | oui |  |
| ⬜ | Importer et exporter en CSV | oui | oui | oui | oui |
| ⬜ | Ne jamais enregistrer pour un site | oui | oui | oui | oui |
| ⬜ | Adresses enregistrées et remplies | oui | oui | oui | oui |
| ⬜ | Cartes bancaires, sans jamais garder le code | oui | oui | oui | oui |
| ⬜ | Code reçu par SMS proposé |  |  |  | oui |
| ⬜ | Codes à usage unique (TOTP) |  |  |  | oui |
| ⬜ | Note sur un compte |  | en partie | en partie |  |
| 🟢 | Connexion demandée par le serveur | oui | oui | oui | oui |
| 🟢 | Listes déroulantes des formulaires | oui | oui | oui | oui |
| 🟢 | Dates et heures | oui | oui | oui | oui |
| 🟢 | Couleurs | oui | oui | oui | oui |
| 🟢 | Envoi de fichiers | oui | oui | oui | oui |
| 🟢 | Envoi de photos par le sélecteur d'Android | oui | oui | oui | oui |
| ⬜ | Photo prise sur le moment | oui | oui | oui | oui |
| ⬜ | Erreurs de saisie montrées au bon endroit | oui | oui | oui | oui |
| ⬜ | Correcteur orthographique | oui | oui | oui | oui |
| 🟢 | Claviers de toutes les langues | oui | oui | oui | oui |
| 🟢 | Clavier adapté au champ : nombre, e-mail, téléphone | oui | oui | oui | oui |
| ⬜ | Touche Suivant ou Envoyer du clavier | oui | oui | oui | oui |
| ⬜ | Paiement par l'application bancaire | oui | oui |  | oui |

## Vidéo et son (16 sur 43)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | Vidéo dans la page | oui | oui | oui | oui |
| ✅ | Son dans la page | oui | oui | oui | oui |
| 🟢 | Vidéo en plein écran | oui | oui | oui | oui |
| ⬜ | Rotation automatique en plein écran | oui | oui | oui | oui |
| 🔧 | Petite fenêtre par-dessus tout (PiP) | oui | oui | oui | oui |
| ⬜ | Petite fenêtre en quittant le navigateur | oui | oui | oui | oui |
| ⬜ | Petite fenêtre gardée en changeant d'onglet |  |  | en partie |  |
| ⬜ | Lecture, pause et avance dans la petite fenêtre | oui | oui | oui | oui |
| 🟢 | Son qui continue écran éteint | oui | oui | oui | oui |
| ⬜ | Vidéo qui continue en arrière-plan |  |  | en partie |  |
| 🟢 | Commandes dans la notification | oui | oui | oui | oui |
| 🟢 | Commandes sur l'écran verrouillé | oui | oui | oui | oui |
| 🟢 | Commandes du casque et de la montre | oui | oui | oui | oui |
| 🟢 | Titre, artiste et pochette | oui | oui | oui | oui |
| 🟢 | Lecture automatique du son empêchée | oui | oui | oui | oui |
| ⬜ | Lecture automatique réglée par site | oui | oui | oui | oui |
| ⬜ | Vitesse de lecture des vidéos | oui | oui | oui | oui |
| ⬜ | Sous-titres | oui | oui | oui | oui |
| ⬜ | Apparence des sous-titres | oui | oui | oui | oui |
| ⬜ | Double toucher pour avancer de dix secondes |  |  |  |  |
| ⬜ | Glisser pour la lumière et le volume |  |  |  |  |
| ⬜ | Zoom pour remplir l'écran |  |  |  |  |
| ⬜ | Boucle sur un passage |  |  |  |  |
| ⬜ | Image de la vidéo enregistrée |  |  |  |  |
| ⬜ | Arrêt du son après un délai |  |  |  |  |
| ⬜ | Sautes de volume atténuées |  |  |  |  |
| ⬜ | Écran gardé allumé pendant une vidéo | oui | oui | oui | oui |
| ⬜ | Son baissé ou coupé lors d'un appel | oui | oui | oui | oui |
| 🟢 | Casque débranché : pause | oui | oui | oui | oui |
| ⬜ | Diffusion vers un téléviseur | oui | oui | oui | oui |
| ✅ | Vidéo en flux adaptatif (MSE) | oui | oui | oui | oui |
| ⬜ | Directs HLS | oui | oui | oui | oui |
| 🟢 | Directs par les lecteurs des sites | oui | oui | oui | oui |
| ⬜ | Grande définition HDR | oui | oui | oui | oui |
| ⬜ | Vidéos décodées par la puce du téléphone | oui | oui | oui | oui |
| ✅ | Web Audio | oui | oui | oui | oui |
| ⬜ | MIDI | oui | oui | oui | oui |
| ⬜ | Enregistrement du son ou de la vidéo par un site | oui | oui | oui | oui |
| ✅ | Caméra dans une page | oui | oui | oui | oui |
| 🟢 | Micro dans une page | oui | oui | oui | oui |
| 🟢 | Visioconférence (WebRTC) | oui | oui | oui | oui |
| ⬜ | Flou de l'arrière-plan en appel | oui | oui | oui | oui |
| ⬜ | Appel qui continue en arrière-plan | oui | oui | oui | oui |

## Contenu protégé (0 sur 7)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Lecture du contenu protégé (EME) | oui | oui | oui | oui |
| ⬜ | Widevine, par le système Android | oui | oui | oui |  |
| ⬜ | Netflix : aucun navigateur de téléphone Android n'est pris en charge officiellement |  |  |  | en partie |
| ⬜ | Spotify, Deezer et autres lecteurs web | oui | oui | oui | oui |
| ⬜ | Prime Video, Canal+, France.tv et autres | oui | oui | oui |  |
| ⬜ | Accord demandé avant la première lecture protégée | oui | oui | oui |  |
| ⬜ | Identifiant de lecture effaçable | oui | oui | oui |  |

## Formats (30 sur 36)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | H.264 | oui | oui | oui | oui |
| 🟢 | H.265 | oui | oui | oui | oui |
| ✅ | VP8 | oui | oui | oui | oui |
| ✅ | VP9 | oui | oui | oui | oui |
| ✅ | AV1 | oui | oui | oui | en partie |
| ✅ | AAC | oui | oui | oui | oui |
| ✅ | MP3 | oui | oui | oui | oui |
| ✅ | Opus | oui | oui | oui | oui |
| ✅ | Vorbis | oui | oui | oui | en partie |
| ✅ | FLAC | oui | oui | oui | oui |
| ✅ | WAV | oui | oui | oui | oui |
| ⬜ | AC-3 et E-AC-3 | oui | oui |  |  |
| ✅ | MP4 | oui | oui | oui | oui |
| ✅ | WebM | oui | oui | oui | oui |
| 🟢 | Matroska | oui | oui | en partie |  |
| ✅ | JPEG | oui | oui | oui | oui |
| 🟢 | PNG et PNG animé | oui | oui | oui | oui |
| 🟢 | GIF | oui | oui | oui | oui |
| ✅ | WebP | oui | oui | oui | oui |
| ✅ | AVIF | oui | oui | oui | oui |
| 🔧 | JPEG XL | en partie |  |  | oui |
| ✅ | SVG | oui | oui | oui | oui |
| 🟢 | ICO et BMP | oui | oui | oui | oui |
| ⬜ | HEIC |  |  |  | oui |
| 🟢 | TIFF |  |  |  | en partie |
| 🟢 | Polices WOFF et WOFF2 | oui | oui | oui | oui |
| 🟢 | Polices variables | oui | oui | oui | oui |
| ✅ | Emojis en couleur | oui | oui | oui | oui |
| 🟢 | Écritures arabe, hébraïque, chinoise, japonaise, indiennes | oui | oui | oui | oui |
| 🟢 | MathML | oui | oui | oui | oui |
| ⬜ | PDF | oui | oui | oui | oui |
| 🟢 | XML et XSLT | oui | oui | oui | oui |
| 🟢 | JSON affiché lisiblement | oui | oui | oui | oui |
| 🟢 | Texte brut | oui | oui | oui | oui |
| ⬜ | Markdown affiché mis en forme |  |  | en partie |  |
| ⬜ | EPUB |  |  |  |  |

## Réseau et protocoles (22 sur 44)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | HTTP/1.1 | oui | oui | oui | oui |
| 🟢 | HTTP/2 | oui | oui | oui | oui |
| ⬜ | HTTP/3 (QUIC) | oui | oui | oui | oui |
| 🟢 | TLS 1.3 | oui | oui | oui | oui |
| 🟢 | TLS 1.2 | oui | oui | oui | oui |
| ⬜ | Nom du site chiffré (ECH) | oui | oui | oui | oui |
| ⬜ | Échange de clés résistant aux ordinateurs quantiques | oui | oui | oui | en partie |
| 🟢 | IPv4 et IPv6 | oui | oui | oui | oui |
| 🟢 | DNS chiffré (DoH) | oui | oui | oui | en partie |
| ⬜ | DNS chiffré par TLS (DoT) |  |  |  |  |
| 🟢 | Choix du service DNS | oui | oui | oui |  |
| ⬜ | Service DNS personnel par son adresse | oui | oui | oui |  |
| ⬜ | Exceptions au DNS chiffré |  |  | en partie |  |
| ⬜ | Vérification DNSSEC |  |  |  |  |
| ✅ | WebSocket | oui | oui | oui | oui |
| 🟢 | WebTransport | oui | oui | oui |  |
| 🟢 | WebRTC : audio, vidéo et données | oui | oui | oui | oui |
| 🟢 | Événements envoyés par le serveur | oui | oui | oui | oui |
| 🟢 | Compression gzip, Brotli et Zstandard | oui | oui | oui | oui |
| 🟢 | Cache des fichiers | oui | oui | oui | oui |
| ⬜ | Taille du cache au choix | oui | oui | oui | oui |
| 🟢 | Mandataire (proxy) du téléphone | oui | oui | oui | oui |
| ⬜ | Mandataire propre au navigateur |  |  | en partie |  |
| ⬜ | SOCKS5 |  |  | en partie |  |
| ⬜ | Tor par l'application Orbot |  |  |  |  |
| ⬜ | VPN intégré — demande un service payant à tenir, non prévu |  | oui | oui |  |
| 🟢 | VPN du téléphone respecté | oui | oui | oui | oui |
| ⬜ | Préconnexion aux sites probables | oui | oui | oui | oui |
| ⬜ | Préchargement des pages probables, au choix | oui | oui | oui | oui |
| ⬜ | Mode économie de données | oui |  |  |  |
| 🟢 | data:, blob: et about: | oui | oui | oui | oui |
| 🟢 | tel:, mailto: et sms: | oui | oui | oui | oui |
| 🟢 | geo: et market: | oui | oui | oui | oui |
| 🟢 | intent: nettoyé de ce qui est dangereux | oui | oui | oui | oui |
| ⬜ | Sites qui s'inscrivent pour un protocole (web+…) | oui | oui | oui |  |
| ⬜ | magnet: confié à l'application choisie |  |  |  |  |
| 🟢 | Adresses file: et content: ouvertes seulement à la demande | oui | oui | oui |  |
| ⬜ | Gemini |  |  |  |  |
| ⬜ | Adresses .local du réseau de la maison | oui | oui | oui | oui |
| 🟢 | Autorisation du réseau local (Android 17) | oui |  |  |  |
| 🟢 | Identification par nom et mot de passe | oui | oui | oui | oui |
| ⬜ | Kerberos et NTLM | oui | oui | en partie |  |
| ⬜ | Signalement d'une perte de connexion | oui | oui | oui | oui |
| ⬜ | Connexion aux Wi-Fi d'hôtel | oui | oui | oui |  |

## Technologies du Web (43 sur 60)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ✅ | HTML moderne | oui | oui | oui | oui |
| ✅ | CSS moderne : grilles, conteneurs, imbrication | oui | oui | oui | oui |
| ✅ | CSS : animations et transitions | oui | oui | oui | oui |
| 🟢 | CSS : transitions entre vues | oui | oui | oui | oui |
| 🟢 | CSS : positionnement par ancre | oui | oui |  | en partie |
| ✅ | JavaScript moderne | oui | oui | oui | oui |
| ✅ | Modules JavaScript | oui | oui | oui | oui |
| ✅ | WebAssembly | oui | oui | oui | oui |
| 🟢 | WebAssembly : calculs groupés (SIMD) | oui | oui | oui | oui |
| 🟢 | WebAssembly : plusieurs fils | oui | oui | oui | oui |
| ⬜ | JavaScript compilé à la volée pour aller plus vite | oui | oui | oui | oui |
| 🟢 | WebGL | oui | oui | oui | oui |
| 🟢 | WebGL 2 | oui | oui | oui | oui |
| ⬜ | WebGPU | oui | oui | en partie | oui |
| ✅ | Canvas 2D | oui | oui | oui | oui |
| 🟢 | Canvas hors écran | oui | oui | oui | oui |
| ✅ | Web Components | oui | oui | oui | oui |
| ✅ | Fetch et flux | oui | oui | oui | oui |
| ✅ | Web Workers | oui | oui | oui | oui |
| 🟢 | Workers partagés | oui | oui | oui | oui |
| ✅ | Service Workers | oui | oui | oui | oui |
| ⬜ | Notifications envoyées par un site fermé (Push) | oui | oui |  | oui |
| 🟢 | Notifications d'un site ouvert | oui | oui | oui | oui |
| ⬜ | Synchronisation en arrière-plan | oui | oui |  |  |
| ✅ | IndexedDB | oui | oui | oui | oui |
| ✅ | Chiffrement (Web Crypto) | oui | oui | oui | oui |
| 🟢 | Presse-papiers moderne | oui | oui | oui | oui |
| 🟢 | Plein écran | oui | oui | oui | oui |
| 🟢 | Événements tactiles | oui | oui | oui | oui |
| 🟢 | Événements de pointeur | oui | oui | oui | oui |
| 🟢 | Glisser-déposer | oui | oui | oui | oui |
| ✅ | Popover et dialogues | oui | oui | oui | oui |
| 🟢 | Détection des éléments visibles | oui | oui | oui | oui |
| ✅ | Web Animations | oui | oui | oui | oui |
| 🔧 | Manettes de jeu | oui | oui | oui | oui |
| ⬜ | Orientation et mouvement | oui | oui | oui | oui |
| ⬜ | Vibration | oui | oui |  |  |
| ⬜ | Batterie | oui | oui |  |  |
| ⬜ | Type de réseau | oui | oui |  |  |
| 🟢 | Position | oui | oui | oui | oui |
| ⬜ | Reconnaissance vocale | oui | oui |  |  |
| ⬜ | Synthèse vocale pour les sites | oui | oui | oui | oui |
| 🟢 | Écran gardé allumé | oui | oui | oui | oui |
| ⬜ | Badge sur l'icône | oui | oui |  | oui |
| ⬜ | Lecture de codes-barres | oui | oui |  |  |
| ⬜ | Choix de fichiers et de dossiers | oui | oui |  |  |
| 🟢 | Fichiers privés rapides (OPFS) | oui | oui | oui | oui |
| 🟢 | Fragments de texte dans les liens | oui | oui | oui | oui |
| 🟢 | Images chargées au bon moment | oui | oui | oui | oui |
| 🟢 | Images adaptées à l'écran | oui | oui | oui | oui |
| 🟢 | Mode quirks pour les vieux sites | oui | oui | oui | oui |
| 🟢 | Identification annoncée qui n'exclut pas des sites | oui | oui | oui | oui |
| 🟢 | Trusted Types | oui | oui | oui | oui |
| ⬜ | Codecs directs (WebCodecs) | oui | oui | oui | oui |
| ✅ | Localisation des dates et nombres | oui | oui | oui | oui |
| 🟢 | Textes de droite à gauche | oui | oui | oui | oui |
| 🟢 | Mathématiques | oui | oui | oui | oui |
| ⬜ | WebXR | oui | oui |  |  |
| ⬜ | Requêtes de paiement | oui | oui | oui | oui |
| 🟢 | Identité fédérée par les boutons de connexion | oui | oui | oui | oui |

## Applications web (0 sur 17)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Installer un site comme une application | oui | oui | oui | oui |
| ⬜ | Icône à l'écran d'accueil | oui | oui | oui | oui |
| ⬜ | Ouverture sans barre d'adresse | oui | oui | oui | oui |
| ⬜ | Nom et couleurs de l'application web | oui | oui | oui | oui |
| ⬜ | Icône adaptée au style du téléphone | oui | oui | oui | oui |
| ⬜ | Raccourcis de l'application web | oui | oui |  |  |
| ⬜ | Écran de démarrage de l'application web | oui | oui | oui | oui |
| ⬜ | Fonctionnement sans connexion | oui | oui | oui | oui |
| ⬜ | Notifications de l'application web | oui | oui |  | oui |
| ⬜ | Application web dans la liste des applications récentes | oui | oui | oui | oui |
| ⬜ | Liens du site ouverts dans l'application web | oui | oui |  |  |
| ⬜ | Partage vers l'application web | oui | oui |  |  |
| ⬜ | Fichiers ouverts par l'application web | oui | oui |  |  |
| ⬜ | Compte séparé pour une application web | oui | oui | oui | oui |
| ⬜ | Désinstaller depuis Android | oui | oui | oui | oui |
| ⬜ | N'importe quel site transformé en application, même sans prévoir |  |  |  |  |
| ⬜ | Retour au navigateur depuis l'application web | oui | oui | oui | oui |

## Extensions (0 sur 18)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🔧 | Extensions aux normes du Web (WebExtensions) |  | oui | oui |  |
| 🔧 | uBlock Origin |  | oui | oui |  |
| 🔧 | Installer une extension depuis un fichier |  | oui | oui |  |
| ⬜ | Installer depuis le catalogue de Mozilla |  | oui | oui |  |
| 🔧 | Signature des extensions vérifiée |  | oui | oui |  |
| 🔧 | Autorisations d'une extension montrées avant l'installation |  | oui | oui |  |
| ⬜ | Activer, couper et supprimer une extension |  | oui | oui | oui |
| 🔧 | Fenêtre d'une extension |  | oui | oui |  |
| 🔧 | Réglages d'une extension |  | oui | oui | oui |
| ⬜ | Extensions mises à jour |  | oui | oui |  |
| ⬜ | Extension autorisée site par site |  |  | oui | oui |
| ⬜ | Extension en navigation privée au choix |  |  | oui | oui |
| 🔧 | Scripts ajoutés aux pages |  | oui | oui |  |
| 🔧 | Blocage de requêtes par une extension |  |  | oui |  |
| ⬜ | Scripts personnels sans extension |  |  |  |  |
| ⬜ | Feuilles de style personnelles par site |  |  |  |  |
| ⬜ | Extensions conseillées, avec ce que chacune lit |  |  |  |  |
| ⬜ | Pastille d'une extension |  | oui | oui |  |

## Widgets (4 sur 38)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Widget de recherche | oui | oui | oui | oui |
| 🟢 | Widget des favoris | oui | oui | oui | oui |
| 🟢 | Widget de raccourcis | oui | oui | oui |  |
| ⬜ | Widget de recherche avec micro et code QR | oui | oui | oui | oui |
| ⬜ | Widget de recherche transparent | oui | oui |  |  |
| ⬜ | Widget de recherche dans un seul site |  |  |  |  |
| ⬜ | Widget avec choix du moteur |  |  |  |  |
| ⬜ | Widget onglet privé | oui | oui | oui | oui |
| ⬜ | Widget à un seul bouton, action au choix |  |  |  |  |
| ⬜ | Widget d'un seul site, en grand |  |  |  |  |
| ⬜ | Widget d'un dossier de favoris |  |  |  |  |
| ⬜ | Widget des sites les plus visités |  |  |  |  |
| ⬜ | Widget des onglets ouverts |  |  |  |  |
| ⬜ | Widget du dernier onglet, avec son image |  |  |  |  |
| ⬜ | Widget de la liste de lecture |  |  |  | oui |
| ⬜ | Widget « article du moment » |  |  |  |  |
| ⬜ | Widget de l'historique récent |  |  |  |  |
| ⬜ | Widget des téléchargements en cours |  |  |  |  |
| ⬜ | Widget de la lecture en cours |  |  |  |  |
| ⬜ | Widget des éléments bloqués |  |  |  | en partie |
| ⬜ | Widget de l'état de la protection, avec interrupteur |  |  |  |  |
| ⬜ | Widget page à écouter |  |  |  |  |
| ⬜ | Widget d'un flux RSS |  |  |  |  |
| ⬜ | Widget note rapide |  |  |  |  |
| ⬜ | Widget horloge et recherche |  |  |  |  |
| ⬜ | Widget date et favoris |  |  |  |  |
| ⬜ | Widget citation du jour tirée des lectures |  |  |  |  |
| ⬜ | Widget applications web installées |  |  |  |  |
| ⬜ | Widget mots de passe, ouvert par empreinte |  |  |  |  |
| ⬜ | Widget code QR de la dernière page |  |  |  |  |
| ⬜ | Widget jeu sans connexion | oui | oui |  |  |
| ⬜ | Widget tout-en-un à composer |  |  |  |  |
| 🟢 | Widgets qui suivent les couleurs du téléphone |  |  |  |  |
| ⬜ | Apparence propre à chaque widget |  |  |  |  |
| ⬜ | Taille libre, contenu qui s'adapte |  |  |  |  |
| ⬜ | Galerie de widgets dans l'application, avec aperçu |  |  |  |  |
| ⬜ | Widgets de l'écran verrouillé (Android 16 et plus) |  |  |  | oui |
| ⬜ | Widget épinglé depuis l'application | oui | oui | oui | oui |

## Intégration à Android (13 sur 31)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Navigateur par défaut | oui | oui | oui | oui |
| 🟢 | Ouverture des liens des autres applications | oui | oui | oui | oui |
| ⬜ | Onglet léger dans les autres applications (Custom Tabs) | oui | oui | oui |  |
| ⬜ | Onglet léger aux couleurs de l'application qui l'ouvre | oui | oui | oui |  |
| ⬜ | Onglet léger en panneau à mi-hauteur | oui | oui |  |  |
| ⬜ | Petite fenêtre du navigateur par-dessus une autre | oui | oui | oui | oui |
| 🟢 | Raccourcis sur l'icône de l'application | oui | oui | oui | oui |
| ⬜ | Tuile dans les réglages rapides : nouvel onglet | oui | oui | oui | oui |
| ⬜ | Tuile dans les réglages rapides : onglet privé |  |  |  |  |
| ⬜ | Tuile dans les réglages rapides : code QR | oui | oui | oui |  |
| 🟢 | Icône qui suit le style du téléphone |  |  |  | oui |
| 🟢 | Écran de démarrage | oui | oui | oui | oui |
| 🟢 | Recherche sur un texte sélectionné ailleurs | oui | oui | oui | oui |
| 🟢 | Document HTML ouvert depuis le gestionnaire de fichiers | oui | oui | oui | oui |
| ⬜ | PDF ouvert depuis le gestionnaire de fichiers | oui | oui | oui | oui |
| 🟢 | Écran partagé avec une autre application | oui | oui | oui | oui |
| ⬜ | Plusieurs fenêtres du navigateur | oui | oui | oui | oui |
| ⬜ | Glisser un lien vers une autre application | oui | oui | oui | oui |
| 🟢 | Langue de l'application au choix dans Android | oui | oui | oui | oui |
| 🟢 | Geste Retour d'Android | oui | oui | oui | oui |
| ⬜ | Retour prédictif animé | oui | oui | oui | oui |
| ⬜ | Commandes vocales de l'assistant |  |  |  |  |
| ⬜ | Actions proposées par Android sur le contenu | oui | oui |  |  |
| ⬜ | Sauvegarde vers un nouveau téléphone, sans les secrets | oui | oui | oui | oui |
| ⬜ | Mode professionnel séparé | oui | oui | oui | oui |
| ⬜ | Réglages imposés par une entreprise | oui | oui | oui |  |
| 🟢 | Android 12 au minimum | oui | oui | oui | oui |
| 🟢 | Puces ARM 64 bits | oui | oui | oui | oui |
| 🟢 | Puces x86 64 bits | oui | oui | oui |  |
| ⬜ | Progression en direct dans la barre d'état (Android 16 et plus) |  |  |  |  |
| ⬜ | Ouverture du navigateur depuis l'écran verrouillé avec l'assistant | oui | oui | oui | oui |

## Notifications (7 sur 12)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Notifications des sites | oui | oui | oui | oui |
| 🟢 | Nom du site sur chaque notification | oui | oui | oui | oui |
| 🟢 | Ouvrir la page en touchant la notification | oui | oui | oui | oui |
| ⬜ | Images et boutons dans une notification de site | oui | oui | oui | oui |
| 🟢 | Canaux séparés : téléchargements, lecture, sites | oui | oui | oui | oui |
| ⬜ | Un canal par site | oui | oui | oui |  |
| ⬜ | Site bavard mis en silence | oui | oui | oui |  |
| ⬜ | Notifications de sites regroupées à heure fixe |  |  |  |  |
| 🟢 | Notification des téléchargements | oui | oui | oui | oui |
| 🟢 | Notification de lecture | oui | oui | oui | oui |
| 🟢 | Rappel des onglets privés ouverts |  |  | oui |  |
| ⬜ | Alerte quand une page change |  |  |  |  |

## Accessibilité (9 sur 20)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Lecteur d'écran TalkBack dans les pages | oui | oui | oui | oui |
| 🟢 | Lecteur d'écran dans l'interface | oui | oui | oui | oui |
| 🟢 | Titres, liens et boutons annoncés | oui | oui | oui | oui |
| ⬜ | Navigation par titres et repères | oui | oui | oui | oui |
| ⬜ | Navigation au clavier et aux contacteurs | oui | oui | oui | oui |
| 🟢 | Grande taille de texte dans l'interface | oui | oui | oui | oui |
| 🟢 | Contraste renforcé du téléphone respecté | oui | oui | oui | oui |
| 🟢 | Animations réduites si le téléphone le demande | oui | oui | oui | oui |
| ⬜ | Couleurs forcées pour mieux lire | oui | oui | oui | oui |
| 🟢 | Zones à toucher d'au moins 48 points |  |  |  | oui |
| 🟢 | Boutons très grands au choix |  |  |  |  |
| ⬜ | Sous-titres automatiques du téléphone | oui | oui | oui | oui |
| ⬜ | Police pensée pour la dyslexie |  |  |  |  |
| ⬜ | Règle de lecture |  |  |  |  |
| ⬜ | Filtres de couleurs pour daltoniens |  |  |  |  |
| ⬜ | Mode simplifié pour débutants |  |  |  |  |
| ⬜ | Description d'une image par appui long | oui | oui | oui | oui |
| 🟢 | Actions sans geste pour qui ne peut pas balayer | oui | oui | oui | oui |
| ⬜ | Afficheur braille | oui | oui | oui | oui |
| ⬜ | Commande vocale Android | oui | oui | oui | oui |

## Apparence et personnalisation (14 sur 28)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Thème clair, sombre ou du téléphone | oui | oui | oui | oui |
| ⬜ | Thème sombre selon l'heure ou la batterie | oui | oui |  |  |
| 🟢 | Couleurs tirées du fond d'écran | oui | oui | oui |  |
| 🟢 | Couleur d'accent au choix |  | oui | oui |  |
| 🟢 | N'importe quelle couleur, par curseur |  |  |  |  |
| 🟢 | Intensité de la palette au choix |  |  |  |  |
| 🟢 | Noir pur pour les écrans OLED |  |  |  |  |
| 🟢 | Arrondi des coins au choix |  |  |  |  |
| 🟢 | Style complet appliqué d'un toucher |  |  |  |  |
| 🟢 | Huit styles fournis |  |  |  |  |
| 🟢 | Aperçu en direct du navigateur |  |  |  |  |
| 🟢 | Style partagé par un code |  |  |  |  |
| 🟢 | Police de l'interface au choix |  |  |  |  |
| ⬜ | Tailles et épaisseur du texte de l'interface |  |  |  |  |
| ⬜ | Transparence et flou au choix |  |  |  | oui |
| ⬜ | Style d'icônes au choix |  |  |  |  |
| ⬜ | Animations : vives, calmes ou coupées |  |  |  |  |
| ⬜ | Retour haptique réglable |  |  |  |  |
| ⬜ | Sons d'interface, coupés au départ |  |  |  |  |
| ⬜ | Icône de l'application au choix |  | oui |  | oui |
| ⬜ | Style différent en clair et en sombre |  |  |  |  |
| ⬜ | Style différent pour chaque compte |  |  |  |  |
| ⬜ | Images de fond propres à chaque style |  |  |  |  |
| ⬜ | Galerie de styles faits par d'autres |  |  |  |  |
| 🟢 | Mode à une main | oui | oui | oui | oui |
| 🟢 | Toute la fenêtre utilisée, bord à bord |  |  |  | oui |
| ⬜ | Barre teintée de la couleur du site |  |  |  | oui |
| ⬜ | Éléments de l'interface à masquer un par un |  |  |  |  |

## Réglages (6 sur 16)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Réglages rangés par thème | oui | oui | oui | oui |
| ⬜ | Recherche dans les réglages | oui | oui | oui | oui |
| ⬜ | Réglages enregistrés dans un fichier, puis retrouvés |  |  |  |  |
| ⬜ | Tout remettre comme au départ | oui | oui | oui | oui |
| 🟢 | Version du navigateur et du moteur | oui | oui | oui | oui |
| ⬜ | Licences des bibliothèques utilisées | oui | oui | oui | oui |
| 🟢 | Didacticiel à la première ouverture | oui | oui | oui | oui |
| 🟢 | Didacticiel à revoir quand on veut |  |  |  |  |
| 🟢 | Didacticiel avec choix du moteur, du style et de la protection | oui | oui | oui | oui |
| ⬜ | Autorisations du téléphone expliquées une par une | oui | oui | oui | oui |
| 🟢 | Français et anglais | oui | oui | oui | oui |
| ⬜ | Autres langues | oui | oui | oui | oui |
| ⬜ | Aide consultable sans connexion | oui | oui | oui | oui |
| ⬜ | Réglages par site réunis au même endroit | oui | oui | oui | oui |
| ⬜ | Fonctions à l'essai à activer | oui | oui |  |  |
| ⬜ | Réglages avancés du moteur |  |  | en partie |  |

## Synchronisation et transfert (0 sur 10)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Favoris, onglets et mots de passe sur plusieurs appareils | oui | oui | oui | oui |
| ⬜ | Données chiffrées de bout en bout |  |  | oui | oui |
| ⬜ | Synchronisation sans compte, d'appareil à appareil |  |  |  |  |
| ⬜ | Synchronisation par son propre dossier ou serveur |  |  |  |  |
| ⬜ | Onglets des autres appareils | oui | oui | oui | oui |
| ⬜ | Envoyer un onglet à un autre appareil | oui | oui | oui | oui |
| ⬜ | Importer les favoris d'un autre navigateur | oui | oui | oui | oui |
| ⬜ | Importer les mots de passe d'un autre navigateur | oui | oui | oui | oui |
| ⬜ | Tout exporter | oui | oui | oui | oui |
| ⬜ | Copie de sauvegarde chiffrée |  |  |  |  |

## Mises à jour (9 sur 11)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Recherche d'une nouvelle version dans l'application | oui | oui | oui | oui |
| 🟢 | Téléchargement et installation depuis l'application |  |  |  |  |
| 🟢 | Empreinte et signature vérifiées avant l'installation |  |  |  |  |
| 🟢 | Nouveautés de chaque version | oui | oui | oui | oui |
| 🟢 | Choix entre bêta et version finie | oui | oui | oui | oui |
| ⬜ | Retour à une version d'avant |  |  |  |  |
| ⬜ | Mise à jour en Wi-Fi seulement | oui | oui | oui | oui |
| 🟢 | Versions publiées au grand jour sur GitHub |  |  |  |  |
| 🟢 | APK construit par GitHub Actions, sans ordinateur privé |  |  |  |  |
| 🟢 | APK signé, toujours avec la même clé | oui | oui | oui | oui |
| 🟢 | APK universel et APK léger |  |  |  |  |

## Vitesse, batterie et mémoire (2 sur 14)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Dessin des pages par la carte graphique | oui | oui | oui | oui |
| ⬜ | Vidéos décodées par la puce | oui | oui | oui | oui |
| ⬜ | Démarrage en moins d'une seconde | oui | oui | oui | oui |
| 🟢 | Onglets cachés mis au ralenti | oui | oui | oui | oui |
| ⬜ | Onglets cachés mis en sommeil | oui | oui | oui | oui |
| ⬜ | Page précédente rouverte instantanément | oui | oui | oui | oui |
| ⬜ | Mode économie d'énergie | oui | oui |  |  |
| ⬜ | Mode économie de mémoire | oui | oui |  |  |
| ⬜ | Mise en page sur plusieurs cœurs | oui | oui | oui | oui |
| ⬜ | Consommation de chaque onglet |  |  |  |  |
| ⬜ | Mesure de la vitesse intégrée |  |  |  |  |
| ⬜ | Poids de chaque page et données économisées |  |  |  |  |
| ⬜ | APK plus petit | oui | oui | oui | oui |
| 🟢 | Fréquence d'affichage suivie par les pages | oui | oui | oui | oui |

## Outils pour développeurs (1 sur 13)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Code source | oui | oui | oui | oui |
| 🔧 | Inspecteur d'éléments | en partie | en partie | en partie | en partie |
| 🔧 | Console | en partie | en partie | en partie | en partie |
| 🔧 | Requêtes réseau | en partie | en partie | en partie | en partie |
| ⬜ | Débogage depuis un ordinateur | en partie | en partie | en partie | en partie |
| ⬜ | Inspecteur utilisable sur le téléphone même |  |  |  |  |
| ⬜ | Cookies et stockage modifiables | en partie | en partie | en partie | en partie |
| ⬜ | Identification du navigateur au choix |  |  |  |  |
| ⬜ | Taille d'écran simulée |  |  |  |  |
| ⬜ | Mesure de performance d'une page |  |  |  |  |
| ⬜ | En-têtes de la réponse |  |  |  |  |
| ⬜ | Scripts lancés depuis la barre |  |  |  |  |
| ⬜ | Favoris contenant un script (bookmarklets) | oui | oui | oui | oui |

## Comptes et profils (0 sur 8)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Deux comptes d'un même site ouverts côte à côte |  |  |  |  |
| ⬜ | Identité différente pour un onglet |  |  | en partie |  |
| ⬜ | Profils séparés : favoris, historique, connexions | oui | oui | en partie | oui |
| ⬜ | Couleur de chaque identité |  |  |  |  |
| ⬜ | Profil par moment : travail, maison |  |  |  | oui |
| ⬜ | Profil enfant, sites choisis par les parents |  |  |  |  |
| ⬜ | Profil invité effacé à la fin |  |  |  |  |
| ⬜ | Profil fermé par empreinte |  |  |  |  |

## Tablettes, pliables et grands écrans (1 sur 8)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| 🟢 | Interface qui s'adapte à la largeur | oui | oui | oui | oui |
| ⬜ | Bande d'onglets | oui | oui | oui | oui |
| ⬜ | Onglets sur le côté |  | oui |  |  |
| ⬜ | Panneau des favoris à côté de la page | oui | oui | oui | oui |
| ⬜ | Pliable ouvert en deux volets | oui | oui | oui | oui |
| ⬜ | Mode ordinateur d'Android avec clavier et souris | oui | oui | oui | oui |
| ⬜ | Fenêtres redimensionnables | oui | oui | oui | oui |
| ⬜ | Mode paysage soigné | oui | oui | oui | oui |

## Idées propres à ce navigateur (0 sur 17)

| | Fonction | Chrome | Edge | Firefox | Safari |
|---|---|---|---|---|---|
| ⬜ | Onglet à plus tard : il revient à l'heure choisie |  |  |  |  |
| ⬜ | Bouton panique : tout disparaît d'un geste |  |  |  |  |
| ⬜ | Carte d'identité d'un site : pays, âge, traqueurs, certificat |  |  |  |  |
| ⬜ | Résumé d'une page fait sur le téléphone |  |  |  |  |
| ⬜ | Comparaison de deux versions d'une page |  |  |  |  |
| ⬜ | Suivi d'un prix ou d'un texte sur une page |  |  |  |  |
| ⬜ | Mémoire de ce qui a été tapé, retrouvée après un plantage |  |  |  |  |
| ⬜ | Extrait de page gardé avec sa source |  |  |  |  |
| ⬜ | Journal de navigation relu comme un carnet |  |  |  |  |
| ⬜ | Ambiance sonore pour lire |  |  |  |  |
| ⬜ | Minuteur par site pour ne pas y rester |  |  |  |  |
| ⬜ | Pages lentes signalées, avec la cause |  |  |  |  |
| ⬜ | Lien vérifié avant d'être ouvert |  |  |  |  |
| ⬜ | Presse-papiers à plusieurs cases |  |  |  |  |
| ⬜ | Traduction côte à côte avec l'original |  |  |  |  |
| ⬜ | Navigation à deux, sur deux téléphones proches |  |  |  |  |
| ⬜ | Mode avion : tout ce qui a été gardé, au même endroit |  |  |  |  |
