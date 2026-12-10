# Vault

An Android app for keeping important documents (IDs, bank and card papers, certificates, offer letters, payslips) encrypted on your phone, with an optional backup to your own Telegram account.

- **Encrypted on the phone.** Every file, note and the document list are sealed with AES-256-GCM, unlocked by your vault password or fingerprint.
- **Recovery key.** A 24-character key that opens your vault if you forget the password. Nobody else, not even the app's maker, can reset it.
- **Telegram backup and restore.** Encrypted copies go to a private channel in your own Telegram account. A new phone can restore everything from there. Shows what's backed up, uploading, or only in the cloud.
- **Folders and subfolders.** Five to start with (IDs, Bank & cards, Education, Work, Other), nested as deep as you like (for example Work › Bosch › Payslips), shown as colour folders with a file count, all visible at once.
- **Scan documents** with the camera: edge detection, cropping and several pages in one PDF.
- **Any file type.** PDFs and photos open in a full-screen viewer with pinch-to-zoom. Other files open in an app of your choice.
- **Notes.** A note on any document, or a note on its own.
- **Wallet.** IDs and bank cards drawn like the real thing (chip, network logo, valid thru), each in its own colour. Tap one to swipe through your cards, copy the number, or view the front and back.
- **Add card.** Card name, credit or debit, number (network detected automatically, or pick it), name on card, valid thru, CVV (shown only after your fingerprint), card colour, and optional front and back photos or a PDF. Cards go to Bank & cards › Cards.
- **Expiry reminders.** A notification 30 days, 7 days and on the day a passport, licence or card expires, plus an "Expiring soon" list.
- **Locks itself** as soon as you leave the app (or after 1 or 5 minutes), blocks screenshots, and works with your password manager's autofill.

No ads, no accounts, no tracking.

## Screenshots

| Wallet | Card details | Home | Subfolders |
|---|---|---|---|
| <img src="appdrop/screenshots/01-wallet.png" width="200"> | <img src="appdrop/screenshots/02-wallet-card.png" width="200"> | <img src="appdrop/screenshots/03-home.png" width="200"> | <img src="appdrop/screenshots/04-subfolders.png" width="200"> |
| Document | Viewer | Due | Lock |
| <img src="appdrop/screenshots/05-document.png" width="200"> | <img src="appdrop/screenshots/06-viewer.png" width="200"> | <img src="appdrop/screenshots/07-due.png" width="200"> | <img src="appdrop/screenshots/08-lock.png" width="200"> |
| Add card | | | |
| <img src="appdrop/screenshots/09-add-card.png" width="200"> | | | |

## Install

Get it from [AppDrop](https://appdrop-store.vercel.app/apps/vault) (updates itself), or download the latest `Vault-X.Y.Z.apk` from [Releases](../../releases). Android 10 or newer.

## Build

```bash
export ANDROID_HOME=~/android-sdk
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/
scripts/release.sh X.Y.Z "notes" # bump, build signed APK, tag vX.Y.Z, push, publish a GitHub Release
```

The release key is kept outside the repo (`~/.config/vault/release.jks`, `VAULT_*` in `~/.gradle/gradle.properties`). Never change it or the `applicationId` (`com.vault.docs`): phones would refuse updates.
