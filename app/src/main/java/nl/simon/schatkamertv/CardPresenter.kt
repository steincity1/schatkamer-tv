package nl.simon.schatkamertv

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.leanback.widget.BaseCardView
import androidx.leanback.widget.ImageCardView
import androidx.leanback.widget.Presenter
import com.bumptech.glide.Glide

class CardPresenter : Presenter() {

    override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
        val card = ImageCardView(parent.context)
        card.isFocusable = true
        card.isFocusableInTouchMode = true
        card.cardType = BaseCardView.CARD_TYPE_INFO_UNDER
        card.setInfoVisibility(BaseCardView.CARD_REGION_VISIBLE_ALWAYS)
        val d = parent.resources.displayMetrics.density
        card.setMainImageDimensions((240 * d).toInt(), (135 * d).toInt())
        card.setBackgroundColor(0xFF1B1F5E.toInt())
        return ViewHolder(card)
    }

    override fun onBindViewHolder(viewHolder: ViewHolder, item: Any?) {
        val it = item as? Item ?: return
        val card = viewHolder.view as ImageCardView
        card.titleText = it.title
        card.contentText = if (it.kind == Kind.PROGRAM && !it.playable)
            "Niet af te spelen · ${it.subtitle}" else it.subtitle
        val placeholder = ColorDrawable(0xFF2A2F7A.toInt())
        val img = card.mainImageView ?: return
        if (it.image != null) {
            Glide.with(card.context)
                .load(Api.thumb(it.image))
                .centerCrop()
                .placeholder(placeholder)
                .error(placeholder)
                .into(img)
        } else {
            Glide.with(card.context).clear(img)
            card.mainImage = placeholder
        }
    }

    override fun onUnbindViewHolder(viewHolder: ViewHolder) {
        val card = viewHolder.view as ImageCardView
        card.mainImageView?.let { Glide.with(card.context).clear(it) }
        card.mainImage = null
    }
}
