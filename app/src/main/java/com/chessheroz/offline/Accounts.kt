package com.chessheroz.offline

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Addresses and keys of the Firebase project, read from google-services.json. None of them is secret. */
internal class AccountConfig(val project: String, val apiKey: String, val googleClient: String, emulator: String = "") {
    /** With an emulator address, which only the test build has, sign-in uses made-up people. */
    val testing = emulator.isNotEmpty()
    val identity = if (testing) "http://$emulator:9099/identitytoolkit.googleapis.com" else "https://identitytoolkit.googleapis.com"
    val tokens = if (testing) "http://$emulator:9099/securetoken.googleapis.com" else "https://securetoken.googleapis.com"
    val store = if (testing) "http://$emulator:8080" else "https://firestore.googleapis.com"

    companion object {
        fun parse(text: String, packageName: String): AccountConfig? = try {
            val root = JSONObject(text)
            val clients = root.getJSONArray("client")
            val client = (0 until clients.length()).map { clients.getJSONObject(it) }
                .first { it.getJSONObject("client_info").getJSONObject("android_client_info").getString("package_name") == packageName }
            val oauth = client.optJSONArray("oauth_client") ?: JSONArray()
            // Type 3 is the "web" client, for which Google issues the proof of identity.
            val web = (0 until oauth.length()).map { oauth.getJSONObject(it) }.firstOrNull { it.optInt("client_type") == 3 }?.getString("client_id").orEmpty()
            AccountConfig(root.getJSONObject("project_info").getString("project_id"), client.getJSONArray("api_key").getJSONObject(0).getString("current_key"), web, root.optString("emulator"))
        } catch (_: JSONException) { null } catch (_: NoSuchElementException) { null }
    }
}

internal enum class Provider(val id: String, val title: String) { GOOGLE("google.com", "Google"), FACEBOOK("facebook.com", "Facebook") }

/** Somebody who is signed in; [refresh] fetches new short-lived tokens. */
internal data class Session(val uid: String, val refresh: String, val provider: String, val name: String)

/** The server said no; [code] is its reason. */
internal class AccountException(val code: String) : IOException(code)

/** What a player keeps in the account. Engines are not part of it: their code never leaves the phone. */
internal data class Progress(val name: String = "", val record: Record = Record(), val crowns: Int = 0, val openings: Set<String> = emptySet(),
                             val boards: Set<Int> = emptySet(), val beaten: Map<String, Int> = emptyMap(), val saved: Long = 0L) {
    fun json(): String = JSONObject().put("name", name).put("record", record.save()).put("crowns", crowns).put("openings", JSONArray(openings.sorted()))
        .put("boards", JSONArray(boards.sorted())).put("beaten", JSONObject(beaten.toSortedMap() as Map<*, *>)).toString()

    private fun games(r: Record) = r.wins + r.draws + r.losses

    /** Joins this phone's progress with the one in the account. [same]: this phone belonged to the account already. */
    fun join(cloud: Progress, same: Boolean): Progress {
        val newer = if (same && saved > cloud.saved) this else cloud
        return Progress(
            name = newer.name.ifEmpty { if (newer === this) cloud.name else name },
            record = if (games(record) > games(cloud.record)) record else cloud.record,
            // Crowns can be spent, so the newer number counts; a guest who signs in keeps the higher one.
            crowns = if (same) newer.crowns else maxOf(crowns, cloud.crowns),
            openings = openings + cloud.openings, boards = boards + cloud.boards,
            beaten = (beaten.keys + cloud.beaten.keys).associateWith { maxOf(beaten[it] ?: 0, cloud.beaten[it] ?: 0) },
            saved = maxOf(saved, cloud.saved))
    }

    companion object {
        fun parse(text: String, saved: Long): Progress = try {
            val o = JSONObject(text)
            fun list(name: String) = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.get(it) } }.orEmpty()
            val won = o.optJSONObject("beaten") ?: JSONObject()
            Progress(o.optString("name").take(14), Record.load(o.optString("record")), o.optInt("crowns").coerceIn(0, 1_000_000), list("openings").map { it.toString() }.toSet(),
                list("boards").mapNotNull { it.toString().toIntOrNull() }.toSet(), won.keys().asSequence().associateWith { won.optInt(it).coerceAtLeast(0) }, saved)
        } catch (_: JSONException) { Progress(saved = saved) }

        fun read(p: SharedPreferences, saved: Long) = Progress(p.getString("arena_name", "").orEmpty(), Record.load(p.getString("arena_YOU", "").orEmpty()), p.getInt("crowns", 0),
            p.getString("unlocked_openings", "").orEmpty().split("|").filter { it.isNotEmpty() }.toSet(), p.getString("owned_boards", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet(),
            p.all.filter { (key, value) -> key.startsWith(BEATEN) && value is Int }.map { (key, value) -> key.removePrefix(BEATEN) to value as Int }.toMap(), saved)

        /** Removes one player's progress, for the next one on this phone; settings and engines stay. */
        fun clear(p: SharedPreferences) {
            val edit = p.edit()
            listOf("arena_name", "arena_YOU", "crowns", "unlocked_openings", "owned_boards", "board_theme", "saved_game", "saved_seats", "tournament").forEach { edit.remove(it) }
            p.all.keys.filter { it.startsWith("beaten_") }.forEach { edit.remove(it) }
            edit.apply()
        }

        private const val BEATEN = "beaten_YOU_"
    }

    fun write(p: SharedPreferences) {
        val edit = p.edit().putString("arena_YOU", record.save()).putInt("crowns", crowns).putString("unlocked_openings", openings.joinToString("|"))
        if (name.isNotEmpty()) edit.putString("arena_name", name)
        if (boards.isNotEmpty()) edit.putString("owned_boards", boards.sorted().joinToString(","))
        beaten.forEach { (rival, wins) -> edit.putInt(BEATEN + rival, wins) }
        edit.apply()
    }
}

