package nl.simon.schatkamertv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Lokale opslag: instellingen, "verder kijken" en favorieten. Alles op de tv zelf. */
object Store {
    private const val PREF = "schatkamer"
    private const val K_PLAYABLE = "alleen_afspeelbaar"
    private const val K_TYPE = "type_filter"          // "alle" | "video" | "audio"
    private const val K_RESUME = "verder_kijken"
    private const val K_FAV = "favorieten"
    private const val MAX_RESUME = 25
    private const val KLAAR = 0.95                     // vanaf hier geldt een filmpje als uitgekeken

    private fun p(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    // ---------- Instellingen ----------

    fun onlyPlayable(c: Context) = p(c).getBoolean(K_PLAYABLE, false)
    fun setOnlyPlayable(c: Context, v: Boolean) = p(c).edit().putBoolean(K_PLAYABLE, v).apply()

    /** "alle" | "video" | "audio" */
    fun typeFilter(c: Context): String = p(c).getString(K_TYPE, "alle") ?: "alle"
    fun setTypeFilter(c: Context, v: String) = p(c).edit().putString(K_TYPE, v).apply()

    /** Past de filters van de gebruiker toe op een lijst resultaten. */
    fun applyFilters(c: Context, list: List<Item>): List<Item> {
        val onlyP = onlyPlayable(c)
        val t = typeFilter(c)
        return list.filter { item ->
            if (onlyP && item.kind == Kind.PROGRAM && !item.playable) return@filter false
            if (t != "alle" && item.kind == Kind.PROGRAM && item.mediaType != null && item.mediaType != t)
                return@filter false
            true
        }
    }

    // ---------- Item <-> JSON ----------

    private fun toJson(it: Item, extra: JSONObject.() -> Unit = {}): JSONObject =
        JSONObject().apply {
            put("kind", it.kind.name)
            put("id", it.id)
            put("title", it.title)
            put("subtitle", it.subtitle)
            put("image", it.image ?: JSONObject.NULL)
            put("playable", it.playable)
            put("date", it.date ?: JSONObject.NULL)
            put("mediaType", it.mediaType ?: JSONObject.NULL)
            extra()
        }

    private fun fromJson(o: JSONObject): Item = Item(
        kind = runCatching { Kind.valueOf(o.getString("kind")) }.getOrDefault(Kind.PROGRAM),
        id = o.getString("id"),
        title = o.optString("title"),
        subtitle = o.optString("subtitle"),
        image = o.opt("image")?.takeIf { it != JSONObject.NULL } as? String,
        playable = o.optBoolean("playable", true),
        date = o.opt("date")?.takeIf { it != JSONObject.NULL } as? String,
        mediaType = o.opt("mediaType")?.takeIf { it != JSONObject.NULL } as? String
    )

    // ---------- Verder kijken ----------

    /** Slaat de kijkpositie op. Uitgekeken filmpjes verdwijnen uit de lijst. */
    fun saveProgress(c: Context, it: Item, posMs: Long, durMs: Long) {
        if (it.kind != Kind.PROGRAM) return
        val arr = readArray(c, K_RESUME)
        val out = JSONArray()
        // bestaande van dit id weghalen
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != it.id) out.put(o)
        }
        val klaar = durMs > 0 && posMs >= durMs * KLAAR
        if (!klaar && posMs > 10_000) {
            val o = toJson(it) {
                put("pos", posMs); put("dur", durMs); put("ts", System.currentTimeMillis())
            }
            val merged = JSONArray().put(o)
            for (i in 0 until out.length()) if (merged.length() < MAX_RESUME) merged.put(out.getJSONObject(i))
            writeArray(c, K_RESUME, merged)
        } else {
            writeArray(c, K_RESUME, out)
        }
    }

    fun resumePos(c: Context, id: String): Long {
        val arr = readArray(c, K_RESUME)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == id) return o.optLong("pos", 0)
        }
        return 0
    }

    fun continueWatching(c: Context): List<Item> {
        val arr = readArray(c, K_RESUME)
        return (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    }

    fun removeProgress(c: Context, id: String) {
        val arr = readArray(c, K_RESUME)
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != id) out.put(o)
        }
        writeArray(c, K_RESUME, out)
    }

    // ---------- Favorieten ----------

    fun isFavorite(c: Context, id: String): Boolean {
        val arr = readArray(c, K_FAV)
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("id") == id) return true
        return false
    }

    fun favorites(c: Context): List<Item> {
        val arr = readArray(c, K_FAV)
        return (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    }

    /** Zet favoriet aan/uit en geeft de nieuwe status terug. */
    fun toggleFavorite(c: Context, it: Item): Boolean {
        val arr = readArray(c, K_FAV)
        val out = JSONArray()
        var had = false
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == it.id) had = true else out.put(o)
        }
        if (!had) {
            val merged = JSONArray().put(toJson(it))
            for (i in 0 until out.length()) merged.put(out.getJSONObject(i))
            writeArray(c, K_FAV, merged)
            return true
        }
        writeArray(c, K_FAV, out)
        return false
    }

    // ---------- Hulp ----------

    private fun readArray(c: Context, key: String): JSONArray =
        runCatching { JSONArray(p(c).getString(key, "[]")) }.getOrDefault(JSONArray())

    private fun writeArray(c: Context, key: String, arr: JSONArray) =
        p(c).edit().putString(key, arr.toString()).apply()
}
