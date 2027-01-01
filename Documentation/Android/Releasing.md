# Publier une version

## La clé de signature

Android n'accepte une mise à jour que si elle est signée par la **même clé** que la version installée.

Tant qu'aucune clé n'est donnée, les APK sont signés avec `UI/Android/signing/test.keystore`. Cette clé est **publique** :
elle convient pour essayer, pas pour diffuser, car n'importe qui peut signer une « mise à jour » avec elle. Passer de la clé
d'essai à une vraie clé demande de désinstaller l'application une fois, ce qui efface ses données.

La vraie clé tient dans un seul secret du dépôt, `ANDROID_SIGNING_KEY` : le mot de passe du fichier sur une première ligne, puis
le fichier, le tout en base64. Il s'ajoute sur GitHub, dans *Settings → Secrets and variables → Actions → New repository
secret*. Une fois là, GitHub Actions s'en sert tout seul, et plus personne ne peut le relire.

Une première clé a été créée le 1er janvier 2027 et remise au propriétaire, qui doit encore ajouter ce secret. Empreinte du
certificat (SHA-256) :
`A5:50:82:90:4D:E2:9D:86:C4:E8:83:84:E8:3F:09:76:7F:87:9F:AE:26:93:1F:79:D1:BA:7B:CF:5F:5F:4B:C3`.

Pour en créer une autre :

```bash
openssl rand -hex 24 > password
keytool -genkeypair -keystore release.keystore -alias release -keyalg RSA -keysize 4096 -validity 12000 \
    -dname "CN=ladybird-android" -storepass:file password
cat password release.keystore | base64 -w0 > signing-key.txt
```

Le fichier est à garder en lieu sûr, à deux endroits : sans lui, plus aucune mise à jour n'est possible. Il ne doit jamais être
envoyé dans le dépôt.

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
