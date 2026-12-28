package moe.shizuku.manager.settings

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.app.ThemeHelper

class StyleSwitcherPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.preferenceStyle
) : Preference(context, attrs, defStyleAttr) {

    init {
        layoutResource = R.layout.preference_style_switcher
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.setTag(R.id.preference_style_switcher_marker, true)
        val selected = ThemeHelper.getUiStyle()
        val miuix = holder.findViewById(R.id.style_miuix_card) as MaterialCardView
        val material3 = holder.findViewById(R.id.style_material3_card) as MaterialCardView
        val miuixIndicator = holder.findViewById(R.id.style_miuix_selected) as ImageView
        val material3Indicator = holder.findViewById(R.id.style_material3_selected) as ImageView
        miuixIndicator.visibility = if (selected == ThemeHelper.UI_STYLE_MIUIX) View.VISIBLE else View.INVISIBLE
        material3Indicator.visibility = if (selected == ThemeHelper.UI_STYLE_MATERIAL3) View.VISIBLE else View.INVISIBLE

        val tint = resolveColor(com.google.android.material.R.attr.colorPrimary)
        val selectedSurface = resolveColor(com.google.android.material.R.attr.colorSecondaryContainer)
        val normalSurface = resolveColor(com.google.android.material.R.attr.colorSurfaceContainerLow)
        miuix.setCardBackgroundColor(if (selected == ThemeHelper.UI_STYLE_MIUIX) selectedSurface else normalSurface)
        material3.setCardBackgroundColor(if (selected == ThemeHelper.UI_STYLE_MATERIAL3) selectedSurface else normalSurface)
        miuix.strokeColor = if (selected == ThemeHelper.UI_STYLE_MIUIX) tint else resolveColor(com.google.android.material.R.attr.colorOutlineVariant)
        material3.strokeColor = if (selected == ThemeHelper.UI_STYLE_MATERIAL3) tint else resolveColor(com.google.android.material.R.attr.colorOutlineVariant)
        miuix.isCheckable = true
        material3.isCheckable = true
        miuix.isChecked = selected == ThemeHelper.UI_STYLE_MIUIX
        material3.isChecked = selected == ThemeHelper.UI_STYLE_MATERIAL3

        miuix.setOnClickListener { selectStyle(ThemeHelper.UI_STYLE_MIUIX) }
        material3.setOnClickListener { selectStyle(ThemeHelper.UI_STYLE_MATERIAL3) }
        val activity = findActivity(context)
        activity?.applyCustomAccent(holder.itemView)
    }

    private fun selectStyle(style: String) {
        if (ThemeHelper.getUiStyle() == style) return
        ShizukuSettings.getPreferences().edit()
            .putString(ThemeHelper.KEY_UI_STYLE, style)
            .apply()
        notifyChanged()
        findActivity(context)?.recreate()
    }

    private fun resolveColor(attr: Int): Int =
        com.google.android.material.color.MaterialColors.getColor(context, attr, 0)

    private fun findActivity(context: Context): moe.shizuku.manager.app.AppActivity? {
        var current = context
        while (current is android.content.ContextWrapper) {
            if (current is moe.shizuku.manager.app.AppActivity) return current
            current = current.baseContext
        }
        return null
    }

}
