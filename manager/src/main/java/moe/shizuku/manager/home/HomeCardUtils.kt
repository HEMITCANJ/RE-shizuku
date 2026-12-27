package moe.shizuku.manager.home

import android.graphics.Color
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.ShizukuSettings

internal fun MaterialCardView.applyConfiguredOpacity() {
    val opacity = ShizukuSettings.getPreferences()
        .getString(ShizukuSettings.CARD_OPACITY, "100")
        ?.toIntOrNull()?.coerceIn(0, 100) ?: 100
    val color = cardBackgroundColor.defaultColor
    setCardBackgroundColor(Color.argb(255 * opacity / 100, Color.red(color), Color.green(color), Color.blue(color)))
}
