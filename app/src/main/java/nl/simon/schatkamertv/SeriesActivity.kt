package nl.simon.schatkamertv

import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity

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

class SeriesFragment : PagedGridFragment() {

    private var seriesId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seriesId = arguments?.getString(SeriesActivity.EXTRA_ID) ?: return
        title = arguments?.getString(SeriesActivity.EXTRA_TITLE) ?: ""
        restart()
    }

    override fun load(page: Int): Api.Page = Api.episodes(seriesId, page)

    override fun onLoaded(shown: Int, total: Int, first: Boolean) {
        if (first && shown == 0) Toast.makeText(activity, "Geen afleveringen gevonden", Toast.LENGTH_LONG).show()
    }
}
