# Vault

An Android app for keeping important documents: government IDs, bank passbooks, credit cards, certificates, EPFO and loan papers, rental agreements, passport photos.

- **Encrypted on the phone.** Every file and the list of documents are sealed with AES-256-GCM. The key is unlocked by your vault password (PBKDF2-SHA256) or your fingerprint. If you forget the password, the documents can't be opened.
- **Wallet:** pin key IDs and cards as stacked cards; tap to see the full number and copy it.
- **Folders:** nine to start with (Government IDs, Bank & passbooks, Credit cards, Education, EPFO, Loans, Rent & property, Photos, Other). Add, rename, recolour, reorder or delete your own.
- **Due:** passport, licence, agreements and cards with an expiry date, soonest first.
- **Share or save a copy** of any document; the original stays sealed.
- Locks itself after a minute in the background, blocks screenshots, and is excluded from Android backup.

Storage is on the phone for now. Sync through your own Telegram account is planned.

## Install

Download the latest `Vault-X.Y.Z.apk` from [Releases](../../releases) on your phone and open it. Android 10 or newer.

## Build

```bash
export ANDROID_HOME=~/android-sdk
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/
scripts/release.sh X.Y.Z "notes" # bump, build signed APK, tag vX.Y.Z, push, publish a GitHub Release
```

The release key is kept outside the repo (`~/.config/vault/release.jks`, `VAULT_*` in `~/.gradle/gradle.properties`). Never change it or the `applicationId` (`com.vault.docs`): phones would refuse updates.
