# Kart-Eşleşme — Release 1.4

This repository does not store signing keys. Debug builds are not distributed as release artifacts.

For direct APK distribution, configure repository Actions secrets:
- KART_KEYSTORE_BASE64: base64 of your existing private release keystore (or a newly generated owner-held release keystore).
- KART_STORE_PASSWORD
- KART_KEY_ALIAS
- KART_KEY_PASSWORD

Use the same private signing key for every future direct APK update. Never commit the keystore or passwords. Run the Release workflow. The signed APK and AAB are emitted only when all credentials are present. With no credentials, the release AAB is unsigned and intended only for Play Console Internal app sharing, which re-signs test builds. For normal Play test tracks or production, use a signed upload AAB and Play App Signing.

Developer identity verification and Play Protect review are performed by Google, not by Gradle. Release signing alone does not guarantee that a warning is lifted. See https://developers.google.com/android/play-protect/warning-dev-guidance and https://support.google.com/googleplay/android-developer/answer/2992033 .

If updating an installation signed by a different certificate, Android rejects the update. Back up existing saved records before removing an older installation; uninstalling may delete local data. Do not disable device security protections.
