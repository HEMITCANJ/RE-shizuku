package moe.shizuku.manager.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Rect
import android.graphics.drawable.InsetDrawable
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
import moe.shizuku.manager.app.ThemeTokens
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
        val optionLayout = ThemeTokens.resource(options.context, R.attr.designOptionLayout)
        options.removeAllViews()
        for (style in StyleRegistry.styles) {
            val card = inflater.inflate(optionLayout, options, false) as MaterialCardView
            card.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (options.childCount > 0) marginStart = (8 * context.resources.displayMetrics.density).toInt()
            }
            card.findViewById<TextView>(R.id.style_option_title).setText(style.title)
            card.findViewById<TextView>(R.id.style_option_description).setText(style.description)
            card.isChecked = style == selected
            card.contentDescription = "${context.getString(style.title)}. ${context.getString(style.description)}"
            // MaterialCardView only supports corner gravities. Keep its checked alpha/tint,
            // but center the drawable on the original end slot, including wrapped text and RTL.
            val slot = card.findViewById<View>(R.id.style_option_icon_slot)
            val mark = requireNotNull(card.checkedIcon)
            card.checkedIcon = object : InsetDrawable(mark, 0) {
                override fun onBoundsChange(bounds: Rect) {
                    super.onBoundsChange(bounds)
                    if (slot.isLaidOut) alignMark()
                }

                fun alignMark() {
                    val target = Rect()
                    slot.getDrawingRect(target)
                    card.offsetDescendantRectToMyCoords(slot, target)
                    mark.bounds = target
                }
            }.also { icon ->
                slot.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> icon.alignMark() }
            }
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
