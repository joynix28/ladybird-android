# Accessibilité

Lagon doit servir à tout le monde, y compris sans voir l’écran, sans geste précis ou sans supporter les animations.

## Ce qui est prévu pour ça

| Besoin | Réponse |
|---|---|
| Lecteur d’écran | Les écrans et le contenu des pages sont décrits à TalkBack : titres, liens, boutons, champs, images avec leur texte |
| Écouter plutôt que lire | *Écouter* dans le menu lit la page à voix haute, avec les voix du téléphone |
| Texte plus grand | Zoom de 50 à 200 % pour tous les sites, et taille du texte d’Android respectée par les écrans |
| Lire plus facilement | Mode lecture avec police Atkinson Hyperlegible, liens soulignés, texte espacé, police du téléphone partout |
| Boutons plus grands | Trois tailles, icônes seules, noms seuls ou les deux |
| Pas d’animations | L’eau s’arrête quand Android coupe les animations. Un réglage les coupe aussi sur les sites |
| Contraste | Thème clair, sombre ou noir ; chaque couleur est vérifiée par un essai (`PalettesTest`) |

Ces réglages sont dans *Réglages → Accessibilité* et *Réglages → Personnaliser*.

## Ce qui manque

- Personne n’a encore passé Lagon en revue avec TalkBack du début à la fin.
- La navigation au clavier dans les pages n’a pas été essayée sur tablette.
- Le défilement automatique n’existe pas.

Un obstacle se signale comme un [problème ordinaire](CONTRIBUTING.md#signaler-un-problème), en nommant le lecteur d’écran ou le réglage
d’Android utilisé.
