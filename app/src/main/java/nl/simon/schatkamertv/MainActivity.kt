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
            Nav.open(requireActivity(), item)
        }
        load()
    }

    private fun versionName(): String = try {
        requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    private fun load() {
        Thread {
            try {
                val sections = Api.home()
                activity?.runOnUiThread { fill(sections) }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(activity, "Laden mislukt: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun fill(sections: List<Section>) {
        rows.clear()
        sections.forEachIndexed { i, s ->
            val a = ArrayObjectAdapter(CardPresenter())
            a.addAll(0, s.items)
            rows.add(ListRow(HeaderItem(i.toLong(), s.title), a))
        }
    }
}
