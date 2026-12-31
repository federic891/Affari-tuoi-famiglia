
package it.affarituoi.famiglia

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class GameServer(private val context: Context) : NanoHTTPD("0.0.0.0", 8765) {
    private val prizes = listOf(0.01, 0.50, 1.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0, 15000.0, 20000.0, 30000.0, 50000.0, 75000.0, 100000.0)
    private var boxes = prizes.shuffled().toMutableList()
    private val opened = mutableSetOf<Int>()
    private var main = -1
    private var offer = 0.0
    private var action = ""
    private var message = "Premete Nuova partita sul telefono."
    private var ended = false

    @Synchronized private fun state(): JSONObject {
        val arr = JSONArray()
        boxes.indices.forEach { i ->
            val item = JSONObject().put("n", i + 1).put("opened", opened.contains(i)).put("main", i == main)
            if (opened.contains(i)) item.put("prize", boxes[i])
            arr.put(item)
        }
        val left = JSONArray()
        boxes.indices.filter { !opened.contains(it) && it != main }.map { boxes[it] }.sorted().forEach { left.put(it) }
        return JSONObject().put("boxes", arr).put("left", left).put("offer", offer)
            .put("action", action).put("message", message).put("ended", ended)
            .put("chosen", if (main >= 0) main + 1 else 0)
            .put("openedCount", opened.size)
    }

    private fun euro(v: Double) = String.format(Locale.ITALY, "%,.2f", v)

    override fun serve(session: IHTTPSession): Response {
        return try {
            when (session.uri) {
                "/api/state" -> json(state())
                "/api/new" -> {
                    synchronized(this) {
                        boxes = prizes.shuffled().toMutableList(); opened.clear(); main = -1
                        offer = 0.0; action = ""; ended = false; message = "Scegliete il pacco della squadra!"
                    }
                    json(state())
                }
                "/api/choose" -> {
                    val p = session.parameters["n"]?.firstOrNull()?.toIntOrNull()?.minus(1) ?: -1
                    synchronized(this) {
                        if (!ended && main == -1 && p in 0..19) { main = p; message = "Avete scelto il pacco ${p + 1}. Ora aprite gli altri pacchi!" }
                    }
                    json(state())
                }
                "/api/open" -> {
                    val p = session.parameters["n"]?.firstOrNull()?.toIntOrNull()?.minus(1) ?: -1
                    synchronized(this) {
                        if (!ended && action.isEmpty() && main >= 0 && p in 0..19 && p != main && !opened.contains(p)) {
                            opened.add(p)
                            message = "Nel pacco ${p + 1} c'erano ${euro(boxes[p])} euro."
                            when (opened.size) {
                                3, 9, 15 -> {
                                    val remaining = boxes.indices.filter { it != main && !opened.contains(it) }.map { boxes[it] }
                                    if (remaining.isNotEmpty()) {
                                        offer = remaining.average() * when (opened.size) { 3 -> 0.55; 9 -> 0.72; else -> 0.88 }
                                        action = "offer"
                                        message += " Il Dottore vuole parlarvi: è arrivata un'offerta!"
                                    }
                                }
                                6, 12, 18 -> {
                                    action = "swap"
                                    message += if (boxes.indices.count { !opened.contains(it) } == 2) {
                                        " Il Dottore propone il cambio con l'ultimo pacco rimasto."
                                    } else {
                                        " Il Dottore propone il cambio pacco."
                                    }
                                }
                            }
                            if (boxes.indices.count { !opened.contains(it) } == 1) {
                                action = "final"; offer = 0.0
                                message = "È rimasto un solo pacco: apriamo il pacco della squadra!"
                            }
                        }
                    }
                    json(state())
                }
                "/api/decision" -> {
                    val yes = session.parameters["yes"]?.firstOrNull() == "1"
                    synchronized(this) {
                        if (!ended && action == "offer") {
                            if (yes) { ended = true; message = "Affare fatto! La squadra accetta ${euro(offer)} euro." }
                            else { message = "Offerta rifiutata. Si continua!" }
                            action = ""; offer = 0.0
                        }
                    }
                    json(state())
                }
                "/api/swap" -> {
                    val yes = session.parameters["yes"]?.firstOrNull() == "1"
                    synchronized(this) {
                        if (!ended && action == "swap") {
                            if (yes) {
                                val candidates = boxes.indices.filter { it != main && !opened.contains(it) }
                                if (candidates.isNotEmpty()) {
                                    val old = main
                                    main = candidates.random()
                                    message = "Cambio effettuato: lasciate il pacco ${old + 1} e prendete il pacco ${main + 1}. Il contenuto resta segreto!"
                                }
                            } else message = "Cambio rifiutato. Tenete il vostro pacco!"
                            action = ""
                        }
                    }
                    json(state())
                }
                "/api/final" -> {
                    synchronized(this) {
                        if (action == "final" && main >= 0) {
                            ended = true; action = ""; message = "Nel vostro pacco c'erano ${euro(boxes[main])} euro!"
                        }
                    }
                    json(state())
                }
                "/tv" -> asset("tv.html", "text/html; charset=utf-8")
                "/play" -> asset("play.html", "text/html; charset=utf-8")
                "/style.css" -> asset("style.css", "text/css; charset=utf-8")
                "/app.js" -> asset("app.js", "application/javascript; charset=utf-8")
                "/" -> asset("play.html", "text/html; charset=utf-8")
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.message ?: "Errore")
        }
    }

    private fun json(data: JSONObject): Response = newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", data.toString())
    private fun asset(name: String, mime: String): Response {
        val bytes = context.assets.open(name).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
    }
}