/** Talks to Firebase over plain HTTPS. Every call waits for the answer, so never on the main thread. */
internal class AccountServer(private val config: AccountConfig) {
    private fun call(method: String, address: String, body: String? = null, type: String = "application/json", token: String? = null): JSONObject {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.requestMethod = method
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", type); c.outputStream.use { it.write(body.toByteArray()) } }
            val good = c.responseCode in 200..299
            val text = (if (good) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val answer = try { JSONObject(text.ifBlank { "{}" }) } catch (_: JSONException) { JSONObject() }
            if (good) return answer
            val error = answer.optJSONObject("error")
            throw AccountException(error?.optString("status").orEmpty().ifEmpty { error?.optString("message").orEmpty() }.ifEmpty { answer.optString("error", "HTTP ${c.responseCode}") }.let { status ->
                // The reason for a refused sign-in is in the message, for a refused document in the status.
                error?.optString("message").orEmpty().substringBefore(" ").takeIf { it.matches(Regex("[A-Z_]{6,}")) } ?: status })
        } finally { c.disconnect() }
    }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

    /** Signs in with the proof of Google (an identity token) or Facebook (an access token); makes the account at the first time. */
    fun signIn(provider: Provider, proof: String): Session {
        val kind = if (provider == Provider.GOOGLE) "id_token" else "access_token"
        val answer = call("POST", "${config.identity}/v1/accounts:signInWithIdp?key=${encode(config.apiKey)}",
            JSONObject().put("postBody", "$kind=${encode(proof)}&providerId=${provider.id}").put("requestUri", "http://localhost").put("returnSecureToken", true).toString())
        if (answer.optBoolean("needConfirmation") || answer.optString("refreshToken").isEmpty()) throw AccountException("OTHER_PROVIDER")
        return Session(answer.getString("localId"), answer.getString("refreshToken"), provider.title, answer.optString("displayName"))
    }

    private fun token(session: Session): String =
        call("POST", "${config.tokens}/v1/token?key=${encode(config.apiKey)}", "grant_type=refresh_token&refresh_token=${encode(session.refresh)}", "application/x-www-form-urlencoded").getString("id_token")

    private val documents = "projects/${config.project}/databases/(default)/documents"
    private fun document(session: Session) = "${config.store}/v1/$documents/players/${session.uid}"

    private fun load(session: Session, token: String): Progress? = try {
        val fields = call("GET", document(session), token = token).getJSONObject("fields")
        Progress.parse(fields.getJSONObject("data").getString("stringValue"), fields.getJSONObject("saved").getString("integerValue").toLong())
    } catch (e: AccountException) { if (e.code == "NOT_FOUND") null else throw e }

    private fun store(session: Session, token: String, progress: Progress) {
        val fields = JSONObject().put("data", JSONObject().put("stringValue", progress.json())).put("saved", JSONObject().put("integerValue", progress.saved.toString()))
        val write = JSONObject().put("update", JSONObject().put("name", "$documents/players/${session.uid}").put("fields", fields))
        call("POST", "${config.store}/v1/$documents:commit", JSONObject().put("writes", JSONArray().put(write)).toString(), token = token)
    }

    /** Joins [local] with the account, stores the result there and gives it back. */
    fun sync(session: Session, local: Progress, same: Boolean): Progress {
        val token = token(session)
        val cloud = load(session, token)
        val joined = if (cloud == null) local else local.join(cloud, same)
        if (cloud == null || joined.json() != cloud.json()) store(session, token, joined)
        return joined
    }

    /** Deletes the progress and then the account itself. */
    fun delete(session: Session) {
        val token = token(session)
        call("DELETE", document(session), token = token)
        call("POST", "${config.identity}/v1/accounts:delete?key=${encode(config.apiKey)}", JSONObject().put("idToken", token).toString())
    }
}

