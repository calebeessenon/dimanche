# Compiler et signer

## Sur un ordinateur

Il faut un JDK 17 ou plus récent et le SDK Android 35 (Android Studio l'installe).

```bash
cd my-english-coach-ai
echo "sdk.dir=/chemin/vers/Android/Sdk" > local.properties
./gradlew :app:testDebugUnitTest      # tests et captures dans app/build/screenshots
./gradlew :app:assembleDebug          # APK de débogage, installable à côté de la version finale
```

## APK Release signée

Crée la clé une seule fois et garde-la : sans elle, impossible de mettre à jour l'application installée.

```bash
keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias coach \
  -keyalg RSA -keysize 4096 -validity 10950
```

Crée ensuite `keystore.properties` à côté de `settings.gradle.kts` :

```properties
storeFile=release.jks
storePassword=...
keyAlias=coach
keyPassword=...
```

```bash
./gradlew :app:assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

Ces deux fichiers sont ignorés par Git. Ne les publie jamais : ce dépôt est public.

## GitHub Actions

Le workflow `.github/workflows/my-english-coach-ai.yml` lance les tests et produit une APK de débogage à chaque modification. Pour obtenir aussi l'APK Release signée, ajoute ces secrets dans **Settings > Secrets and variables > Actions** :

| Secret | Valeur |
|---|---|
| `KEYSTORE_BASE64` | résultat de `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | mot de passe du fichier |
| `KEY_ALIAS` | `coach` |
| `KEY_PASSWORD` | mot de passe de la clé |

L'APK se télécharge en bas de la page de l'exécution, rubrique **Artifacts**.

## Publier une nouvelle version

1. Décris les changements dans `CHANGELOG.md`, sous une rubrique `## 1.1.0`.
2. Lance `tools/version.sh 1.1.0` : il met à jour le nom et le numéro interne de version.
3. Enregistre, crée le tag et envoie :

```bash
git commit -am "Version 1.1.0"
git tag -a v1.1.0 -m "Version 1.1.0"
git push origin HEAD v1.1.0
```

Sans ligne de commande, tu peux créer le tag sur le site : **Releases > Draft a new release**, choisis le tag `v1.1.0` et la branche, puis **Publish release**. L'APK s'y ajoute toute seule après quelques minutes.

GitHub Actions lance les tests, signe l'APK et la publie dans **Releases**. Les secrets de signature ci-dessus sont nécessaires. L'APK la plus récente est toujours à cette adresse :

https://github.com/calebeessenon/dimanche/releases/latest/download/MyEnglishCoachAI.apk

Numérotation : `1.0.1` pour une correction, `1.1.0` pour une nouveauté, `2.0.0` pour un grand changement.
