package nl.simon.schatkamertv

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.VerticalGridSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.VerticalGridPresenter

/** Eenvoudig zoekscherm: tekstvak bovenaan, resultaten als raster eronder. */
class SearchActivity : FragmentActivity() {

    private lateinit var query: EditText
    private lateinit var status: TextView
    private lateinit var grid: ResultsFragment
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var current = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        query = findViewById(R.id.query)
        status = findViewById(R.id.status)

        grid = (supportFragmentManager.findFragmentById(R.id.results) as? ResultsFragment)
            ?: ResultsFragment().also {
                supportFragmentManager.beginTransaction().replace(R.id.results, it).commitNow()
            }

        query.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                schedule(query.text.toString(), 0)
                hideKeyboard()
                true
            } else false
        }
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { schedule(s?.toString() ?: "", 800) }
        })
        query.requestFocus()
        main.postDelayed({
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .showSoftInput(query, InputMethodManager.SHOW_IMPLICIT)
        }, 300)
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(query.windowToken, 0)
    }

    private fun schedule(q: String, delay: Long) {
        pending?.let { main.removeCallbacks(it) }
        val r = Runnable { run(q.trim()) }
        pending = r
        main.postDelayed(r, delay)
    }

    private fun run(q: String) {
        if (q == current) return
        current = q
        if (q.length < 2) {
            grid.show(emptyList()); status.text = ""; return
        }
        status.text = "Zoeken naar \"$q\"…"
        Thread {
            try {
                val res = Api.search(q)
                runOnUiThread {
                    if (q != current) return@runOnUiThread
                    // Series eerst, daarna programma's
                    val sorted = res.filter { it.kind == Kind.SERIES } + res.filter { it.kind == Kind.PROGRAM }
                    grid.show(sorted)
                    status.text = if (sorted.isEmpty()) "Niets gevonden voor \"$q\""
                        else "${sorted.size} resultaten – druk op omlaag om te kiezen"
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Zoeken mislukt: ${e.message}" }
            }
        }.start()
    }
}

class ResultsFragment : VerticalGridSupportFragment() {
    private val items = ArrayObjectAdapter(CardPresenter())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gridPresenter = VerticalGridPresenter().apply { numberOfColumns = 4 }
        adapter = items
        onItemViewClickedListener = OnItemViewClickedListener { _, item, _, _ ->
            Nav.open(requireActivity(), item)
        }
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        showTitle(false)
    }

    fun show(list: List<Item>) {
        items.clear()
        if (list.isNotEmpty()) items.addAll(0, list)
    }
}
