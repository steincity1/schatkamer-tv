package nl.simon.schatkamertv

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.BrowseSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.widget.OnItemViewClickedListener

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_frame)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.frame, MainFragment())
                .commit()
        }
        Updater.check(this)
    }
}

class MainFragment : BrowseSupportFragment() {

    private val rows = ArrayObjectAdapter(ListRowPresenter())
    private var apiSections: List<Section> = emptyList()
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Schatkamer  ·  versie ${versionName()}"
        headersState = HEADERS_ENABLED
        isHeadersTransitionOnBackEnabled = true
        brandColor = 0xFF1B1F8A.toInt()
        searchAffordanceColor = 0xFFE5007E.toInt()
        adapter = rows
        setOnSearchClickedListener {
            startActivity(Intent(requireContext(), SearchActivity::class.java))
        }
        onItemViewClickedListener = OnItemViewClickedListener { _, item, _, _ ->
            if (item is String) {
                startActivity(Intent(requireContext(), SearchActivity::class.java)
                    .putExtra(SearchActivity.EXTRA_QUERY, item))
            } else {
                Nav.open(requireActivity(), item)
            }
        }
        load()
    }

    override fun onResume() {
        super.onResume()
        // Verder kijken / favorieten kunnen gewijzigd zijn; opnieuw opbouwen.
        if (loaded) rebuild()
    }

    private fun versionName(): String = try {
        requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    private fun load() {
        Thread {
            try {
                val sections = Api.home()
                activity?.runOnUiThread { apiSections = sections; loaded = true; rebuild() }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    loaded = true; rebuild()
                    Toast.makeText(activity, "Startpagina laden mislukt: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun addRow(title: String, items: List<Item>) {
        if (items.isEmpty()) return
        val a = ArrayObjectAdapter(CardPresenter())
        a.addAll(0, items)
        rows.add(ListRow(HeaderItem(rows.size().toLong(), title), a))
    }

    private fun addTermRow(title: String, terms: List<String>) {
        if (terms.isEmpty()) return
        val a = ArrayObjectAdapter(SearchTermPresenter())
        a.addAll(0, terms)
        rows.add(ListRow(HeaderItem(rows.size().toLong(), title), a))
    }

    private fun rebuild() {
        val ctx = context ?: return
        rows.clear()
        addRow("Verder kijken", Store.continueWatching(ctx))
        addRow("Favorieten", Store.favorites(ctx))
        addTermRow("Eerder gezocht", SearchHistory.all(ctx))
        apiSections.forEach { s ->
            addRow(s.title, Store.applyFilters(ctx, s.items))
        }
    }
}
