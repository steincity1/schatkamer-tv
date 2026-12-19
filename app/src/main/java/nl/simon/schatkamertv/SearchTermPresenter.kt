package nl.simon.schatkamertv

import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView
import androidx.leanback.widget.Presenter

/** Toont een eerdere zoekterm als een brede tegel op het hoofdscherm (browse-rij). */
class SearchTermPresenter : Presenter() {

    override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
        val d = parent.resources.displayMetrics.density
        val tv = TextView(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams((240 * d).toInt(), (120 * d).toInt())
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 18f
            setPadding((16 * d).toInt(), 0, (16 * d).toInt(), 0)
            isFocusable = true
            isFocusableInTouchMode = true
            val base = 0xFF2A2F7A.toInt()
            setBackgroundColor(base)
            setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) 0xFF3A42A8.toInt() else base) }
        }
        return ViewHolder(tv)
    }

    override fun onBindViewHolder(viewHolder: ViewHolder, item: Any?) {
        (viewHolder.view as TextView).text = "🔍  ${item as? String ?: ""}"
    }

    override fun onUnbindViewHolder(viewHolder: ViewHolder) {}
}
