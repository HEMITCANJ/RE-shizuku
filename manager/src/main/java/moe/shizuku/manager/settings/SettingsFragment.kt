package moe.shizuku.manager.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.*
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ShizukuSettings.KEEP_START_ON_BOOT
import moe.shizuku.manager.app.ThemeHelper
import moe.shizuku.manager.app.ThemeTokens
import androidx.core.graphics.ColorUtils
import moe.shizuku.manager.app.ThemeHelper.KEY_BLACK_NIGHT_THEME
import moe.shizuku.manager.app.ThemeHelper.KEY_USE_SYSTEM_COLOR
import moe.shizuku.manager.app.ThemeHelper.KEY_CUSTOM_THEME_COLOR
import moe.shizuku.manager.ktx.isComponentEnabled
import moe.shizuku.manager.ktx.setComponentEnabled
import moe.shizuku.manager.ktx.toHtml
import moe.shizuku.manager.receiver.BootCompleteReceiver
import moe.shizuku.manager.utils.CustomTabsHelper
import rikka.core.util.ResourceUtils
import rikka.material.app.LocaleDelegate
import rikka.recyclerview.addEdgeSpacing
import rikka.recyclerview.fixEdgeEffect
import rikka.shizuku.manager.ShizukuLocales
import rikka.widget.borderview.BorderRecyclerView
import java.util.*
import java.io.File
import java.io.FileOutputStream
import moe.shizuku.manager.ShizukuSettings.LANGUAGE as KEY_LANGUAGE
import moe.shizuku.manager.ShizukuSettings.NIGHT_MODE as KEY_NIGHT_MODE

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? moe.shizuku.manager.app.AppActivity)?.let {
            it.applyCustomFont(view)
            it.applyCustomAccent(view)
        }
    }

    private val backgroundPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importSelectedFile(uri, true)
    }
    private val fontPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importSelectedFile(uri, false)
    }

    private lateinit var languagePreference: ListPreference
    private lateinit var nightModePreference: IntegerSimpleMenuPreference
    private lateinit var blackNightThemePreference: TwoStatePreference
    private lateinit var startOnBootPreference: TwoStatePreference
    private lateinit var startupPreference: PreferenceCategory
    private lateinit var translationPreference: Preference
    private lateinit var translationContributorsPreference: Preference
    private lateinit var useSystemColorPreference: TwoStatePreference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = requireContext()

        preferenceManager.setStorageDeviceProtected()
        preferenceManager.sharedPreferencesName = ShizukuSettings.NAME
        preferenceManager.sharedPreferencesMode = Context.MODE_PRIVATE
        setPreferencesFromResource(R.xml.settings, null)

        languagePreference = findPreference(KEY_LANGUAGE)!!
        nightModePreference = findPreference(KEY_NIGHT_MODE)!!
        blackNightThemePreference = findPreference(KEY_BLACK_NIGHT_THEME)!!
        startOnBootPreference = findPreference(KEEP_START_ON_BOOT)!!
        startupPreference = findPreference("startup")!!
        translationPreference = findPreference("translation")!!
        translationContributorsPreference = findPreference("translation_contributors")!!
        useSystemColorPreference = findPreference(KEY_USE_SYSTEM_COLOR)!!

        findPreference<Preference>("custom_background")?.setOnPreferenceClickListener {
            backgroundPicker.launch(arrayOf("image/png", "image/gif"))
            true
        }
        findPreference<Preference>("custom_font")?.setOnPreferenceClickListener {
            fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "application/octet-stream"))
            true
        }
        findPreference<Preference>(KEY_CUSTOM_THEME_COLOR)?.apply {
            summary = if (ThemeHelper.hasCustomThemeColor()) {
                String.format("#%06X", 0xFFFFFF and ThemeHelper.getCustomThemeColor())
            } else {
                getString(R.string.settings_custom_theme_color_summary)
            }
            setOnPreferenceClickListener {
                showThemeColorPicker()
                true
            }
        }
        findPreference<ListPreference>("card_opacity")?.apply {
            value = ShizukuSettings.getPreferences().getString("card_opacity", "100")
            onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, newValue ->
                if (newValue is String) {
                    ShizukuSettings.getPreferences().edit().putString("card_opacity", newValue).apply()
                    activity?.recreate()
                }
                true
            }
        }

        val componentName = ComponentName(context.packageName, BootCompleteReceiver::class.java.name)

        startOnBootPreference.isChecked = context.packageManager.isComponentEnabled(componentName)
        startOnBootPreference.onPreferenceChangeListener =
            Preference.OnPreferenceChangeListener { _: Preference?, newValue: Any ->
                if (newValue is Boolean) {
                    context.packageManager.setComponentEnabled(componentName, newValue)
                    context.packageManager.isComponentEnabled(componentName) == newValue
                } else false
            }
        languagePreference.onPreferenceChangeListener =
            Preference.OnPreferenceChangeListener { _: Preference?, newValue: Any ->
                if (newValue is String) {
                    val locale: Locale = if ("SYSTEM" == newValue) {
                        LocaleDelegate.systemLocale
                    } else {
                        Locale.forLanguageTag(newValue)
                    }
                    LocaleDelegate.defaultLocale = locale
                    activity?.recreate()
                }
                true
            }

        setupLocalePreference()

        nightModePreference.value = ShizukuSettings.getNightMode()
        nightModePreference.onPreferenceChangeListener =
            Preference.OnPreferenceChangeListener { _: Preference?, value: Any? ->
                if (value is Int) {
                    if (ShizukuSettings.getNightMode() != value) {
                        AppCompatDelegate.setDefaultNightMode(value)
                        activity?.recreate()
                    }
                }
                true
            }
        if (ShizukuSettings.getNightMode() != AppCompatDelegate.MODE_NIGHT_NO) {
            blackNightThemePreference.isChecked = ThemeHelper.isBlackNightTheme(context)
            blackNightThemePreference.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _: Preference?, _: Any? ->
                    if (ResourceUtils.isNightMode(context.resources.configuration)) {
                        activity?.recreate()
                    }
                    true
                }
        } else {
            blackNightThemePreference.isVisible = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            useSystemColorPreference.onPreferenceChangeListener =
                Preference.OnPreferenceChangeListener { _: Preference?, value: Any? ->
                    if (value is Boolean) {
                        ShizukuSettings.getPreferences().edit().putBoolean(KEY_USE_SYSTEM_COLOR, value).apply()
                        if (value) ShizukuSettings.getPreferences().edit().remove(KEY_CUSTOM_THEME_COLOR).apply()
                        activity?.recreate()
                    }
                    true
                }
        } else {
            useSystemColorPreference.isVisible = false
        }

        translationPreference.summary =
            context.getString(R.string.settings_translation_summary, context.getString(R.string.app_name))
        translationPreference.setOnPreferenceClickListener {
            CustomTabsHelper.launchUrlOrCopy(context, context.getString(R.string.translation_url))
            true
        }

        val contributors = context.getString(R.string.translation_contributors).toHtml().toString()
        if (contributors.isNotBlank()) {
            translationContributorsPreference.summary = contributors
        } else {
            translationContributorsPreference.isVisible = false
        }

        // Keep the style picker as the first large card in the appearance category.
        findPreference<StyleSwitcherPreference>("ui_style_switcher")?.order = 0
    }

    private fun showThemeColorPicker() {
        val context = requireContext()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        fun pixels(role: Int) = (ThemeTokens.dimension(context, role) + 0.5f).toInt()
        val horizontalPadding = pixels(R.attr.colorPickerHorizontalPadding)
        val previewHeight = pixels(R.attr.colorPreviewHeight)
        val swatchSize = pixels(R.attr.colorSwatchSize)
        val swatchSpacing = pixels(R.attr.colorSwatchSpacing)

        val presets = resources.getStringArray(R.array.theme_color_presets).mapNotNull {
            it.toColorIntOrNull()
        }.toIntArray()
        val initial = if (ThemeHelper.hasCustomThemeColor()) ThemeHelper.getCustomThemeColor()
            else com.google.android.material.color.MaterialColors.getColor(
                requireActivity().window.decorView, com.google.android.material.R.attr.colorPrimary
            )
        val hsv = FloatArray(3).also { Color.colorToHSV(initial, it) }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(horizontalPadding, dp(8), horizontalPadding, dp(8))
        }
        val preview = TextView(context).apply {
            gravity = android.view.Gravity.CENTER
            textSize = 16f
            setTextColor(ThemeTokens.color(context, R.attr.onColorPreview))
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(-1, previewHeight).apply { bottomMargin = dp(12) }
        }
        root.addView(preview)
        val sliderRows = ArrayList<Pair<TextView, SeekBar>>()
        val valueLabels = listOf(R.string.settings_color_hue, R.string.settings_color_saturation, R.string.settings_color_brightness)
        for (index in 0..2) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val label = TextView(context).apply { text = getString(valueLabels[index]); textSize = 13f }
            val seek = SeekBar(context).apply {
                max = if (index == 0) 359 else 100
                progress = if (index == 0) hsv[index].toInt().coerceIn(0, 359) else (hsv[index] * 100).toInt()
            }
            row.addView(label)
            row.addView(seek)
            root.addView(row)
            sliderRows.add(label to seek)
        }
        fun currentColor() = Color.HSVToColor(hsv)
        fun updatePreview() {
            val color = currentColor()
            preview.text = String.format("#%06X", 0xFFFFFF and color)
            preview.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ThemeTokens.dimension(context, R.attr.colorPreviewRadius)
                setColor(color)
            }
        }
        fun setColor(color: Int) {
            Color.colorToHSV(color, hsv)
            sliderRows.forEachIndexed { index, pair ->
                pair.second.progress = if (index == 0) hsv[index].toInt().coerceIn(0, 359) else (hsv[index] * 100).toInt()
            }
            updatePreview()
        }
        val swatchRows = presets.indices.chunked(4)
        swatchRows.forEach { range ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            }
            range.forEach { index ->
                val swatch = View(context).apply {
                    contentDescription = String.format("#%06X", 0xFFFFFF and presets[index])
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(presets[index])
                        setStroke(dp(1), ThemeTokens.color(context, R.attr.swatchOutline))
                    }
                    setOnClickListener { setColor(presets[index]) }
                }
                row.addView(swatch, LinearLayout.LayoutParams(swatchSize, swatchSize).apply {
                    marginStart = swatchSpacing; marginEnd = swatchSpacing
                })
            }
            root.addView(row)
        }
        sliderRows.forEachIndexed { index, pair ->
            pair.second.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    hsv[index] = if (index == 0) progress.toFloat() else progress / 100f
                    updatePreview()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        updatePreview()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.settings_custom_theme_color)
            .setView(root)
            .setNeutralButton(R.string.settings_color_reset) { _, _ ->
                ShizukuSettings.getPreferences().edit().remove(KEY_CUSTOM_THEME_COLOR).apply()
                activity?.recreate()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                ShizukuSettings.getPreferences().edit()
                    .putInt(KEY_CUSTOM_THEME_COLOR, currentColor())
                    .putBoolean(KEY_USE_SYSTEM_COLOR, false)
                    .apply()
                activity?.recreate()
            }
            .show()
    }

    private fun importSelectedFile(uri: Uri, isBackground: Boolean) {
        val suffix = if (isBackground) "background" else "font"
        try {
            val target = File(requireContext().filesDir, "custom-$suffix")
            requireActivity().contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return
            if (isBackground) {
                ShizukuSettings.getPreferences().edit().putString(ShizukuSettings.CUSTOM_BACKGROUND_PATH, target.absolutePath).apply()
            } else {
                Typeface.createFromFile(target)
                ShizukuSettings.getPreferences().edit().putString(ShizukuSettings.CUSTOM_FONT_PATH, target.absolutePath).apply()
            }
            activity?.recreate()
        } catch (e: Exception) {
            android.widget.Toast.makeText(requireContext(), R.string.settings_custom_file_invalid, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreateRecyclerView(
        inflater: LayoutInflater,
        parent: ViewGroup,
        savedInstanceState: Bundle?
    ): RecyclerView {
        val recyclerView = super.onCreateRecyclerView(inflater, parent, savedInstanceState) as BorderRecyclerView
        recyclerView.fixEdgeEffect()
        recyclerView.addEdgeSpacing(bottom = 8f, unit = TypedValue.COMPLEX_UNIT_DIP)
        val density = recyclerView.resources.displayMetrics.density
        val radius = ThemeTokens.dimension(recyclerView.context, R.attr.settingsRowRadius)
        val horizontalMargin = ThemeTokens.dimension(recyclerView.context, R.attr.settingsRowHorizontalMargin).toInt()
        val verticalMargin = ThemeTokens.dimension(recyclerView.context, R.attr.settingsRowVerticalMargin).toInt()
        val categoryUsesRowBackground = ThemeTokens.boolean(
            recyclerView.context, R.attr.settingsCategoryUsesRowBackground, true
        )
        recyclerView.setPadding(
            recyclerView.paddingLeft + (8f * density).toInt(), recyclerView.paddingTop,
            recyclerView.paddingRight + (8f * density).toInt(), recyclerView.paddingBottom
        )
        recyclerView.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                (activity as? moe.shizuku.manager.app.AppActivity)?.let {
                    it.applyCustomFont(view)
                    it.applyCustomAccent(view)
                }
                if (view.getTag(R.id.preference_style_switcher_marker) != true) {
                    val surface = ThemeTokens.color(view.context, com.google.android.material.R.attr.colorSurfaceContainerLow)
                    val shape = GradientDrawable().apply {
                        this.shape = GradientDrawable.RECTANGLE
                        cornerRadius = radius
                        setColor(surface)
                    }
                    val mask = GradientDrawable().apply {
                        this.shape = GradientDrawable.RECTANGLE
                        cornerRadius = radius
                        setColor(ThemeTokens.color(view.context, R.attr.rippleMaskColor))
                    }
                    val accent = ThemeTokens.color(view.context, com.google.android.material.R.attr.colorPrimary)
                    val opacity = ThemeTokens.integer(view.context, R.attr.settingsRippleOpacity)
                    val isCategory = !categoryUsesRowBackground &&
                        (recyclerView.adapter as? PreferenceGroupAdapter)
                            ?.getItem(recyclerView.getChildAdapterPosition(view)) is PreferenceCategory
                    view.background = if (isCategory) null else RippleDrawable(
                        ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, opacity)), shape, mask
                    )
                    val params = view.layoutParams as? RecyclerView.LayoutParams ?: return
                    params.leftMargin = horizontalMargin
                    params.rightMargin = horizontalMargin
                    params.topMargin = verticalMargin
                    params.bottomMargin = verticalMargin
                    view.layoutParams = params
                }
            }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })

        val lp = recyclerView.layoutParams
        if (lp is FrameLayout.LayoutParams) {
            lp.rightMargin = recyclerView.context.resources.getDimension(R.dimen.rd_activity_horizontal_margin).toInt()
            lp.leftMargin = lp.rightMargin
        }

        return recyclerView
    }

    private fun setupLocalePreference() {
        val localeTags = ShizukuLocales.LOCALES
        val displayLocaleTags = ShizukuLocales.DISPLAY_LOCALES

        languagePreference.entries = displayLocaleTags
        languagePreference.entryValues = localeTags

        val currentLocaleTag = languagePreference.value
        val currentLocaleIndex = localeTags.indexOf(currentLocaleTag)
        val currentLocale = ShizukuSettings.getLocale()
        val localizedLocales = mutableListOf<CharSequence>()

        for ((index, displayLocale) in displayLocaleTags.withIndex()) {
            if (index == 0) {
                localizedLocales.add(getString(R.string.follow_system))
                continue
            }

            val locale = Locale.forLanguageTag(displayLocale.toString())
            val localeName = if (!TextUtils.isEmpty(locale.script))
                locale.getDisplayScript(locale)
            else
                locale.getDisplayName(locale)

            val localizedLocaleName = if (!TextUtils.isEmpty(locale.script))
                locale.getDisplayScript(currentLocale)
            else
                locale.getDisplayName(currentLocale)

            localizedLocales.add(
                if (index != currentLocaleIndex) {
                    "$localeName<br><small>$localizedLocaleName<small>".toHtml()
                } else {
                    localizedLocaleName
                }
            )
        }

        languagePreference.entries = localizedLocales.toTypedArray()

        languagePreference.summary = when {
            TextUtils.isEmpty(currentLocaleTag) || "SYSTEM" == currentLocaleTag -> {
                getString(R.string.follow_system)
            }
            currentLocaleIndex != -1 -> {
                val localizedLocale = localizedLocales[currentLocaleIndex]
                val newLineIndex = localizedLocale.indexOf('\n')
                if (newLineIndex == -1) {
                    localizedLocale.toString()
                } else {
                    localizedLocale.subSequence(0, newLineIndex).toString()
                }
            }
            else -> {
                ""
            }
        }
    }

    private fun String.toColorIntOrNull(): Int? = runCatching {
        android.graphics.Color.parseColor(this)
    }.getOrNull()
}
