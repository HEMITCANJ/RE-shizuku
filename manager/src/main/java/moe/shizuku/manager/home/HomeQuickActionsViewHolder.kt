package moe.shizuku.manager.home

import android.content.Intent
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
            openDeveloperSettings(
                it,
                "intent:#Intent;component=com.android.settings/com.android.settings.inputmethod.InputMethodAndSubtypeEnablerActivity;S.:settings:show_fragment=com.android.settings.development.WirelessDebuggingFragment;end"
            )
        }
        binding.openDeveloperTiles.setOnClickListener {
            openDeveloperSettings(
                it,
                "intent:#Intent;component=com.android.settings/com.android.settings.inputmethod.InputMethodAndSubtypeEnablerActivity;S.:settings:show_fragment=com.android.settings.development.qstile.DevelopmentTileConfigFragment;end"
            )
        }
    }

    private fun openDeveloperSettings(view: View, uri: String) {
        val context = view.context
        try {
            context.startActivity(Intent.parseUri(uri, Intent.URI_INTENT_SCHEME))
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (_: Throwable) {
                Toast.makeText(context, R.string.home_developer_settings_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }
}
