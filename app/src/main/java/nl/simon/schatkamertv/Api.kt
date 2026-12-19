package nl.simon.schatkamertv

import android.net.Uri
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class Kind { PROGRAM, SERIES }

data class Item(
    val kind: Kind,
    val id: String,
    val title: String,
    val subtitle: String,
    val image: String?,
    val playable: Boolean = true,
    val date: String? = null,
    val mediaType: String? = null
)

data class Section(val title: String, val items: List<Item>)

data class Stream(val url: String, val query: String)

object Api {
    const val SITE = "https://schatkamer.beeldengeluid.nl"
    private const val BFF = "$SITE/api/media/bff"
    const val LICENSE = "https://widevine-dash.ezdrm.com/widevine-php/widevine-foreignkey.php?pX=E24145"
    const val CDN_HOST = "sk-video.cdn.beeldengeluid.nl"
    const val UA = "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun getText(url: String): String {
        val req = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "nl-NL,nl;q=0.9")
            .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Server antwoordde met ${r.code}")
            return r.body?.string() ?: ""
        }
    }

    private fun getData(path: String): JSONObject =
        JSONObject(getText(BFF + path)).getJSONObject("data")

    // ---------- Hulpfuncties ----------

    private fun JSONObject.str(k: String): String? =
        if (has(k) && !isNull(k)) optString(k).trim().takeIf { it.isNotEmpty() } else null

    private fun img(o: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            val i = o.optJSONObject(k) ?: continue
            i.str("url")?.let { return it }
        }
        return null
    }

    /** "LOENATIK" -> "Loenatik", gewone titels blijven zoals ze zijn. */
    fun nice(s: String): String {
        val letters = s.filter { it.isLetter() }
        if (letters.isEmpty() || letters != letters.uppercase()) return s
        return s.lowercase().split(" ").joinToString(" ") { w ->
            w.replaceFirstChar { it.titlecase() }
        }
    }

    private val MONTHS = listOf("jan", "feb", "mrt", "apr", "mei", "jun",
        "jul", "aug", "sep", "okt", "nov", "dec")

    private fun fmtDate(d: String?): String? {
        if (d == null || d.length < 10) return d?.take(4)
        val y = d.substring(0, 4)
        val m = d.substring(5, 7).toIntOrNull() ?: return y
        val day = d.substring(8, 10).toIntOrNull() ?: return y
        return "$day ${MONTHS.getOrElse(m - 1) { "" }} $y"
    }

    fun thumb(url: String, width: Int = 456): String {
        val enc = Base64.encodeToString(url.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return "$SITE/image-optimizer?url=$enc&width=$width&quality=80&format=webp"
    }

    private fun programItem(p: JSONObject): Item? {
        val id = p.str("id") ?: return null
        val title = p.str("displayTitle") ?: p.str("name") ?: ""
        val series = p.optJSONObject("series")?.str("title")?.let(::nice)
        val date = p.str("publishedAt")
        val bc = p.optJSONObject("broadcaster")?.str("name")
        val sub = listOfNotNull(series?.takeIf { it != title }, fmtDate(date), bc).joinToString(" · ")
        return Item(Kind.PROGRAM, id, title, sub, img(p, "image"), p.optBoolean("isPlayable", true), date, p.str("mediaType"))
    }

    private fun seriesItem(s: JSONObject): Item? {
        val id = s.str("id") ?: return null
        val title = nice(s.str("title") ?: "")
        val years = listOfNotNull(s.str("firstProgramDate")?.take(4), s.str("lastProgramDate")?.take(4))
            .distinct().joinToString("–")
        return Item(Kind.SERIES, id, title, if (years.isNotEmpty()) "Serie · $years" else "Serie",
            img(s, "image", "portraitImage"))
    }

    private fun searchItem(r: JSONObject): Item? {
        val id = r.str("externalId") ?: return null
        val date = r.str("date")
        return when (r.str("type")) {
            "series" -> Item(Kind.SERIES, id, nice(r.str("title") ?: ""), "Serie", img(r, "image"))
            "program" -> {
                val st = r.optJSONObject("series")?.str("title")?.let(::nice)
                var t = r.str("title") ?: ""
                if (t.isEmpty()) t = listOfNotNull(st, fmtDate(date)).joinToString(" ")
                val sub = listOfNotNull(st?.takeIf { it != t }, fmtDate(date), r.str("broadcaster"))
                    .joinToString(" · ")
                Item(Kind.PROGRAM, id, t, sub, img(r, "image"), r.optBoolean("isPlayable", true), date, r.str("mediaType"))
            }
            else -> null
        }
    }

    // ---------- Gegevens ophalen ----------

    fun home(): List<Section> {
        val blocks = getData("/homepage").getJSONArray("blocks")
        val out = mutableListOf<Section>()
        for (i in 0 until blocks.length()) {
            val b = blocks.getJSONObject(i)
            val title = b.str("title") ?: continue
            val items = when (b.str("type")) {
                "program-carousel" -> b.optJSONArray("programs")?.let { arr ->
                    (0 until arr.length()).mapNotNull { programItem(arr.getJSONObject(it)) }
                }
                "serie-carousel" -> b.optJSONArray("series")?.let { arr ->
                    (0 until arr.length()).mapNotNull { seriesItem(arr.getJSONObject(it)) }
                }
                else -> null
            }
            if (!items.isNullOrEmpty()) out.add(Section(title, items))
        }
        return out
    }

    data class Page(val items: List<Item>, val total: Int, val raw: Int)

    /** Paginering: de server gebruikt 30 resultaten per pagina. We sturen de
     *  gangbare parameternamen allemaal mee; de server pakt degene die hij kent. */
    private fun pageParams(page: Int): String {
        val o = page * PAGE_SIZE
        return "&offset=$o&from=$o&start=$o&skip=$o&p=${page + 1}&pageNumber=${page + 1}"
    }

    /** De server kent een "alleen afspeelbaar"-filter; we sturen de bekende
     *  parameternamen mee zodat de server de niet-speelbare items al weglaat. */
    private fun playableParam(on: Boolean): String =
        if (on) "&playable=true&isPlayable=true&playableOnly=true" else ""

    private fun searchPage(param: String, page: Int, onlyPlayable: Boolean): Page {
        val d = getData("/search?$param" + pageParams(page) + playableParam(onlyPlayable))
        val arr = d.optJSONArray("results") ?: return Page(emptyList(), 0, 0)
        val items = (0 until arr.length()).mapNotNull { searchItem(arr.getJSONObject(it)) }
        return Page(items, d.optInt("total", items.size), arr.length())
    }

    fun search(query: String, page: Int = 0, onlyPlayable: Boolean = false): Page =
        searchPage("query=" + URLEncoder.encode(query, "UTF-8"), page, onlyPlayable)

    fun episodes(seriesId: String, page: Int = 0, onlyPlayable: Boolean = false): Page {
        val p = searchPage("seriesId=" + URLEncoder.encode(seriesId, "UTF-8"), page, onlyPlayable)
        return p.copy(items = p.items.filter { it.kind == Kind.PROGRAM })
    }

    const val PAGE_SIZE = 30

    // ---------- Videostream ----------

    /** Haalt de door de server gegenereerde gegevens (React flight) uit de HTML. */
    private fun flightData(html: String): String {
        val marker = "self.__next_f.push([1,\""
        val sb = StringBuilder()
        var pos = 0
        while (true) {
            val start = html.indexOf(marker, pos)
            if (start < 0) break
            var i = start + marker.length
            val lit = StringBuilder("\"")
            while (i < html.length) {
                val c = html[i]
                if (c == '\\' && i + 1 < html.length) {
                    lit.append(c).append(html[i + 1]); i += 2; continue
                }
                if (c == '"') break
                lit.append(c); i++
            }
            lit.append('"')
            try {
                sb.append(JSONArray("[$lit]").getString(0))
            } catch (e: Exception) {
            }
            pos = i + 1
        }
        return sb.toString()
    }

    fun stream(programId: String): Stream {
        val html = getText("$SITE/programma/$programId")
        val s = flightData(html)
        val m = Regex(""":T([0-9a-f]+),(https://sk-video\.cdn\.beeldengeluid\.nl/\S*?master\.m3u8\?)""")
            .find(s) ?: throw IOException("Geen video gevonden voor dit programma")
        val len = m.groupValues[1].toInt(16)
        val start = m.groups[2]!!.range.first
        val full = s.substring(start, minOf(s.length, start + len))
        val uri = Uri.parse(full)
        val pol = uri.getQueryParameter("CloudFront-Policy")
        val sig = uri.getQueryParameter("CloudFront-Signature")
        val kp = uri.getQueryParameter("CloudFront-Key-Pair-Id")
        if (pol == null || sig == null || kp == null) return Stream(full, uri.encodedQuery ?: "")
        val q = "Policy=$pol&Signature=$sig&Key-Pair-Id=$kp"
        return Stream(full.substringBefore('?') + "?" + q, q)
    }
}
