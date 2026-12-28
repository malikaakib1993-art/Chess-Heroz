# Release on Google Play

## 1. Before the first upload
- **Package name.** It is `com.chessheroz.offline` now and can never change after the first upload. It contains the name of another game, so choose an own one first (`applicationId` in `app/build.gradle.kts`, `APP` in `scripts/`).
- **Match server.** Online matches use free public servers meant for tests. Set own ones in `OnlineLink.kt`.

## 2. The private key
Make it on your own computer and never send it to anybody, no AI included:

    keytool -genkeypair -v -keystore release.jks -alias obsidian -keyalg RSA -keysize 4096 -validity 10000

Keep two copies of the file and the password in safe places. Then, in the repository: Settings, Secrets and variables, Actions, New repository secret:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | output of `base64 -w0 release.jks` |
| `RELEASE_STORE_PASSWORD` | password of the file |
| `RELEASE_KEY_ALIAS` | `obsidian` |
| `RELEASE_KEY_PASSWORD` | password of the key |

## 3. The bundle
Actions, "Store build", Run workflow. The button appears when `release.yml` is on `main`. The result `store-bundle` contains the `.aab` file for Play Console. The version number grows with every run.

## 4. Play Console
1. Create the app with the texts and pictures in `docs/store`.
2. Host `docs/privacy.html` at a public address (GitHub Pages works) and enter it.
3. A new personal account needs a closed test with at least 12 testers for 14 days in a row before the game can go public.
4. Apply for production access.
