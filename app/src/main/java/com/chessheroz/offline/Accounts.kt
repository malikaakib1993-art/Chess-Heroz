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
                             val boards: Set<Int> = emptySet(), val beaten: Map<String, Int> = emptyMap(), val saved: Long = 0L,
                             /** Weeks with results in the ranking, and weeks whose prize is paid. */
                             val weeks: Set<Int> = emptySet(), val prizes: Set<Int> = emptySet(),
                             /** Avatar, and the photo that only the player sees. */
                             val avatar: Int = 0, val photo: String = "") {
    fun json(): String = JSONObject().put("name", name).put("record", record.save()).put("crowns", crowns).put("openings", JSONArray(openings.sorted()))
        .put("boards", JSONArray(boards.sorted())).put("beaten", JSONObject(beaten.toSortedMap() as Map<*, *>)).apply {
            if (weeks.isNotEmpty()) put("weeks", JSONArray(weeks.sorted())); if (prizes.isNotEmpty()) put("prizes", JSONArray(prizes.sorted()))
            if (avatar > 0) put("avatar", avatar); if (photo.isNotEmpty()) put("photo", photo)
        }.toString()

    private fun games(r: Record) = r.wins + r.draws + r.losses

    /** Joins this phone's progress with the one in the account. [same]: this phone belonged to the account already. */
    fun join(cloud: Progress, same: Boolean): Progress {
        val newer = if (same && saved > cloud.saved) this else cloud
        // A guest keeps the picture unless the account has one.
        val face = if (!same && cloud.avatar == 0 && cloud.photo.isEmpty()) this else newer
        return Progress(
            name = newer.name.ifEmpty { if (newer === this) cloud.name else name },
            record = if (games(record) > games(cloud.record)) record else cloud.record,
            // Crowns can be spent, so the newer number counts; a guest who signs in keeps the higher one.
            crowns = if (same) newer.crowns else maxOf(crowns, cloud.crowns),
            openings = openings + cloud.openings, boards = boards + cloud.boards,
            beaten = (beaten.keys + cloud.beaten.keys).associateWith { maxOf(beaten[it] ?: 0, cloud.beaten[it] ?: 0) },
            saved = maxOf(saved, cloud.saved), weeks = weeks + cloud.weeks, prizes = prizes + cloud.prizes, avatar = face.avatar, photo = face.photo)
    }

    companion object {
        fun parse(text: String, saved: Long): Progress = try {
            val o = JSONObject(text)
            fun list(name: String) = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.get(it) } }.orEmpty()
            fun numbers(name: String) = list(name).mapNotNull { it.toString().toIntOrNull() }.toSet()
            val won = o.optJSONObject("beaten") ?: JSONObject()
            Progress(o.optString("name").take(14), Record.load(o.optString("record")), o.optInt("crowns").coerceIn(0, 1_000_000), list("openings").map { it.toString() }.toSet(),
                numbers("boards"), won.keys().asSequence().associateWith { won.optInt(it).coerceAtLeast(0) }, saved, numbers("weeks"), numbers("prizes"), PlayerCard.avatar(o.optInt("avatar")), PlayerCard.photo(o.optString("photo")))
        } catch (_: JSONException) { Progress(saved = saved) }

        fun read(p: SharedPreferences, saved: Long) = Progress(p.getString("arena_name", "").orEmpty(), Record.load(p.getString("arena_YOU", "").orEmpty()), p.getInt("crowns", 0),
            p.getString("unlocked_openings", "").orEmpty().split("|").filter { it.isNotEmpty() }.toSet(), numbers(p, "owned_boards"),
            p.all.filter { (key, value) -> key.startsWith(BEATEN) && value is Int }.map { (key, value) -> key.removePrefix(BEATEN) to value as Int }.toMap(), saved, numbers(p, WEEKS), numbers(p, PRIZES), PlayerCard.avatar(p), PlayerCard.photo(p))

        private fun numbers(p: SharedPreferences, key: String) = p.getString(key, "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet()
        fun remember(p: SharedPreferences, key: String, week: Int) { p.edit().putString(key, (numbers(p, key) + week).sorted().joinToString(",")).commit() }

        /** Removes one player's progress, for the next one on this phone; settings and engines stay. */
        fun clear(p: SharedPreferences) {
            val edit = p.edit()
            listOf(PlayerCard.AVATAR, PlayerCard.PHOTO, PlayerCard.SEED, "arena_name", "arena_YOU", "crowns", "unlocked_openings", "owned_boards", "board_theme", "saved_game", "saved_seats", "tournament").forEach { edit.remove(it) }
            p.all.keys.filter { it.startsWith("beaten_") || it.startsWith("rank_") }.forEach { edit.remove(it) }
            edit.apply()
        }

        private const val BEATEN = "beaten_YOU_"
        const val WEEKS = "rank_weeks"
        const val PRIZES = "rank_prizes"
    }

    fun write(p: SharedPreferences) {
        val edit = p.edit().putString("arena_YOU", record.save()).putInt("crowns", crowns).putString("unlocked_openings", openings.joinToString("|"))
        if (name.isNotEmpty()) edit.putString("arena_name", name)
        if (avatar > 0) edit.putInt(PlayerCard.AVATAR, avatar) else edit.remove(PlayerCard.AVATAR)
        if (photo.isNotEmpty()) edit.putString(PlayerCard.PHOTO, photo) else edit.remove(PlayerCard.PHOTO)
        if (weeks.isNotEmpty()) edit.putString(WEEKS, weeks.sorted().joinToString(","))
        if (prizes.isNotEmpty()) edit.putString(PRIZES, prizes.sorted().joinToString(","))
        if (boards.isNotEmpty()) edit.putString("owned_boards", boards.sorted().joinToString(","))
        beaten.forEach { (rival, wins) -> edit.putInt(BEATEN + rival, wins) }
        edit.apply()
    }
}

