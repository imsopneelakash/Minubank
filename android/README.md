# MinuBank Android (APK)

Thin Kotlin WebView wrapper around the live web app
(`https://imsopneelakash.github.io/Minubank/`), so the APK and the web
version update together — web upgrades need no reinstall.

- Package: `com.akashrahman.minubank`, app name **MinuBank**, cat launcher icon
- Back button navigates the WebView; offline shows a retry page
- JSON backup saves to Downloads through the `MinuBankAndroid.saveBackup` bridge
- Native Google Sign-In (Credential Manager): the page calls
  `MinuBankAndroid.signInWithGoogle()` and receives a Google ID token via
  `window.__minubankGoogleIdToken(token)`, then signs in to Firebase with it

## Firebase console values needed (owner-supplied)

| Value | Where it comes from | Where it goes |
|---|---|---|
| `google-services.json` | Firebase console → Project settings → Your apps → Android app (`com.akashrahman.minubank`) → Download | `android/app/google-services.json` (plugin applies automatically when present) |
| SHA-1 fingerprint | Of the **debug keystore** used by CI (see below); add it in Firebase console → Android app → Add fingerprint | Firebase console only — required or native Google Sign-In fails |
| Web client ID | Firebase console → Authentication → Sign-in method → Google → Web SDK configuration, or the `client_type: 3` entry inside `google-services.json` | `android/app/src/main/res/values/strings.xml` → `google_web_client_id` (replace `REPLACE_ME_WEB_CLIENT_ID`) |
| Web config (`apiKey`, `appId`, …) | Firebase console → Project settings → Your apps → Web app | `firebaseConfig` placeholder at the top of the auth script in `index.html` |

## Signing

Debug signing, kept stable across CI builds by `build-apk.yml`: it
restores `~/.android/debug.keystore` from the
`MINUBANK_DEBUG_KEYSTORE_BASE64` repository secret when set, otherwise
from the Actions cache. The keystore is never committed to the repo.
Because the same key signs every build, updates install in place.

To get the SHA-1 for Firebase: run the workflow once, or generate the
keystore locally with the standard debug credentials and read it with
`keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android`.

Before any public/Play Store distribution, switch to a proper release
keystore kept outside the repo (CI secrets) and register its SHA-1 too.
