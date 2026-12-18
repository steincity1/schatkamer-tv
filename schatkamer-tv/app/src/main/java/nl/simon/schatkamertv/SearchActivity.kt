package nl.simon.schatkamertv

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.SearchSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.widget.ObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener

class SearchActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_frame)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.frame, SearchFragment()).commit()
        }
    }
}

class SearchFragment : SearchSupportFragment(), SearchSupportFragment.SearchResultProvider {

    companion object { private const val REQ_SPEECH = 16 }

    private val rows = ArrayObjectAdapter(ListRowPresenter())
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var current = ""

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSearchResultProvider(this)
        setOnItemViewClickedListener(OnItemViewClickedListener { _, item, _, _ ->
            Nav.open(requireActivity(), item)
        })
        setSpeechRecognitionCallback {
            try {
                startActivityForResult(recognizerIntent, REQ_SPEECH)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(activity, "Spraak zoeken is niet beschikbaar", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun getResultsAdapter(): ObjectAdapter = rows

    override fun onQueryTextChange(newQuery: String): Boolean {
        schedule(newQuery, 700)
        return true
    }

    override fun onQueryTextSubmit(query: String): Boolean {
        schedule(query, 0)
        return true
    }

    private fun schedule(q: String, delay: Long) {
        pending?.let { main.removeCallbacks(it) }
        val r = Runnable { run(q.trim()) }
        pending = r
        main.postDelayed(r, delay)
    }

    private fun run(q: String) {
        current = q
        if (q.length < 2) { rows.clear(); return }
        Thread {
            try {
                val res = Api.search(q)
                activity?.runOnUiThread {
                    if (q != current) return@runOnUiThread
                    rows.clear()
                    val series = res.filter { it.kind == Kind.SERIES }
                    val progs = res.filter { it.kind == Kind.PROGRAM }
                    if (series.isNotEmpty()) {
                        val a = ArrayObjectAdapter(CardPresenter()); a.addAll(0, series)
                        rows.add(ListRow(HeaderItem(0, "Series"), a))
                    }
                    if (progs.isNotEmpty()) {
                        val a = ArrayObjectAdapter(CardPresenter()); a.addAll(0, progs)
                        rows.add(ListRow(HeaderItem(1, "Programma's"), a))
                    }
                    val msg = if (res.isEmpty()) "Niets gevonden voor \"$q\""
                        else "${res.size} resultaten voor \"$q\" – druk op omlaag"
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(activity, "Zoeken mislukt: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH && resultCode == Activity.RESULT_OK && data != null) {
            setSearchQuery(data, true)
        }
    }
}