/** The account of this phone. Without google-services.json in the build there are no accounts and everybody is a guest. */
internal object Account {
    private const val TAG = "Account"
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var read = false
    private var known: AccountConfig? = null

    fun config(context: Context): AccountConfig? {
        if (!read) {
            read = true
            known = try { AccountConfig.parse(context.assets.open("google-services.json").bufferedReader().use { it.readText() }, context.packageName) } catch (_: IOException) { null }
        }
        return known
    }

    /** Kept apart from the game's own file, so that no backup carries it to another phone. */
    private fun own(context: Context) = context.applicationContext.getSharedPreferences("account", Context.MODE_PRIVATE)
    private fun game(context: Context) = context.applicationContext.getSharedPreferences("chess_heroz_preferences", Context.MODE_PRIVATE)

    fun session(context: Context): Session? = own(context).run {
        val uid = getString("uid", "").orEmpty(); val refresh = getString("refresh", "").orEmpty()
        if (uid.isEmpty() || refresh.isEmpty()) null else Session(uid, refresh, getString("provider", "").orEmpty(), getString("name", "").orEmpty())
    }

    /** True until the player has signed in or chosen to play as a guest. */
    fun undecided(context: Context) = config(context) != null && session(context) == null && !own(context).getBoolean("guest", false)
    fun playAsGuest(context: Context) = own(context).edit().putBoolean("guest", true).apply()

    private fun local(context: Context): Progress {
        val now = Progress.read(game(context), 0L)
        // The time of the last change, not of the last look.
        val changed = now.json() != own(context).getString("synced", "")
        return now.copy(saved = if (changed) System.currentTimeMillis() else own(context).getLong("saved", 0L))
    }

    private fun joinIn(context: Context, server: AccountServer, session: Session, same: Boolean) {
        val before = Progress.read(game(context), 0L).json()
        val joined = server.sync(session, local(context), same)
        // Something played meanwhile stays; the next time brings it to the account.
        if (Progress.read(game(context), 0L).json() == before) joined.write(game(context))
        own(context).edit().putString("synced", joined.json()).putLong("saved", joined.saved).apply()
    }

    private fun run(done: (String?) -> Unit, work: () -> Unit) = worker.execute {
        val problem = try { work(); null } catch (e: AccountException) { Log.w(TAG, "refused ${e.code}"); explain(e.code) } catch (e: IOException) { Log.w(TAG, "$e"); "No connection. Please try again." } catch (e: JSONException) { Log.w(TAG, "$e"); "The server gave a strange answer. Please try again." }
        main.post { done(problem) }
    }

    fun explain(code: String) = when (code) {
        "OTHER_PROVIDER", "EMAIL_EXISTS", "FEDERATED_USER_ID_ALREADY_LINKED" -> "This e-mail address already belongs to an account here. Please sign in the way you did the first time."
        "USER_DISABLED" -> "This account has been blocked."
        "TOKEN_EXPIRED", "INVALID_REFRESH_TOKEN", "USER_NOT_FOUND", "CREDENTIAL_TOO_OLD_LOGIN_AGAIN", "INVALID_ID_TOKEN" -> "Please sign in again."
        "OPERATION_NOT_ALLOWED" -> "This way to sign in is not switched on yet."
        "PERMISSION_DENIED" -> "The server refused to store your progress."
        else -> "Sign-in did not work ($code)."
    }

    fun signIn(context: Context, provider: Provider, proof: String, done: (String?) -> Unit) = run(done) {
        val server = AccountServer(config(context) ?: throw AccountException("NO_CONFIG"))
        val session = server.signIn(provider, proof)
        joinIn(context, server, session, false)
        own(context).edit().putString("uid", session.uid).putString("refresh", session.refresh).putString("provider", session.provider).putString("name", session.name).putBoolean("guest", false).apply()
        Log.i(TAG, "signed in with ${provider.title}")
    }

    /** Brings the progress of this phone and the account together; does nothing for guests. */
    fun sync(context: Context, done: (String?) -> Unit = {}) {
        val session = session(context) ?: return
        val server = AccountServer(config(context) ?: return)
        run(done) { if (session(context) == session) { joinIn(context, server, session, true); Log.i(TAG, "saved") } }
    }

    /** Saves once more and then forgets the player; with [anyway] also when saving fails. */
    fun signOut(context: Context, anyway: Boolean, done: (String?) -> Unit) = run(done) {
        val session = session(context); val config = config(context)
        if (session != null && config != null) try { joinIn(context, AccountServer(config), session, true) } catch (e: IOException) { if (!anyway) throw e }
        forget(context)
    }

    fun delete(context: Context, done: (String?) -> Unit) = run(done) {
        val session = session(context); val config = config(context)
        if (session != null && config != null) AccountServer(config).delete(session)
        forget(context)
        Log.i(TAG, "deleted")
    }

    private fun forget(context: Context) { Progress.clear(game(context)); own(context).edit().clear().commit() }
}
