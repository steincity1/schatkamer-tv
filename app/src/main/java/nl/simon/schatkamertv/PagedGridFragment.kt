package nl.simon.schatkamertv

import android.os.Bundle
import android.widget.Toast
import androidx.leanback.app.VerticalGridSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.OnItemViewSelectedListener
import androidx.leanback.widget.VerticalGridPresenter

/** Raster dat automatisch de volgende pagina laadt als je bijna onderaan bent. */
abstract class PagedGridFragment : VerticalGridSupportFragment() {

    protected val items = ArrayObjectAdapter(CardPresenter())
    private var page = 0
    private var fetched = 0      // aantal ruwe resultaten opgehaald
    private var total = -1
    private var loading = false
    private var generation = 0
    private val seen = HashSet<String>()

    /** Laadt één pagina (wordt op een achtergrondthread aangeroepen). */
    protected abstract fun load(page: Int): Api.Page

    /** Wordt aangeroepen na elke geladen pagina (op de UI-thread). */
    protected open fun onLoaded(shown: Int, total: Int, first: Boolean) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gridPresenter = VerticalGridPresenter().apply { numberOfColumns = 4 }
        adapter = items
        onItemViewClickedListener = OnItemViewClickedListener { _, item, _, _ ->
            Nav.open(requireActivity(), item)
        }
        setOnItemViewSelectedListener(OnItemViewSelectedListener { _, item, _, _ ->
            val pos = items.indexOf(item)
            if (pos >= 0 && pos >= items.size() - 12) loadMore()
        })
    }

    /** Begin opnieuw (bijv. bij een nieuwe zoekopdracht). */
    fun restart() {
        generation++
        page = 0; fetched = 0; total = -1; loading = false
        seen.clear(); items.clear()
        loadMore()
    }

    fun clear() {
        generation++
        page = 0; fetched = 0; total = 0; loading = false
        seen.clear(); items.clear()
    }

    private fun hasMore() = total < 0 || fetched < total

    private fun loadMore() {
        if (loading || !hasMore()) return
        loading = true
        val gen = generation
        val p = page
        Thread {
            try {
                val res = load(p)
                activity?.runOnUiThread {
                    if (gen != generation) return@runOnUiThread
                    loading = false
                    page = p + 1
                    fetched += res.raw
                    total = res.total
                    if (res.raw == 0) total = fetched   // niets meer
                    val nieuw = res.items.filter { seen.add(it.kind.name + it.id) }
                    // Als de server de pagina-parameter negeert, krijgen we dubbele: dan stoppen.
                    if (p > 0 && nieuw.isEmpty()) total = fetched
                    if (nieuw.isNotEmpty()) items.addAll(items.size(), nieuw)
                    onLoaded(items.size(), total, p == 0)
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    if (gen != generation) return@runOnUiThread
                    loading = false
                    Toast.makeText(activity, "Laden mislukt: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
