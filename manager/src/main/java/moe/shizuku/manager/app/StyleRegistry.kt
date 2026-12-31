package moe.shizuku.manager.app

import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings

internal object StyleRegistry {
    private const val KEY = "ui_style"

    val default = DesignStyle(
        "MIUIX", R.string.settings_style_miuix, R.string.settings_style_miuix_summary,
        ThemeTokens(R.style.ThemeTokens_Minux_Light, R.style.ThemeTokens_Minux_Dark)
    )
    val styles = listOf(
        default,
        DesignStyle(
            "MATERIAL3", R.string.settings_style_material3, R.string.settings_style_material3_summary,
            ThemeTokens(R.style.ThemeOverlay_MaterialDesign3_Light, R.style.ThemeOverlay_MaterialDesign3_Dark)
        )
    )
    private val byId = styles.associateBy(DesignStyle::id).also { index ->
        check(index.size == styles.size) { "Duplicate design style IDs" }
    }

    fun resolve(id: String?): DesignStyle = byId[id] ?: default

    fun selected(): DesignStyle = resolve(ShizukuSettings.getPreferences().getString(KEY, null))

    fun select(id: String): Boolean {
        val style = byId[id] ?: return false
        if (selected() == style) return false
        ShizukuSettings.getPreferences().edit().putString(KEY, style.id).apply()
        return true
    }
}
