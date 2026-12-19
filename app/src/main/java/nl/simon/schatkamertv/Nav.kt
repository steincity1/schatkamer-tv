package nl.simon.schatkamertv

import android.app.Activity
import android.content.Intent
import android.widget.Toast

object Nav {
    fun open(activity: Activity, item: Any?) {
        val it = item as? Item ?: return
        when (it.kind) {
            Kind.PROGRAM -> {
                if (!it.playable) {
                    Toast.makeText(activity, "Dit programma is niet af te spelen", Toast.LENGTH_SHORT).show()
                    return
                }
                activity.startActivity(
                    Intent(activity, PlayerActivity::class.java)
                        .putExtra(PlayerActivity.EXTRA_ID, it.id)
                        .putExtra(PlayerActivity.EXTRA_TITLE, it.title)
                        .putExtra(PlayerActivity.EXTRA_SUBTITLE, it.subtitle)
                        .putExtra(PlayerActivity.EXTRA_IMAGE, it.image)
                        .putExtra(PlayerActivity.EXTRA_DATE, it.date)
                        .putExtra(PlayerActivity.EXTRA_MEDIATYPE, it.mediaType)
                )
            }
            Kind.SERIES -> activity.startActivity(
                Intent(activity, SeriesActivity::class.java)
                    .putExtra(SeriesActivity.EXTRA_ID, it.id)
                    .putExtra(SeriesActivity.EXTRA_TITLE, it.title)
            )
        }
    }
}
