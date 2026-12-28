package moe.shizuku.manager.app

import android.content.Context
import android.content.res.Resources
import androidx.annotation.AttrRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.google.android.material.color.MaterialColors
import rikka.core.res.isNight

/** Resource-backed tokens: XML and Kotlin resolve the same active theme attributes. */
internal class ThemeTokens(@StyleRes private val light: Int, @StyleRes private val dark: Int) {
    @StyleRes
    fun styleRes(context: Context): Int = if (context.resources.configuration.isNight()) dark else light

    fun applyTo(theme: Resources.Theme, night: Boolean) {
        theme.applyStyle(if (night) dark else light, true)
    }

    companion object {
        fun color(context: Context, @AttrRes role: Int): Int =
            MaterialColors.getColor(context, role, 0)

        fun dimension(context: Context, @AttrRes role: Int): Float {
            val values = context.obtainStyledAttributes(intArrayOf(role))
            return try {
                check(values.hasValue(0)) { "Missing dimension token $role" }
                values.getDimension(0, 0f)
            } finally {
                values.recycle()
            }
        }

        fun integer(context: Context, @AttrRes role: Int): Int {
            val values = context.obtainStyledAttributes(intArrayOf(role))
            return try {
                check(values.hasValue(0)) { "Missing integer token $role" }
                values.getInt(0, 0)
            } finally {
                values.recycle()
            }
        }
    }
}

internal data class DesignStyle(
    val id: String,
    @StringRes val title: Int,
    @StringRes val description: Int,
    val tokens: ThemeTokens
) {
    fun applyTo(context: Context, theme: Resources.Theme) =
        tokens.applyTo(theme, context.resources.configuration.isNight())
}
