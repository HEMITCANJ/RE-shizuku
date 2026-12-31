package moe.shizuku.manager.app

import android.content.res.Resources
import android.content.res.Resources.Theme
import android.graphics.Color
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.ImageView
import androidx.annotation.RequiresApi
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import rikka.core.res.isNight
import rikka.core.res.resolveColor
import rikka.material.app.MaterialActivity

abstract class AppActivity : MaterialActivity() {

    override fun computeUserThemeKey(): String {
        return "${ThemeHelper.getTheme(this)}:${ThemeHelper.getColorThemeKey()}:${StyleRegistry.selected().id}"
    }

    override fun onApplyUserThemeResource(theme: Theme, isDecorView: Boolean) {
        theme.applyStyle(ThemeHelper.getThemeStyleRes(this), true)

        StyleRegistry.selected().applyTo(this, theme)

        if (ThemeHelper.isUsingSystemColor()) {
            if (resources.configuration.isNight())
                theme.applyStyle(R.style.ThemeOverlay_DynamicColors_Dark, true)
            else
                theme.applyStyle(R.style.ThemeOverlay_DynamicColors_Light, true)
        }

    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
    }

    fun applyCustomFont(view: android.view.View = window.decorView) {
        val fontPath = ShizukuSettings.getPreferences().getString(ShizukuSettings.CUSTOM_FONT_PATH, null)
        if (!fontPath.isNullOrBlank()) {
            runCatching { view.setTypefaceRecursively(Typeface.createFromFile(fontPath)) }
        }
    }

    fun applyCustomAccent(view: View) {
        if (!ThemeHelper.hasCustomThemeColor()) return
        val tint = ColorStateList.valueOf(ThemeHelper.getCustomThemeColor())
        val primary = android.util.TypedValue()
        val hasPrimary = theme.resolveAttribute(com.google.android.material.R.attr.colorPrimary, primary, true)
        val basePrimary = if (hasPrimary) {
            if (primary.resourceId != 0) runCatching { resources.getColor(primary.resourceId, theme) }.getOrDefault(primary.data) else primary.data
        } else Int.MIN_VALUE
        fun withAlpha(color: Int, alpha: Int) = (color and 0x00ffffff) or (alpha shl 24)
        when (view) {
            is com.google.android.material.materialswitch.MaterialSwitch -> {
                val onSurface = com.google.android.material.color.MaterialColors.getColor(
                    view, com.google.android.material.R.attr.colorOnSurfaceVariant,
                    ThemeTokens.color(this, R.attr.accentNeutralFallback)
                )
                view.thumbTintList = ColorStateList(
                    arrayOf(
                        intArrayOf(-android.R.attr.state_enabled),
                        intArrayOf(android.R.attr.state_checked),
                        intArrayOf()
                    ),
                    intArrayOf(
                        withAlpha(onSurface, ThemeTokens.integer(this, R.attr.accentDisabledContentAlpha)),
                        ThemeHelper.getCustomThemeColor(),
                        onSurface
                    )
                )
                view.trackTintList = ColorStateList(
                    arrayOf(
                        intArrayOf(-android.R.attr.state_enabled),
                        intArrayOf(android.R.attr.state_checked),
                        intArrayOf()
                    ),
                    intArrayOf(
                        withAlpha(onSurface, ThemeTokens.integer(this, R.attr.accentDisabledContainerAlpha)),
                        withAlpha(ThemeHelper.getCustomThemeColor(), ThemeTokens.integer(this, R.attr.accentSelectedTrackAlpha)),
                        withAlpha(onSurface, ThemeTokens.integer(this, R.attr.accentUnselectedTrackAlpha))
                    )
                )
            }
            is com.google.android.material.button.MaterialButton -> {
                if (!ThemeTokens.boolean(view.context, R.attr.buttonUsesCustomAccent, true)) return
                val color = ThemeHelper.getCustomThemeColor()
                val contentColor = ThemeTokens.foregroundOnCustomAccent(view.context, color)
                val disabled = intArrayOf(-android.R.attr.state_enabled)
                val normal = intArrayOf()
                view.backgroundTintList = ColorStateList(
                    arrayOf(disabled, normal),
                    intArrayOf(withAlpha(color, ThemeTokens.integer(this, R.attr.accentDisabledContainerAlpha)), color)
                )
                val contentTint = ColorStateList(
                    arrayOf(disabled, normal),
                    intArrayOf(withAlpha(contentColor, ThemeTokens.integer(this, R.attr.accentDisabledContentAlpha)), contentColor)
                )
                view.iconTint = contentTint
                view.setTextColor(contentTint)
            }
            is CompoundButton -> view.buttonTintList = tint
            is ImageView -> if (view.imageTintList?.defaultColor == basePrimary) view.imageTintList = tint
            is android.widget.TextView -> if (view.currentTextColor == basePrimary) view.setTextColor(tint)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) applyCustomAccent(view.getChildAt(index))
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onApplyTranslucentSystemBars() {
        super.onApplyTranslucentSystemBars()

        val window = window
        val theme = theme

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window?.decorView?.post {
                if (window.decorView.rootWindowInsets?.systemWindowInsetBottom ?: 0 >= Resources.getSystem().displayMetrics.density * 40) {
                    window.navigationBarColor =
                        theme.resolveColor(android.R.attr.navigationBarColor) and 0x00ffffff or -0x20000000
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                    }
                } else {
                    window.navigationBarColor = Color.TRANSPARENT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = true
                    }
                }
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        if (!super.onSupportNavigateUp()) {
            finish()
        }
        return true
    }
}

private fun android.view.View.setTypefaceRecursively(font: Typeface) {
    if (this is android.widget.TextView) setTypeface(font)
    if (this is android.view.ViewGroup) {
        for (index in 0 until childCount) getChildAt(index).setTypefaceRecursively(font)
    }
}
