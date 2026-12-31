package moe.shizuku.manager.app

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import androidx.annotation.AttrRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.google.android.material.color.MaterialColors
import moe.shizuku.manager.R
import rikka.core.res.isNight

/** Resource-backed tokens: XML and Kotlin resolve the same active theme attributes. */
internal class ThemeTokens(@StyleRes private val light: Int, @StyleRes private val dark: Int) {
    @StyleRes
    fun styleRes(context: Context): Int = if (context.resources.configuration.isNight()) dark else light

    fun applyTo(context: Context, theme: Resources.Theme) {
        theme.applyStyle(styleRes(context), true)
    }

    companion object {
        fun color(context: Context, @AttrRes role: Int): Int =
            MaterialColors.getColor(context, role, 0)

        fun foregroundOnCustomAccent(context: Context, background: Int): Int {
            // Preserve the existing weighted RGB rule, including its strict comparison.
            val brightness = (0.299 * Color.red(background) + 0.587 * Color.green(background) +
                0.114 * Color.blue(background)) / 255.0
            val threshold = integer(context, R.attr.accentForegroundThreshold) / 100.0
            return color(context, if (brightness > threshold) R.attr.accentForegroundOnLight
                else R.attr.accentForegroundOnDark)
        }

        fun dimension(context: Context, @AttrRes role: Int): Float {
            val values = context.obtainStyledAttributes(intArrayOf(role))
            return try {
                check(values.hasValue(0)) { "Missing dimension token $role" }
                values.getDimension(0, 0f)
            } finally {
                values.recycle()
            }
        }

        fun boolean(context: Context, @AttrRes role: Int, default: Boolean): Boolean {
            val values = context.obtainStyledAttributes(intArrayOf(role))
            return try {
                values.getBoolean(0, default)
            } finally {
                values.recycle()
            }
        }

        fun resource(context: Context, @AttrRes role: Int): Int {
            val values = context.obtainStyledAttributes(intArrayOf(role))
            return try {
                values.getResourceId(0, 0).also { check(it != 0) { "Missing resource token $role" } }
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
        tokens.applyTo(context, theme)
}
