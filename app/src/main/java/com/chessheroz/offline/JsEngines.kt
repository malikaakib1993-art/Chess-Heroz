package com.chessheroz.offline

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/**
 * Runs the players' engines in an invisible web page without any network access: each engine has its
 * own worker, so an endless loop can be stopped and the game itself never waits. Main thread only.
 */
internal class JsEngines(private val context: Context) {
    sealed class Answer {
        class Played(val move: String, val ms: Long) : Answer()
        class Failed(val reason: String) : Answer()
    }

    private class Asked(val ticket: Int, val info: (Int, Int) -> Unit, val done: (Answer) -> Unit, val late: Runnable)

    private val main = Handler(Looper.getMainLooper())
    private val asked = HashMap<String, Asked>()
    private val waiting = ArrayList<String>()
    private var tickets = 0
    private var ready = false
    private var page: WebView? = null

    /** Messages of the page; they arrive on a thread of the web view. */
    private inner class Bridge(private val owner: WebView) {
        @JavascriptInterface
        fun post(seat: String, ticket: Int, kind: String, text: String, number: Double) { main.post { if (page === owner) heard(seat, ticket, kind, text, number) } }
    }

    private inner class Client : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            if (view !== page || ready) return
            ready = true
            run("parts.chess=${PlayerEngines.quote(asset("chess.js"))};parts.worker=${PlayerEngines.quote(asset("worker.js"))};")
            waiting.forEach { run(it) }
            waiting.clear()
        }
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (request.url.scheme == "blob" || request.url.scheme == "data") null else WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String?) = true
        @TargetApi(26)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // An engine used up all memory: only the page dies, the next question opens a new one.
            if (view === page) drop("The engine used too much memory")
            return true
        }
    }

    private fun asset(name: String) = context.assets.open("engine/$name").bufferedReader().use { it.readText() }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun open() {
        if (page != null) return
        page = WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.blockNetworkLoads = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            if (Build.VERSION.SDK_INT >= 26) setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            addJavascriptInterface(Bridge(this), "app")
            webViewClient = Client()
            loadDataWithBaseURL("https://engine.invalid/", asset("host.html"), "text/html", "utf-8", null)
        }
    }

    private fun run(script: String) { page?.evaluateJavascript(script, null) }

    /**
     * Asks the engine in [seat] for a move; [question] comes from [PlayerEngines.question]. After [limitMs]
     * the engine is stopped and has failed. A new question to the same seat replaces the old one.
     */
    fun ask(seat: String, engine: PlayerEngine, question: String, limitMs: Long, info: (Int, Int) -> Unit = { _, _ -> }, done: (Answer) -> Unit) {
        stop(seat)
        try { open() } catch (_: Exception) { page = null; done(Answer.Failed("This phone has no working Android System WebView")); return }
        val ticket = ++tickets
        // The page has its own timer; this one is for a page that is stuck itself.
        val late = Runnable { if (asked[seat]?.ticket == ticket) drop("The engine did not answer") }
        asked[seat] = Asked(ticket, info, done, late)
        main.postDelayed(late, limitMs + 6_000L)
        val script = "ask(${PlayerEngines.quote(seat)},${PlayerEngines.quote(engine.code)},$question,$ticket,$limitMs);"
        if (ready) run(script) else waiting.add(script)
    }

    private fun heard(seat: String, ticket: Int, kind: String, text: String, number: Double) {
        val current = asked[seat]?.takeIf { it.ticket == ticket } ?: return
        if (kind == "info") { current.info(text.toDoubleOrNull()?.toInt() ?: 0, number.toInt()); return }
        asked.remove(seat)
        main.removeCallbacks(current.late)
        current.done(when (kind) {
            "move" -> Answer.Played(text, number.toLong())
            "late" -> Answer.Failed("No move after ${number.toLong() / 1000} seconds")
            else -> Answer.Failed(text.take(200))
        })
    }

    /** Forgets the question of [seat] and ends its engine, together with everything it remembered. */
    fun stop(seat: String) {
        asked.remove(seat)?.let { main.removeCallbacks(it.late); if (ready) run("stop(${PlayerEngines.quote(seat)})") }
    }

    /** Ends all engines, also the ones that are not thinking. */
    fun stopAll() {
        asked.values.forEach { main.removeCallbacks(it.late) }
        asked.clear()
        waiting.clear()
        if (ready) run("stopAll()")
    }

    private fun drop(reason: String) {
        val open = asked.values.toList()
        close()
        open.forEach { it.done(Answer.Failed(reason)) }
    }

    fun close() {
        asked.values.forEach { main.removeCallbacks(it.late) }
        asked.clear()
        waiting.clear()
        ready = false
        page?.let { page = null; it.destroy() }
    }
}
