# Release on Google Play

## 1. Before the first upload
- **Package name.** `com.obsidiangambit.chess`. It can never change after the first upload.
- **Match server.** Online matches use free public servers meant for tests. Set own ones in `OnlineLink.kt`.

## 2. The private key
Make it on your own computer and never send it to anybody, no AI included:

    keytool -genkeypair -v -keystore release.jks -alias obsidian -keyalg RSA -keysize 4096 -validity 10000

Without a computer the same works on a phone in Termux: `pkg install openjdk-17`, then the command above, then `base64 -w0 release.jks`.

Keep two copies of the file and the password in safe places. Then, in the repository: Settings, Secrets and variables, Actions, New repository secret:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | output of `base64 -w0 release.jks` |
| `RELEASE_STORE_PASSWORD` | password of the file |
| `RELEASE_KEY_ALIAS` | `obsidian` |
| `RELEASE_KEY_PASSWORD` | password of the key |

## 3. The bundle
Actions, "Store build", Run workflow. The button appears when `release.yml` is on `main`. Until then a tag does the same: Releases, Draft a new release, tag `store-1` on the branch `claude/stability-engine`. The result `store-bundle` contains the `.aab` file for Play Console. The version number grows with every run.

## 4. Play Console
1. Create the app with the texts and pictures in `docs/store`.
2. Enter the public address of `web/privacy.html`, and that of `web/delete-account.html` in the data deletion questions.
3. A new personal account needs a closed test with at least 12 testers for 14 days in a row before the game can go public.
4. Apply for production access.
