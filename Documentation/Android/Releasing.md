# Publier une version

## La clé de signature

Android n’accepte une mise à jour que si elle est signée par la **même clé** que la version installée. Changer de clé oblige à
désinstaller l’application, ce qui efface ses données.

Sans clé, comme dans un *fork* tout neuf, les APK sont signés avec `UI/Android/signing/test.keystore`. Cette clé est **publique** : elle
convient pour essayer, pas pour diffuser, car n’importe qui peut signer une « mise à jour » avec elle.

La vraie clé tient dans un seul secret du dépôt, `ANDROID_SIGNING_KEY` : le mot de passe du fichier sur une première ligne, puis
le fichier, le tout en base64. Il s’ajoute sur GitHub, dans *Settings → Secrets and variables → Actions → New repository
secret*. Une fois là, GitHub Actions s’en sert tout seul, et plus personne ne peut le relire.

La clé en service a été créée le 1er janvier 2027 et remise au propriétaire, qui a ajouté le secret le même jour. Empreinte du
certificat (SHA-256) :
`A5:50:82:90:4D:E2:9D:86:C4:E8:83:84:E8:3F:09:76:7F:87:9F:AE:26:93:1F:79:D1:BA:7B:CF:5F:5F:4B:C3`.

Pour en créer une autre :

```bash
openssl rand -hex 24 > password
keytool -genkeypair -keystore release.keystore -alias release -keyalg RSA -keysize 4096 -validity 12000 \
    -dname "CN=Lagon" -storepass:file password
cat password release.keystore | base64 -w0 > signing-key.txt
```

Le fichier est à garder en lieu sûr, à deux endroits : sans lui, plus aucune mise à jour n’est possible. Il ne doit jamais être
envoyé dans le dépôt.

## Publier

Le numéro affiché par l’application vient de `UI/Android/version.txt` : `beta-15` s’affiche « bêta 15 », `1.0.0` s’affiche « 1.0.0 ». Le
changer est le premier geste d’une nouvelle version. Le numéro interne (`versionCode`) est celui du passage de GitHub Actions, qui
augmente toujours.

Le propriétaire publie lui-même, sur GitHub, dans *Releases → Draft a new release* (branche `android`). Le workflow *Android release*
ajoute ensuite les derniers APK de la branche, en une minute environ.

| | Étiquette (*tag*) | Case *Set as a pre-release* |
|---|---|---|
| Bêta, pour essayer | `beta-15` | cochée |
| Version finie | `android-v1.0.0` | décochée |

Un lien peut remplir la page d’avance, il ne reste alors qu’à appuyer sur *Publish release* :
`https://github.com/joynix28/ladybird-android/releases/new?tag=beta-15&target=android&prerelease=1&title=Bêta+15`

Une IA qui travaille sur ce dépôt n’a en général pas le droit de publier : elle prépare ce lien et le donne au propriétaire. Elle lui
envoie aussi l’APK `arm64-v8a` directement, car les artefacts se téléchargent trop lentement chez lui.

Chaque version contient un APK par type d’appareil (`arm64-v8a` pour presque tous les téléphones), un APK pour tous (`universal`), et
`update.json`, écrit par `UI/Android/collect-apks.py`. Le navigateur lit ce dernier une fois par jour pour se mettre à jour
(`updates/`) : il n’accepte qu’un APK plus récent, signé avec la même clé et dont l’empreinte est la bonne.

## Les réglages survivent

Une mise à jour ne doit rien faire oublier. `SettingsOfOldVersionsTest` garde un échantillon de ce qu’enregistrait chaque version et
vérifie que la nouvelle relit tout. À chaque version publiée :

1. Ajouter l’échantillon de la version dans `UI/Android/app/src/test/resources/settings/`.
2. Ne jamais renommer ni retirer une clé de `SettingsRepository`. Pour changer un réglage de forme, lire l’ancienne clé et en déduire la
   nouvelle valeur.
3. Pour la base de données, augmenter sa version et écrire la migration (`data/Database.kt`).

## Avant de publier

- Les deux workflows sont au vert, et les images de `device-test-36` montrent de vraies pages.
- L’APK a été essayé sur un téléphone.
- [Security.md](Security.md), [Origins.md](Origins.md), [Features.md](Features.md) et [Status.md](Status.md) disent ce qui est vrai pour
  cette version.
