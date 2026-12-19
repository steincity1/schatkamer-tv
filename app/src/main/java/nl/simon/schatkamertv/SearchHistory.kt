package nl.simon.schatkamertv

import android.content.Context

/** Bewaart recente zoekopdrachten in de voorkeuren van de app. */
object SearchHistory {
    private const val PREF = "zoekgeschiedenis"
    private const val KEY = "termen"
    private const val MAX = 15
    private const val SEP = "\n"

    fun all(c: Context): List<String> {
        val raw = prefs(c).getString(KEY, "") ?: ""
        return raw.split(SEP).filter { it.isNotBlank() }
    }

    fun add(c: Context, term: String) {
        val t = term.trim()
        if (t.length < 2) return
        val list = all(c).toMutableList()
        // bestaande (ongeacht hoofdletters) weghalen, nieuwe vooraan
        list.removeAll { it.equals(t, ignoreCase = true) }
        list.add(0, t)
        while (list.size > MAX) list.removeAt(list.size - 1)
        save(c, list)
    }

    fun remove(c: Context, term: String) {
        val list = all(c).toMutableList()
        list.removeAll { it.equals(term, ignoreCase = true) }
        save(c, list)
    }

    fun clear(c: Context) = save(c, emptyList())

    private fun save(c: Context, list: List<String>) {
        prefs(c).edit().putString(KEY, list.joinToString(SEP)).apply()
    }

    private fun prefs(c: Context) =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
