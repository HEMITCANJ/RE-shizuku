package moe.shizuku.manager.home

import android.content.Intent
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.databinding.HomeItemContainerBinding
import moe.shizuku.manager.databinding.HomeQuickActionsBinding
import rikka.recyclerview.BaseViewHolder
import rikka.recyclerview.BaseViewHolder.Creator

class HomeQuickActionsViewHolder(binding: HomeQuickActionsBinding, root: View) : BaseViewHolder<Any?>(root) {
    companion object {
        val CREATOR = Creator<Any> { inflater: LayoutInflater, parent: ViewGroup? ->
            val outer = HomeItemContainerBinding.inflate(inflater, parent, false)
            val inner = HomeQuickActionsBinding.inflate(inflater, outer.root, true)
            HomeQuickActionsViewHolder(inner, outer.root)
        }
    }

    init {
        binding.closeUsbDebuggingOnStop.isChecked = ShizukuSettings.getPreferences().getBoolean(
            ShizukuSettings.CLOSE_USB_DEBUGGING_ON_STOP,
            false
        )
        binding.closeUsbDebuggingOnStop.setOnCheckedChangeListener { _, checked ->
            ShizukuSettings.getPreferences().edit()
                .putBoolean(ShizukuSettings.CLOSE_USB_DEBUGGING_ON_STOP, checked)
                .apply()
        }
        binding.openWirelessDebugging.setOnClickListener {
            openSettings(it, "com.android.settings.development.WirelessDebuggingFragment")
        }
        binding.openDeveloperTiles.setOnClickListener {
            openSettings(it, "com.android.settings.development.qstile.DevelopmentTileConfigFragment")
        }
    }

    private fun openSettings(view: View, fragment: String) {
        val context = view.context
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            putExtra(":settings:show_fragment", fragment)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(context, R.string.home_developer_settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }
}
