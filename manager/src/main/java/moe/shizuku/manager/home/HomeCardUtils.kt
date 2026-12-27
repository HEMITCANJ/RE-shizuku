package moe.shizuku.manager.home

import android.graphics.Color
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings

internal fun MaterialCardView.applyConfiguredOpacity() {
    applyConfiguredOpacity(null)
}

internal fun MaterialCardView.applyConfiguredOpacity(sourceColor: Int?) {
    val opacity = ShizukuSettings.getPreferences()
        .getString(ShizukuSettings.CARD_OPACITY, "100")
        ?.toIntOrNull()?.coerceIn(0, 100) ?: 100
    val storedColor = getTag(R.id.home_card_base_color) as? Int
    val color = sourceColor ?: storedColor ?: cardBackgroundColor.defaultColor
    if (sourceColor != null || storedColor == null) {
        setTag(R.id.home_card_base_color, color)
    }
    setCardBackgroundColor(
        Color.argb(Color.alpha(color) * opacity / 100, Color.red(color), Color.green(color), Color.blue(color))
    )
}
