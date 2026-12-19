package nl.simon.schatkamertv

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity

/** Eenvoudig zoekscherm: tekstvak bovenaan, resultaten als raster eronder,
 *  en een zoekgeschiedenis zolang het zoekvak leeg is. */
class SearchActivity : FragmentActivity() {

    companion object {
        const val EXTRA_QUERY = "query"
    }


    private lateinit var query: EditText
    private lateinit var status: TextView
    private lateinit var grid: ResultsFragment
    private lateinit var history: View
    private lateinit var historyList: LinearLayout
    private lateinit var filterPlayable: Button
    private lateinit var filterType: Button
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var current = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        query = findViewById(R.id.query)
        status = findViewById(R.id.status)
        history = findViewById(R.id.history)
        historyList = findViewById(R.id.historyList)
        filterPlayable = findViewById(R.id.filterPlayable)
        filterType = findViewById(R.id.filterType)
        // Zorg dat de pijltjes vanuit het zoekvak op de filterknoppen landen,
        // en geef ze een duidelijke markering als ze geselecteerd zijn.
        query.nextFocusDownId = R.id.filterPlayable
        glow(filterPlayable)
        glow(filterType)
        updateFilterLabels()
        filterPlayable.setOnClickListener {
            Store.setOnlyPlayable(this, !Store.onlyPlayable(this))
            updateFilterLabels(); reapplyFilters()
        }
        filterType.setOnClickListener {
            val next = when (Store.typeFilter(this)) {
                "alle" -> "video"; "video" -> "audio"; else -> "alle"
            }
            Store.setTypeFilter(this, next)
            updateFilterLabels(); reapplyFilters()
        }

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

        showHistory()

        // Zoekterm meegegeven vanaf het hoofdscherm? Meteen uitvoeren.
        val preset = intent.getStringExtra(EXTRA_QUERY)
        if (!preset.isNullOrBlank()) {
            query.setText(preset)
            query.setSelection(preset.length)
            hideKeyboard()
            run(preset.trim())
        }
    }

    private fun glow(b: Button) {
        val base = 0x22FFFFFF.toInt()
        b.setBackgroundColor(base)
        b.setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) 0x55FFFFFF.toInt() else base) }
    }

    private fun updateFilterLabels() {
        filterPlayable.text = if (Store.onlyPlayable(this)) "Alleen afspeelbaar: aan" else "Alleen afspeelbaar: uit"
        filterType.text = when (Store.typeFilter(this)) {
            "video" -> "Type: video"; "audio" -> "Type: audio"; else -> "Type: alles"
        }
    }

    private fun reapplyFilters() {
        if (current.length >= 2) grid.search(current)
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(query.windowToken, 0)
    }

    /** Vanaf de bovenste rij resultaten met pijltje-omhoog terug naar het zoekvak. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            val f = currentFocus
            val results = findViewById<View>(R.id.results)
            if (f != null && isDescendant(results, f) && grid.gridAtTop()) {
                query.requestFocus()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isDescendant(parent: View?, child: View?): Boolean {
        var v: android.view.ViewParent? = child?.parent
        while (v != null) {
            if (v === parent) return true
            v = v.parent
        }
        return false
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
            grid.clear(); status.text = ""
            showHistory()
            return
        }
        history.visibility = View.GONE
        grid.view?.visibility = View.VISIBLE
        status.text = "Zoeken naar \"$q\"…"
        grid.search(q)
    }

    fun onResults(shown: Int, total: Int) {
        if (shown > 0) SearchHistory.add(this, current)
        status.text = when {
            shown == 0 -> "Niets gevonden voor \"$current\""
            shown < total -> "$total resultaten – scroll omlaag om meer te laden"
            else -> "$shown resultaten"
        }
    }

    // ---------- Zoekgeschiedenis ----------

    private fun dp(v: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun showHistory() {
        val terms = SearchHistory.all(this)
        grid.view?.visibility = View.GONE
        historyList.removeAllViews()

        if (terms.isEmpty()) {
            history.visibility = View.GONE
            return
        }
        history.visibility = View.VISIBLE

        val kop = TextView(this).apply {
            text = "Eerder gezocht"
            setTextColor(0xCCFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, dp(8), 0, dp(6))
        }
        historyList.addView(kop)

        for (term in terms) historyList.addView(historyRow(term))

        // Alles wissen
        val wis = makeButton("Alles wissen", 0x33FF6A55.toInt())
        wis.setOnClickListener {
            SearchHistory.clear(this)
            showHistory()
            query.requestFocus()
        }
        historyList.addView(wis, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })
    }

    private fun historyRow(term: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val rij = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) }

        val zoek = makeButton(term, 0x22FFFFFF.toInt()).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        zoek.setOnClickListener {
            query.setText(term)
            query.setSelection(term.length)
            hideKeyboard()
            run(term)
        }
        val wis = makeButton("✕", 0x22FFFFFF.toInt())
        wis.setOnClickListener {
            SearchHistory.remove(this, term)
            showHistory()
        }

        row.addView(zoek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(wis, LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginStart = dp(8) })
        row.layoutParams = rij
        return row
    }

    private fun makeButton(text: String, bg: Int): Button {
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setBackgroundColor(bg)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isFocusable = true
            isFocusableInTouchMode = true
            // iets lichter maken bij focus
            setOnFocusChangeListener { v, f ->
                v.setBackgroundColor(if (f) 0x55FFFFFF.toInt() else bg)
            }
        }
    }
}

class ResultsFragment : PagedGridFragment() {
    private var q = ""

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        showTitle(false)
    }

    fun search(query: String) { q = query; restart() }

    /** True als de focus op de bovenste rij staat (eerste 4 tegels). */
    fun gridAtTop(): Boolean {
        val rv = findRecycler(view) ?: return true
        val fc = rv.focusedChild ?: return true
        val pos = rv.getChildAdapterPosition(fc)
        if (pos == androidx.recyclerview.widget.RecyclerView.NO_POSITION) return true
        return pos < 4   // 4 kolommen = bovenste rij
    }

    private fun findRecycler(v: View?): androidx.recyclerview.widget.RecyclerView? {
        if (v is androidx.recyclerview.widget.RecyclerView) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findRecycler(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    override fun load(page: Int): Api.Page {
        val ctx = requireContext()
        val p = Api.search(q, page, Store.onlyPlayable(ctx))
        val f = Store.applyFilters(ctx, p.items)
        // Per pagina: series eerst, daarna programma's
        return p.copy(items = f.filter { it.kind == Kind.SERIES } + f.filter { it.kind == Kind.PROGRAM })
    }

    override fun onLoaded(shown: Int, total: Int, first: Boolean) {
        (activity as? SearchActivity)?.onResults(shown, total)
    }
}
