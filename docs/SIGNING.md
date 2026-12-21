# Signing & Release Guide

AeroFlow never commits release signing keys (`.jks`, `.keystore`), passwords, or `keystore.properties` files to Git.

## 1. Required Signing Variables

Both local builds and GitHub Actions CI read the same four configuration values from **environment variables** (preferred for CI) or **Gradle properties** (e.g., `~/.gradle/gradle.properties` or `-P` flags):

| Name | Description |
| --- | --- |
| `KEYSTORE_PATH` | Absolute path to the release `.jks` / `.keystore` file on disk |
| `KEYSTORE_PASSWORD` | Password protecting the keystore file |
| `KEY_ALIAS` | Alias name of the signing key inside the keystore |
| `KEY_PASSWORD` | Password protecting the private key entry |

If these variables are not provided, Gradle falls back cleanly to unsigned/debug signing for local development builds.

## 2. Generate a New Upload / Release Keystore

Run locally on a trusted machine (requires JDK `keytool`):

```bash
keytool -genkeypair \
  -v \
  -keystore aeroflow-release.jks \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -alias aeroflow
```

Store `aeroflow-release.jks` **outside** the repository directory (for example, in an encrypted vault or offline storage).

> **Warning:** If you lose your release keystore or passwords, you cannot ship updates under the same application ID to users who installed previously signed APKs.

## 3. Local Signed Build

Pass the credentials via environment variables (do **not** commit them to `local.properties` or `gradle.properties` inside the repo):

```bash
export KEYSTORE_PATH="$HOME/.secrets/aeroflow-release.jks"
export KEYSTORE_PASSWORD="..."
export KEY_ALIAS="aeroflow"
export KEY_PASSWORD="..."

./gradlew assembleRelease
```

Alternatively, place them in your user-global `~/.gradle/gradle.properties` (outside the Git working tree) or pass `-P` flags on the command line (avoid shell history exposure by prefixing commands with a space or using env vars).

## 4. GitHub Actions Secrets Setup

To sign release APKs in GitHub Actions without storing keystores in the repository:

1. Encode your keystore to Base64 without line wrapping:
   ```bash
   base64 -w 0 aeroflow-release.jks > keystore.b64
   ```
   Copy the contents of `keystore.b64`, then securely delete the temporary file:
   ```bash
   rm -f keystore.b64
   ```
2. In your GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:
   - `KEYSTORE_BASE64` — the single-line Base64 string of `aeroflow-release.jks`
   - `KEYSTORE_PASSWORD` — keystore password
   - `KEY_ALIAS` — key alias
   - `KEY_PASSWORD` — key password
3. In your workflow, decode the keystore to a temporary runner path (e.g., `$RUNNER_TEMP/aeroflow-release.jks`), export `KEYSTORE_PATH`, run `./gradlew assembleRelease`, and delete the decoded file in an `always()` cleanup step.

## 5. Safe Offline Backup & Hygiene

- Keep **at least two** encrypted offline backups of `aeroflow-release.jks` and its passwords (e.g., password manager + encrypted USB drive).
- Never commit any of the following (ensure they stay in `.gitignore`):
  - `*.jks`
  - `*.keystore`
  - `keystore.properties`
  - `*.b64`
  - `*.p12`
- Record the SHA-256 fingerprint of your public signing certificate in release notes so users can verify APK authenticity:
  ```bash
  keytool -list -v -keystore aeroflow-release.jks -alias aeroflow | grep "SHA256:"
  ```
- If a keystore is ever leaked or committed by accident, treat it as compromised: revoke/remove it from Git history, rotate to a new keystore, and notify users.
