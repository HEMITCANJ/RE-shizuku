package moe.shizuku.manager.home

import android.os.Build
import android.view.View
import android.view.LayoutInflater
import android.view.ViewGroup
import moe.shizuku.manager.databinding.HomeDeviceInfoBinding
import moe.shizuku.manager.databinding.HomeItemContainerBinding
import rikka.recyclerview.BaseViewHolder
import rikka.recyclerview.BaseViewHolder.Creator

class HomeDeviceInfoViewHolder(private val binding: HomeDeviceInfoBinding, root: View) : BaseViewHolder<Any?>(root) {
    companion object {
        val CREATOR = Creator<Any> { inflater: LayoutInflater, parent: ViewGroup? ->
            val outer = HomeItemContainerBinding.inflate(inflater, parent, false)
            val inner = HomeDeviceInfoBinding.inflate(inflater, outer.root, true)
            HomeDeviceInfoViewHolder(inner, outer.root)
        }
    }

    override fun onBind() {
        binding.deviceTitle.text = itemView.context.getString(moe.shizuku.manager.R.string.home_device_model)
        binding.deviceSummary.text = Build.MODEL
        binding.androidSummary.text = itemView.context.getString(
            moe.shizuku.manager.R.string.home_android_version_value,
            Build.VERSION.RELEASE,
            Build.VERSION.SDK_INT
        )
    }
}