/** Talks to Firebase over plain HTTPS. Every call waits for the answer, so never on the main thread. */
internal class AccountServer(private val config: AccountConfig) {
    companion object {
        /** How far the clock of this phone is behind the server's; the ranking goes by the server. */
        @Volatile private var behind = 0L
        fun now() = System.currentTimeMillis() + behind
    }

    private fun call(method: String, address: String, body: String? = null, type: String = "application/json", token: String? = null): JSONObject {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.requestMethod = method
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", type); c.outputStream.use { it.write(body.toByteArray()) } }
            val good = c.responseCode in 200..299
            val text = (if (good) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            c.date.let { if (it > 0L && kotlin.math.abs(it - now()) > 2_000L) behind = it - System.currentTimeMillis() }
            // Queries answer with a list, everything else with an object.
            val answer = try { if (text.startsWith("[")) JSONArray(text).let { list -> if (good) JSONObject().put("list", list) else list.getJSONObject(0) } else JSONObject(text.ifBlank { "{}" }) } catch (_: JSONException) { JSONObject() }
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

    // ---------------------------------------------------------------- weekly ranking

    private fun score(week: Int, uid: String) = "$documents/weeks/$week/scores/$uid"
    private fun text(value: String) = JSONObject().put("stringValue", value)
    private fun number(value: Int) = JSONObject().put("integerValue", value.toString())
    private fun JSONObject.number(name: String) = optJSONObject(name)?.optString("integerValue")?.toIntOrNull() ?: 0
    private fun JSONObject.text(name: String) = optJSONObject(name)?.optString("stringValue").orEmpty()

    private fun row(week: Int, document: JSONObject): Ranking.Row {
        val f = document.getJSONObject("fields")
        return Ranking.Row(document.getString("name").substringAfterLast('/'), Ranking.name(f.text("name")),
            Ranking.Results(week, f.number("points"), f.number("wins"), f.number("draws"), f.number("losses")), f.text("last").substringBefore('.'),
            PlayerCard.avatar(f.text("last").substringAfter('.', "").toIntOrNull() ?: 0))
    }

    private fun commit(token: String, vararg writes: JSONObject) { call("POST", "${config.store}/v1/$documents:commit", JSONObject().put("writes", JSONArray(writes.toList())).toString(), token = token) }

    /** The document with the player's results, and when it was changed last. */
    private fun own(week: Int, uid: String, token: String): Pair<Ranking.Row, String>? = try {
        call("GET", "${config.store}/v1/${score(week, uid)}", token = token).let { row(week, it) to it.getString("updateTime") }
    } catch (e: AccountException) { if (e.code == "NOT_FOUND") null else throw e }

    /** Adds the results of the batch [id] to the player's line; a batch that is in it already is not added again. */
    fun rank(session: Session, name: String, id: String, more: Ranking.Results, avatar: Int = 0) {
        val token = token(session)
        val old = own(more.week, session.uid, token)
        if (old?.first?.last == id) return
        write(token, session.uid, name, "$id.$avatar", (old?.first?.results ?: Ranking.Results(more.week)) + more, old?.second)
    }

    /** Shows a new name or avatar in the running week, if the player is in its ranking. */
    fun rename(session: Session, name: String, week: Int, avatar: Int = 0) {
        val token = token(session)
        val (row, changed) = own(week, session.uid, token) ?: return
        if (row.name != name || row.avatar != avatar) write(token, session.uid, name, "${row.last}.$avatar", row.results, changed)
    }

    /** [id] is the batch and, after a point, the number of the avatar. */
    private fun write(token: String, uid: String, name: String, id: String, all: Ranking.Results, changed: String?) {
        val fields = JSONObject().put("name", text(name)).put("points", number(all.points)).put("wins", number(all.wins)).put("draws", number(all.draws)).put("losses", number(all.losses)).put("last", text(id))
        commit(token, JSONObject().put("update", JSONObject().put("name", score(all.week, uid)).put("fields", fields))
            .put("updateTransforms", JSONArray().put(JSONObject().put("fieldPath", "updated").put("setToServerValue", "REQUEST_TIME")))
            .put("currentDocument", if (changed == null) JSONObject().put("exists", false) else JSONObject().put("updateTime", changed)))
    }

    /** The best players of a week and, for somebody who is signed in, the own place. */
    fun board(session: Session?, week: Int): Ranking.Board {
        val from = JSONArray().put(JSONObject().put("collectionId", "scores"))
        val points = JSONObject().put("fieldPath", "points")
        val best = JSONObject().put("from", from).put("orderBy", JSONArray().put(JSONObject().put("field", points).put("direction", "DESCENDING"))).put("limit", Ranking.SHOWN)
        val parent = "${config.store}/v1/$documents/weeks/$week"
        val list = call("POST", "$parent:runQuery?key=${encode(config.apiKey)}", JSONObject().put("structuredQuery", best).toString()).optJSONArray("list") ?: JSONArray()
        val rows = (0 until list.length()).mapNotNull { list.getJSONObject(it).optJSONObject("document") }.map { row(week, it) }.sortedWith(compareBy({ -it.results.points }, { it.results.games }))
        if (session == null) return Ranking.Board(week, rows, null, 0, now())
        val listed = rows.indexOfFirst { it.uid == session.uid }
        if (listed >= 0) return Ranking.Board(week, rows, rows[listed], Ranking.places(rows)[listed], now())
        if (rows.size < Ranking.SHOWN) return Ranking.Board(week, rows, null, 0, now())
        val token = token(session)
        val mine = own(week, session.uid, token)?.first ?: return Ranking.Board(week, rows, null, 0, now())
        val above = JSONObject().put("from", from).put("where", JSONObject().put("fieldFilter", JSONObject().put("field", points).put("op", "GREATER_THAN").put("value", number(mine.results.points)))).put("limit", 1_000)
        val count = JSONObject().put("structuredQuery", above).put("aggregations", JSONArray().put(JSONObject().put("alias", "n").put("count", JSONObject())))
        val answer = call("POST", "$parent:runAggregationQuery", JSONObject().put("structuredAggregationQuery", count).toString(), token = token)
        val n = answer.getJSONArray("list").getJSONObject(0).getJSONObject("result").getJSONObject("aggregateFields").number("n")
        return Ranking.Board(week, rows, mine, n + 1, now())
    }

    /** Tells the owner of the game about an offensive name. */
    fun report(session: Session, row: Ranking.Row) {
        val fields = JSONObject().put("name", text(row.name)).put("week", number(row.results.week))
        try { commit(token(session), JSONObject().put("update", JSONObject().put("name", "$documents/reports/${session.uid}_${row.uid}").put("fields", fields)).put("currentDocument", JSONObject().put("exists", false))) }
        catch (e: AccountException) { if (e.code != "ALREADY_EXISTS") throw e }
    }

    /** Deletes the lines in the ranking, the progress and then the account itself. */
    fun delete(session: Session, weeks: Set<Int> = emptySet()) {
        val token = token(session)
        val all = weeks + load(session, token)?.weeks.orEmpty()
        all.sorted().chunked(200).forEach { part -> commit(token, *part.map { JSONObject().put("delete", score(it, session.uid)) }.toTypedArray()) }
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
        "RANKING_OFF" -> "The ranking is not switched on yet."
        "PERMISSION_DENIED" -> "The server refused to store your progress."
        else -> "Sign-in did not work ($code)."
    }

    fun signIn(context: Context, provider: Provider, proof: String, done: (String?) -> Unit) = run(done) {
        val server = AccountServer(config(context) ?: throw AccountException("NO_CONFIG"))
        val session = server.signIn(provider, proof)
        joinIn(context, server, session, false)
        own(context).edit().putString("uid", session.uid).putString("refresh", session.refresh).putString("provider", session.provider).putString("name", session.name).putBoolean("guest", false).apply()
        Log.i(TAG, "signed in with ${provider.title}")
        rank(context, server, session)
    }

    /** Brings the progress of this phone and the account together; does nothing for guests. */
    fun sync(context: Context, done: (String?) -> Unit = {}) {
        val session = session(context) ?: return
        val server = AccountServer(config(context) ?: return)
        run(done) { if (session(context) == session) { 
            // The account knows the week first, so that deleting it always finds the line in the ranking.
            if (Ranking.waits(game(context))) Progress.remember(game(context), Progress.WEEKS, Ranking.week(AccountServer.now()))
            joinIn(context, server, session, true); Log.i(TAG, "saved")
            rank(context, server, session)
        } }
    }

    /** Saves once more and then forgets the player; with [anyway] also when saving fails. */
    fun signOut(context: Context, anyway: Boolean, done: (String?) -> Unit) = run(done) {
        val session = session(context); val config = config(context)
        if (session != null && config != null) try { joinIn(context, AccountServer(config), session, true) } catch (e: IOException) { if (!anyway) throw e }
        forget(context)
    }

    fun delete(context: Context, done: (String?) -> Unit) = run(done) {
        val session = session(context); val config = config(context)
        if (session != null && config != null) AccountServer(config).delete(session, Progress.read(game(context), 0L).weeks)
        forget(context)
        Log.i(TAG, "deleted")
    }

    /** Sends waiting results to the ranking. A refusal is no trouble for the player: they wait for the next time. */
    private fun rank(context: Context, server: AccountServer, session: Session) {
        val p = game(context)
        repeat(2) {
            val (id, results) = Ranking.next(p, Ranking.week(AccountServer.now())) ?: return
            if (results.week !in Progress.read(p, 0L).weeks) { Progress.remember(p, Progress.WEEKS, results.week); joinIn(context, server, session, true) }
            try { server.rank(session, Ranking.name(p.getString("arena_name", "")), id, results, PlayerCard.avatar(p)) } catch (e: AccountException) { Log.w(TAG, "ranking refused ${e.code}"); return }
            Ranking.sent(p); Log.i(TAG, "ranked +${results.points}")
        }
    }

    /** Loads a week of the ranking; first the waiting results go out. The prize of a finished week is paid once. */
    fun board(context: Context, last: Boolean, done: (Ranking.Board?, Int, String?) -> Unit) {
        val server = AccountServer(config(context) ?: return done(null, 0, "There is no ranking in this version."))
        var board: Ranking.Board? = null; var prize = 0
        run({ done(board, prize, it) }) {
            val session = session(context); val p = game(context)
            if (session != null) { joinIn(context, server, session, true); rank(context, server, session) }
            val week = Ranking.week(AccountServer.now()) - if (last) 7 else 0
            try { board = server.board(session, week) } catch (e: AccountException) { throw if (e.code == "PERMISSION_DENIED") AccountException("RANKING_OFF") else e }
            if (last && session != null && week !in Progress.read(p, 0L).prizes) {
                prize = Ranking.prize(board!!.place)
                if (prize > 0) { p.edit().putInt("crowns", p.getInt("crowns", 0) + prize).commit(); Progress.remember(p, Progress.PRIZES, week); joinIn(context, server, session, true); Log.i(TAG, "prize $prize") }
            }
        }
    }

    fun rename(context: Context, done: (String?) -> Unit) = run(done) {
        val session = session(context); val config = config(context)
        if (session != null && config != null) { val server = AccountServer(config); joinIn(context, server, session, true); server.rename(session, Ranking.name(game(context).getString("arena_name", "")), Ranking.week(AccountServer.now()), PlayerCard.avatar(game(context))) }
    }

    fun report(context: Context, row: Ranking.Row, done: (String?) -> Unit) = run(done) {
        AccountServer(config(context) ?: throw AccountException("NO_CONFIG")).report(session(context) ?: throw AccountException("USER_NOT_FOUND"), row)
    }

    private fun forget(context: Context) { Progress.clear(game(context)); own(context).edit().clear().commit() }
}
