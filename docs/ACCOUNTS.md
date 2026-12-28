# Accounts

Players sign in with Google or Facebook, or play as a guest. `Accounts.kt` talks to Firebase over HTTPS, `SignIn.kt` opens the windows of Google and Facebook, `LoginActivity.kt` is the screen. Without `google-services.json` in the build there is no sign-in at all.

## Google
1. Firebase project with an Android app `com.obsidiangambit.chess` and the SHA-1 of the signing key. The test key has `92:EA:17:67:79:4F:5B:A5:40:8B:C3:F0:12:5E:A5:9F:4B:08:1C:2A`. The keys for the store come later: the upload key and the key that Play Console shows under App integrity.
2. Authentication, Sign-in method: switch on Google.
3. Firestore Database: create it in production mode, open Rules, paste `firestore.rules`, publish.
4. Download `google-services.json` after step 2 and put it in `app/src/main/assets/`.

## Facebook
1. An app at developers.facebook.com with Facebook Login. Android platform: package `com.obsidiangambit.chess`, class `com.chessheroz.offline.MainActivity`, key hash `kuoXZ3lPW6VAi8PwEl6ln0sIHCo=` for the test key.
2. Firebase, Authentication, Facebook: enter App ID and App secret. The secret belongs only there, never in the repository or in a chat.
3. Copy the redirect address that Firebase shows into the Facebook Login settings.
4. Create `app/facebook.properties` with two lines, `app_id=...` and `client_token=...` (Facebook: Settings, Advanced, Client token).
5. Ask for public access to `public_profile` and `email` and publish the Facebook app. Until then only its own testers can sign in.

## Weekly ranking
`Ranking.kt`, `RankingActivity.kt` and the `weeks` part of `firestore.rules`. Publish the new rules once (Firestore, Rules, paste, Publish); until then the page says that the ranking is not switched on.

- One document for each player and week, `weeks/{Monday in days since 1970}/scores/{uid}`. A new week starts by itself.
- The rules refuse results of other players, of other weeks, points that do not fit the wins, and more than one match in 20 seconds. The phone still reports its own results, so a changed app can cheat within these limits. Prizes are crowns only; do not give anything of value without checking matches on a server.
- Offensive name: look into the collection `reports`, then delete the line in `weeks`.
- Opening the page reads up to 30 documents.

## Web pages
`web/` holds the privacy policy and the page for deleting accounts, which Google Play asks for. `firebase deploy` puts them and the rules online.
