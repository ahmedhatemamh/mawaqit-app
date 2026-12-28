package work.ahmedhatem.mawaqit.alerts.window

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import work.ahmedhatem.mawaqit.engine.alerts.AlertGroup
import work.ahmedhatem.mawaqit.engine.alerts.AlertPrayer
import work.ahmedhatem.mawaqit.engine.alerts.AlertSide
import work.ahmedhatem.mawaqit.engine.alerts.SideSettings
import work.ahmedhatem.mawaqit.engine.alerts.WindowAlertSettings

/** Text forms of the saved settings and answers. Anything damaged reads as switched off or unanswered. */
object WindowAlertCodec {
    fun encode(settings: WindowAlertSettings): String = JSONObject()
        .put("after", side(settings.after))
        .put("before", side(settings.before))
        .put("adhan", JSONArray(settings.adhan.map { it.name }))
        .toString()

    fun decode(text: String?): WindowAlertSettings {
        val o = parse(text) ?: return WindowAlertSettings()
        val adhan = o.optJSONArray("adhan")
        val names = if (adhan == null) emptyList() else (0 until adhan.length()).map { adhan.opt(it) }
        return WindowAlertSettings(
            readSide(o.optJSONObject("after")),
            readSide(o.optJSONObject("before")),
            AlertPrayer.entries.filterTo(HashSet()) { it.name in names },
        )
    }

    fun encodePrayed(prayed: Set<Pair<LocalDate, AlertPrayer>>): Set<String> =
        prayed.mapTo(HashSet()) { "${it.first}|${it.second.name}" }

    fun decodePrayed(entries: Set<String>?): Set<Pair<LocalDate, AlertPrayer>> = entries.orEmpty().mapNotNullTo(HashSet()) { e ->
        val parts = e.split('|')
        if (parts.size != 2) return@mapNotNullTo null
        val date = date(parts[0]) ?: return@mapNotNullTo null
        val prayer = AlertPrayer.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNullTo null
        date to prayer
    }

    fun encodeCancelled(cancelled: Set<Triple<LocalDate, AlertPrayer, AlertSide>>): Set<String> =
        cancelled.mapTo(HashSet()) { "${it.first}|${it.second.name}|${it.third.name}" }

    fun decodeCancelled(entries: Set<String>?): Set<Triple<LocalDate, AlertPrayer, AlertSide>> = entries.orEmpty().mapNotNullTo(HashSet()) { e ->
        val parts = e.split('|')
        if (parts.size != 3) return@mapNotNullTo null
        val date = date(parts[0]) ?: return@mapNotNullTo null
        val prayer = AlertPrayer.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNullTo null
        val side = AlertSide.entries.firstOrNull { it.name == parts[2] } ?: return@mapNotNullTo null
        Triple(date, prayer, side)
    }

    private fun date(text: String) = runCatching { LocalDate.parse(text) }.getOrNull()

    private fun parse(text: String?): JSONObject? = text?.let {
        try {
            JSONObject(it)
        } catch (e: JSONException) {
            null
        }
    }

    private fun side(s: SideSettings): JSONObject = JSONObject()
        .put("same", s.sameForAll)
        .put("all", group(s.all))
        .put("by", JSONObject().apply { s.byPrayer.forEach { (p, g) -> put(p.name, group(g)) } })

    private fun group(g: AlertGroup): JSONObject = JSONObject()
        .put("values", JSONArray(g.values))
        .put("repeat", g.repeat)
        .put("interval", g.intervalMinutes)

    private fun readSide(o: JSONObject?): SideSettings {
        if (o == null) return SideSettings()
        val by = o.optJSONObject("by")
        return SideSettings(
            sameForAll = o.optBoolean("same", true),
            all = readGroup(o.optJSONObject("all")),
            byPrayer = AlertPrayer.entries.mapNotNull { p -> by?.optJSONObject(p.name)?.let { p to readGroup(it) } }.toMap(),
        )
    }

    private fun readGroup(o: JSONObject?): AlertGroup {
        val array = o?.optJSONArray("values") ?: return AlertGroup()
        val values = (0 until array.length()).map { array.opt(it) as? Int ?: return AlertGroup() }
        return AlertGroup(values, o.optBoolean("repeat", false), o.optInt("interval", AlertGroup.DEFAULT_INTERVAL_MINUTES))
    }
}
