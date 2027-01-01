# Publier une version

## La clé de signature

Android n'accepte une mise à jour que si elle est signée par la **même clé** que la version installée.

Tant qu'aucune clé n'est donnée, les APK sont signés avec `UI/Android/signing/test.keystore`. Cette clé est **publique** :
elle convient pour essayer, pas pour diffuser, car n'importe qui peut signer une « mise à jour » avec elle. Passer de la clé
d'essai à une vraie clé demande de désinstaller l'application une fois, ce qui efface ses données.

Pour créer la vraie clé, sur son ordinateur :

```bash
keytool -genkeypair -keystore release.keystore -alias release -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.keystore > release.keystore.txt
```

Puis, sur GitHub, dans *Settings → Secrets and variables → Actions → New repository secret* :

| Secret | Contenu |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | le contenu de `release.keystore.txt` |
| `ANDROID_KEYSTORE_PASSWORD` | le mot de passe du fichier |
| `ANDROID_KEY_ALIAS` | `release` |
| `ANDROID_KEY_PASSWORD` | le mot de passe de la clé |

`release.keystore` et ses mots de passe sont à garder en lieu sûr, à deux endroits : sans eux, plus aucune mise à jour n'est
possible. Ils ne doivent jamais être envoyés dans le dépôt, ni dans une conversation.

## La version

Une étiquette `android-v<version>` publie l'APK sur la page *Releases* :

```bash
git tag android-v0.2.0
git push origin android-v0.2.0
```

Le numéro interne (`versionCode`) est celui du passage de GitHub Actions, qui augmente toujours.

## Avant de publier

- Les deux workflows sont au vert, et les captures de `device-test-…` montrent de vraies pages.
- L'APK a été essayé sur un téléphone.
- [Security.md](Security.md) et [Status.md](Status.md) disent ce qui est vrai pour cette version.
