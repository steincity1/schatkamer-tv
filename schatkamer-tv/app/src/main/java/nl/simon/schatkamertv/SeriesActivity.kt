package nl.simon.schatkamertv

import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.VerticalGridSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.VerticalGridPresenter

class SeriesActivity : FragmentActivity() {
    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_frame)
        if (savedInstanceState == null) {
            val f = SeriesFragment()
            f.arguments = Bundle().apply {
                putString(EXTRA_ID, intent.getStringExtra(EXTRA_ID))
                putString(EXTRA_TITLE, intent.getStringExtra(EXTRA_TITLE))
            }
            supportFragmentManager.beginTransaction().replace(R.id.frame, f).commit()
        }
    }
}

class SeriesFragment : VerticalGridSupportFragment() {

    private val items = ArrayObjectAdapter(CardPresenter())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = arguments?.getString(SeriesActivity.EXTRA_ID) ?: return
        title = arguments?.getString(SeriesActivity.EXTRA_TITLE) ?: ""
        gridPresenter = VerticalGridPresenter().apply { numberOfColumns = 4 }
        adapter = items
        onItemViewClickedListener = OnItemViewClickedListener { _, item, _, _ ->
            Nav.open(requireActivity(), item)
        }
        Thread {
            try {
                val eps = Api.episodes(id)
                activity?.runOnUiThread {
                    items.addAll(0, eps)
                    if (eps.isEmpty()) Toast.makeText(activity, "Geen afleveringen gevonden", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(activity, "Laden mislukt: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
