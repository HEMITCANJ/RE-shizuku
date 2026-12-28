package moe.shizuku.manager.home

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.app.AppBarActivity
import moe.shizuku.manager.databinding.AboutDialogBinding
import moe.shizuku.manager.databinding.HomeActivityBinding
import moe.shizuku.manager.ktx.toHtml
import moe.shizuku.manager.management.appsViewModel
import moe.shizuku.manager.settings.SettingsActivity
import moe.shizuku.manager.utils.AppIconCache
import rikka.core.ktx.unsafeLazy
import rikka.lifecycle.Status
import rikka.lifecycle.viewModels
import rikka.recyclerview.addEdgeSpacing
import rikka.recyclerview.fixEdgeEffect
import rikka.shizuku.Shizuku

abstract class HomeActivity : AppBarActivity() {

    private var appliedThemeKey: String? = null
    private lateinit var homeRecyclerView: androidx.recyclerview.widget.RecyclerView

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        checkServerStatus()
        appsModel.load()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        checkServerStatus()
    }

    private val homeModel by viewModels { HomeViewModel() }
    private val appsModel by appsViewModel()
    private val adapter by unsafeLazy { HomeAdapter(homeModel, appsModel) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedThemeKey = moe.shizuku.manager.app.ThemeHelper.getTheme(this) +
                moe.shizuku.manager.app.ThemeHelper.getColorThemeKey() +
                moe.shizuku.manager.app.ThemeHelper.getUiStyle()

        val binding = HomeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val backgroundPath = ShizukuSettings.getPreferences().getString(ShizukuSettings.CUSTOM_BACKGROUND_PATH, null)
        if (!backgroundPath.isNullOrBlank()) {
            runCatching {
                Drawable.createFromPath(backgroundPath)?.let { drawable ->
                    binding.customBackground.setImageDrawable(drawable)
                    binding.customBackground.visibility = android.view.View.VISIBLE
                    (drawable as? Animatable)?.start()
                }
            }
        }

        homeModel.serviceStatus.observe(this) {
            if (it.status == Status.SUCCESS) {
                val status = homeModel.serviceStatus.value?.data ?: return@observe
                adapter.updateData()
                ShizukuSettings.setLastLaunchMode(if (status.uid == 0) ShizukuSettings.LaunchMethod.ROOT else ShizukuSettings.LaunchMethod.ADB)
            }
        }
        appsModel.grantedCount.observe(this) {
            if (it.status == Status.SUCCESS) {
                adapter.updateData()
            }
        }

        val recyclerView = binding.list
        homeRecyclerView = recyclerView
        recyclerView.adapter = adapter
        recyclerView.addOnChildAttachStateChangeListener(object : androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: android.view.View) {
                applyCustomAccent(view)
                if (view is com.google.android.material.card.MaterialCardView) view.applyConfiguredOpacity()
            }
            override fun onChildViewDetachedFromWindow(view: android.view.View) = Unit
        })
        recyclerView.fixEdgeEffect()
        recyclerView.addEdgeSpacing(top = 12f, bottom = 12f, left = 12f, right = 12f, unit = TypedValue.COMPLEX_UNIT_DIP)

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun onResume() {
        super.onResume()
        val currentThemeKey = moe.shizuku.manager.app.ThemeHelper.getTheme(this) +
                moe.shizuku.manager.app.ThemeHelper.getColorThemeKey() +
                moe.shizuku.manager.app.ThemeHelper.getUiStyle()
        if (appliedThemeKey != null && appliedThemeKey != currentThemeKey) {
            appliedThemeKey = currentThemeKey
            recreate()
            return
        }
        for (index in 0 until homeRecyclerView.childCount) {
            val child = homeRecyclerView.getChildAt(index)
            applyCustomAccent(child)
            if (child is com.google.android.material.card.MaterialCardView) child.applyConfiguredOpacity()
        }
        checkServerStatus()
    }

    private fun checkServerStatus() {
        homeModel.reload()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_about -> {
                val binding = AboutDialogBinding.inflate(LayoutInflater.from(this), null, false)
                binding.sourceCode.movementMethod = LinkMovementMethod.getInstance()
                binding.sourceCode.text = getString(
                    R.string.about_view_source_code,
                    "<b><a href=\"https://github.com/RikkaApps/Shizuku\">GitHub</a></b>"
                ).toHtml()
                binding.icon.setImageBitmap(
                    AppIconCache.getOrLoadBitmap(
                        this,
                        applicationInfo,
                        Process.myUid() / 100000,
                        resources.getDimensionPixelOffset(R.dimen.default_app_icon_size)
                    )
                )
                binding.versionName.text = packageManager.getPackageInfo(packageName, 0).versionName
                MaterialAlertDialogBuilder(this)
                    .setView(binding.root)
                    .show()
                true
            }
            R.id.action_stop -> {
                if (!Shizuku.pingBinder()) {
                    return true
                }
                MaterialAlertDialogBuilder(this)
                    .setMessage(
                        if (ShizukuSettings.getPreferences().getBoolean(ShizukuSettings.CLOSE_USB_DEBUGGING_ON_STOP, false))
                            R.string.dialog_stop_close_usb_debugging
                        else R.string.dialog_stop_message
                    )
                    .setPositiveButton(android.R.string.ok) { _: DialogInterface?, _: Int ->
                        val closeUsbDebugging = ShizukuSettings.getPreferences().getBoolean(
                            ShizukuSettings.CLOSE_USB_DEBUGGING_ON_STOP,
                            false
                        )
                        var usbDebuggingClosed = false
                        try {
                            if (closeUsbDebugging
                                && checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                usbDebuggingClosed = Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, 0)
                            }
                            Shizuku.exit()
                        } catch (e: Throwable) {
                            try {
                                Shizuku.exit()
                            } catch (_: Throwable) {
                            }
                        }
                        if (closeUsbDebugging && !usbDebuggingClosed) {
                            val message = if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                R.string.home_close_usb_debugging_permission_missing
                            } else {
                                R.string.home_close_usb_debugging_failed
                            }
                            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                true
            }
            R.id.action_settings -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

}
