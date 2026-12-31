package it.affarituoi.famiglia

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.round

class GameServer(private val context: Context) : NanoHTTPD("0.0.0.0", 8765) {
    private val prizes = listOf(0.01, 0.50, 1.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
        1000.0, 2000.0, 5000.0, 10000.0, 15000.0, 20000.0, 30000.0, 50000.0, 75000.0, 100000.0)
    private var boxes = prizes.shuffled().toMutableList()
    private val opened = mutableSetOf<Int>()
    private var main = -1
    private var offer = 0.0
    private var action = ""
    private var message = "Premete Nuova partita sul telefono."
    private var ended = false
    private var contestant = ""
    private var teamSize = 2
    private var finalPrize: Double? = null

    @Synchronized private fun state(): JSONObject {
        val arr = JSONArray()
        boxes.indices.forEach { i ->
            val item = JSONObject().put("n", i + 1).put("opened", opened.contains(i)).put("main", i == main)
            if (opened.contains(i)) item.put("prize", boxes[i])
            arr.put(item)
        }
        // Il pacco della squadra resta incluso fra i premi finché non viene rivelato.
        val left = JSONArray()
        boxes.indices.filter { !opened.contains(it) || (ended && it == main) }
            .map { boxes[it] }.sorted().forEach { left.put(it) }
        return JSONObject().put("boxes", arr).put("left", left).put("offer", offer)
            .put("action", action).put("message", message).put("ended", ended)
            .put("chosen", if (main >= 0) main + 1 else 0)
            .put("openedCount", opened.size).put("contestant", contestant)
            .put("teamSize", teamSize).put("finalPrize", finalPrize)
    }

    private fun euro(v: Double) = String.format(Locale.ITALY, "%,.0f", v)
    private fun roundedOffer(v: Double) = round(v / 1000.0) * 1000.0

    override fun serve(session: IHTTPSession): Response = try {
        when (session.uri) {
            "/api/state" -> json(state())
            "/api/new" -> {
                synchronized(this) {
                    boxes = prizes.shuffled().toMutableList(); opened.clear(); main = -1
                    offer = 0.0; action = ""; ended = false; finalPrize = null
                    contestant = session.parameters["name"]?.firstOrNull()?.trim()?.take(40).orEmpty()
                    teamSize = (session.parameters["team"]?.firstOrNull()?.toIntOrNull() ?: 2).coerceIn(2, 8)
                    message = if (contestant.isBlank()) "Scegliete il pacco della squadra!" else "$contestant, scegliete il pacco della squadra!"
                }
                json(state())
            }
            "/api/choose" -> {
                val p = session.parameters["n"]?.firstOrNull()?.toIntOrNull()?.minus(1) ?: -1
                synchronized(this) {
                    if (!ended && main == -1 && p in 0..19) {
                        main = p
                        message = "${if (contestant.isBlank()) "Avete scelto" else "$contestant, avete scelto"} il pacco ${p + 1}. Il premio resta segreto!"
                    }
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
                                    offer = roundedOffer(remaining.average() * when (opened.size) { 3 -> 0.55; 9 -> 0.72; else -> 0.88 })
                                    action = "offer"
                                    message += " Il Dottore vuole parlarvi: è arrivata un'offerta!"
                                }
                            }
                            6, 12, 18 -> {
                                action = "swap"
                                message += if (boxes.indices.count { !opened.contains(it) } == 2)
                                    " Il Dottore propone il cambio con l'ultimo pacco rimasto."
                                else " Il Dottore propone il cambio pacco."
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
                        if (yes) { ended = true; finalPrize = boxes[main]; message = "Affare fatto! La squadra accetta ${euro(offer)} euro." }
                        else message = "Offerta rifiutata. Si continua!"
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
                            action = "chooseSwap"
                            message = "Cambio accettato! Scegliete sul telefono il nuovo pacco fra quelli ancora chiusi."
                        } else { action = ""; message = "Cambio rifiutato. Tenete il vostro pacco!" }
                    }
                }
                json(state())
            }
            "/api/swapchoose" -> {
                val p = session.parameters["n"]?.firstOrNull()?.toIntOrNull()?.minus(1) ?: -1
                synchronized(this) {
                    if (!ended && action == "chooseSwap" && p in 0..19 && p != main && !opened.contains(p)) {
                        val old = main
                        main = p
                        action = ""
                        message = "Cambio effettuato: avete lasciato il pacco ${old + 1} e scelto il pacco ${main + 1}. Il contenuto resta segreto!"
                    }
                }
                json(state())
            }
            "/api/final" -> {
                synchronized(this) {
                    if (action == "final" && main >= 0) {
                        ended = true; action = ""; finalPrize = boxes[main]
                        message = "Nel vostro pacco c'erano ${euro(boxes[main])} euro!"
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

    private fun json(data: JSONObject): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", data.toString())
    private fun asset(name: String, mime: String): Response {
        val bytes = context.assets.open(name).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
    }
}
