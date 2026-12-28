package moe.shizuku.manager.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.LinearLayout.LayoutParams
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.R
import moe.shizuku.manager.app.StyleRegistry

class StyleSwitcherPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {

    init {
        layoutResource = R.layout.preference_style_switcher
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.setTag(R.id.preference_style_switcher_marker, true)
        val options = holder.findViewById(R.id.style_options) as LinearLayout
        val inflater = LayoutInflater.from(options.context)
        val selected = StyleRegistry.selected()
        options.removeAllViews()
        for (style in StyleRegistry.styles) {
            val card = inflater.inflate(R.layout.item_design_style, options, false) as MaterialCardView
            card.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (options.childCount > 0) marginStart = (8 * context.resources.displayMetrics.density).toInt()
            }
            card.findViewById<TextView>(R.id.style_option_title).setText(style.title)
            card.findViewById<TextView>(R.id.style_option_description).setText(style.description)
            card.isChecked = style == selected
            card.contentDescription = "${context.getString(style.title)}. ${context.getString(style.description)}"
            card.findViewById<View>(R.id.style_option_indicator).visibility =
                if (card.isChecked) View.VISIBLE else View.INVISIBLE
            card.setOnClickListener {
                if (StyleRegistry.select(style.id)) context.findActivity()?.recreate()
            }
            options.addView(card)
        }
    }

    private fun Context.findActivity(): Activity? {
        var current = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
