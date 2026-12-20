package moe.shizuku.manager.home

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.os.Build.VERSION_CODES
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.*
import moe.shizuku.manager.databinding.AdbPairDialogBinding
import rikka.lifecycle.viewModels
import java.net.ConnectException

@RequiresApi(VERSION_CODES.R)
class AdbPairDialogFragment : DialogFragment() {

    companion object {
        private const val ARG_RESTORED_CODE = "restored_pairing_code"
        private const val ARG_RESTORED_PENDING_CODE = "restored_pending_pairing_code"
    }

    private lateinit var binding: AdbPairDialogBinding

    private val viewModel by viewModels { ViewModel(requireContext()) }
    private var submittedCode: String? = null
    private var receiverRegistered = false
    private var pendingPairingCode: String? = null
    private var overlayRecreationScheduled = false
    private var preservePairingSessionOnDismiss = false

    private val pairingCodeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val code = intent.getStringExtra(AdbPairingCodeReceiver.EXTRA_CODE) ?: return
            acceptPairingCode(code)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        binding = AdbPairDialogBinding.inflate(LayoutInflater.from(context))
        arguments?.getString(ARG_RESTORED_CODE)?.let { binding.pairingCode.editText?.setText(it) }
        pendingPairingCode = arguments?.getString(ARG_RESTORED_PENDING_CODE)

        val builder = MaterialAlertDialogBuilder(context).apply {
            setTitle(R.string.dialog_adb_pairing_title)
            setView(binding.root)
            setNegativeButton(android.R.string.cancel, null)
            setPositiveButton(android.R.string.ok, null)
            setNeutralButton(R.string.development_settings, null)
        }
        val dialog = builder.create()
        dialog.setCanceledOnTouchOutside(false)
        if (Build.VERSION.SDK_INT >= VERSION_CODES.M && Settings.canDrawOverlays(context)) {
            dialog.window?.apply {
                setType(overlayWindowType())
                setDimAmount(0f)
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setGravity(Gravity.BOTTOM)
                attributes = attributes.apply {
                    width = WindowManager.LayoutParams.MATCH_PARENT
                    y = 12
                }
            }
        }
        dialog.setOnShowListener { onDialogShow(dialog) }
        return dialog
    }

    private fun onDialogShow(dialog: AlertDialog) {
        binding.pairingCode.editText!!.doAfterTextChanged {
            binding.pairingCode.error = null
        }

        binding.pairingCode.error = null

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isVisible = false

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val intent = if (Build.VERSION.SDK_INT >= VERSION_CODES.M
                && !Settings.canDrawOverlays(it.context)) {
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = android.net.Uri.parse("package:${it.context.packageName}")
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                    putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                }
            }
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            try {
                it.context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                updateOverlayWindow()
            }
        }

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val context = it.context
            val port = try {
                binding.port.editText!!.text.toString().toInt()
            } catch (e: Exception) {
                -1
            }
            if (port > 65535 || port < 1) {
                binding.port.isVisible = true
                binding.port.error = context.getString(R.string.dialog_adb_invalid_port)
                return@setOnClickListener
            }

            val password = binding.pairingCode.editText!!.text.toString()
            if (!password.matches(Regex("\\d{6}"))) {
                binding.pairingCode.error = context.getString(R.string.paring_code_is_wrong)
                return@setOnClickListener
            }
            submittedCode = password
            updateOverlayWindow(visible = false)
            viewModel.run(port, password)
        }

        viewModel.port.observe(this) {
            if (it == -1) {
                dialog.setTitle(R.string.dialog_adb_pairing_discovery)
                binding.text1.isVisible = true
                binding.pairingCode.isVisible = false
                binding.port.editText!!.setText(it.toString())
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isVisible = false
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isVisible = true
            } else {
                dialog.setTitle(R.string.dialog_adb_pairing_title)
                binding.text1.isVisible = false
                binding.pairingCode.isVisible = true
                binding.port.editText!!.setText(it.toString())
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isVisible = true
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isVisible = true
                submitPendingPairingCode(it)
            }
        }
        updateOverlayButton(dialog)
    }

    override fun onStart() {
        super.onStart()
        AdbPairingCodeReceiver.setPairingSessionActive(requireContext(), true)
        registerPairingCodeReceiver()
        updateOverlayWindow()
    }

    override fun onResume() {
        super.onResume()
        AdbPairingCodeReceiver.setPairingSessionActive(requireContext(), true)
        if (shouldRecreateForOverlayPermission()) {
            if (!overlayRecreationScheduled) {
                overlayRecreationScheduled = true
                preservePairingSessionOnDismiss = true
                requireActivity().window.decorView.post {
                    overlayRecreationScheduled = false
                    if (!isAdded || !shouldRecreateForOverlayPermission()) return@post
                    val manager = parentFragmentManager
                    val dialogTag = tag ?: javaClass.simpleName
                    val savedArguments = Bundle().apply {
                        arguments?.let(::putAll)
                        binding.pairingCode.editText?.text?.toString()
                            ?.takeIf { it.matches(Regex("\\d{6}")) }
                            ?.let { putString(ARG_RESTORED_CODE, it) }
                        pendingPairingCode?.let { putString(ARG_RESTORED_PENDING_CODE, it) }
                    }
                    dismissAllowingStateLoss()
                    manager.executePendingTransactions()
                    AdbPairDialogFragment().apply { arguments = savedArguments }.show(manager, dialogTag)
                }
            }
            return
        }
        AdbPairingCodeReceiver.takePendingCode(requireContext())?.let(::acceptPairingCode)
        updateOverlayWindow()
        dialog?.let(::updateOverlayButton)
    }

    override fun onStop() {
        if (receiverRegistered) {
            requireContext().unregisterReceiver(pairingCodeReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    private fun registerPairingCodeReceiver() {
        if (receiverRegistered) return
        ContextCompat.registerReceiver(
            requireContext(),
            pairingCodeReceiver,
            IntentFilter(AdbPairingCodeReceiver.ACTION_CODE_FOUND),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    override fun onDismiss(dialog: android.content.DialogInterface) {
        if (!preservePairingSessionOnDismiss) {
            AdbPairingCodeReceiver.setPairingSessionActive(requireContext(), false)
        }
        super.onDismiss(dialog)
    }

    private fun acceptPairingCode(code: String) {
        if (!code.matches(Regex("\\d{6}")) || submittedCode == code) return
        pendingPairingCode = code
        submitPendingPairingCode(viewModel.port.value ?: -1)
    }

    private fun submitPendingPairingCode(port: Int) {
        val code = pendingPairingCode ?: return
        if (port !in 1..65535 || submittedCode == code) return
        pendingPairingCode = null
        submittedCode = code
        binding.pairingCode.editText?.setText(code)
        updateOverlayWindow(visible = false)
        viewModel.run(port, code)
    }

    private fun updateOverlayButton(dialog: AlertDialog) {
        val overlayGranted = Build.VERSION.SDK_INT >= VERSION_CODES.M
                && Settings.canDrawOverlays(requireContext())
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setText(
            if (overlayGranted) R.string.development_settings else R.string.overlay_permission
        )
    }

    private fun updateOverlayWindow(visible: Boolean = true) {
        if (Build.VERSION.SDK_INT < VERSION_CODES.M || !Settings.canDrawOverlays(requireContext())) return
        val window = dialog?.window ?: return
        // Window type is fixed when a dialog is attached to WindowManager. A
        // fresh Dialog is created in onResume when permission changes.
        if (window.attributes.type != overlayWindowType()) return
        val attributes = window.attributes.apply {
            val maxWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density)
                .toInt().coerceAtMost(420)
            width = (maxWidth * resources.displayMetrics.density).toInt()
            height = WindowManager.LayoutParams.WRAP_CONTENT
            // Keep the compact popup away from the centered pairing-code card.
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (12 * resources.displayMetrics.density).toInt()
            dimAmount = 0f
        }
        window.attributes = attributes
        window.setDimAmount(0f)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        if (visible) dialog?.show() else dialog?.hide()
    }

    private fun shouldRecreateForOverlayPermission(): Boolean {
        if (Build.VERSION.SDK_INT < VERSION_CODES.M || !Settings.canDrawOverlays(requireContext())) return false
        return dialog?.window?.attributes?.type != overlayWindowType()
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)

        val context = requireContext()
        val inMultiScreenOrDisplay = (requireActivity().isInMultiWindowMode
                || (requireActivity().window?.decorView?.display?.displayId ?: -1) > 0)

        binding.text1.isVisible = inMultiScreenOrDisplay
        binding.text2.isVisible = !inMultiScreenOrDisplay

        if (inMultiScreenOrDisplay) {
            dialog?.setTitle(R.string.dialog_adb_pairing_discovery)
        } else {
            dialog?.setTitle(R.string.dialog_adb_pairing_title)
        }
        val overlayMode = Build.VERSION.SDK_INT >= VERSION_CODES.M
                && Settings.canDrawOverlays(requireContext())
        if (overlayMode) {
            binding.text1.isVisible = false
            binding.text2.isVisible = false
        }

        viewModel.result.observe(this) {
            if (it == null) {
                dismissAllowingStateLoss()
            } else {
                when (it) {
                    is ConnectException -> {
                        binding.port.error = context.getString(R.string.cannot_connect_port)
                        updateOverlayWindow()
                    }
                    is AdbInvalidPairingCodeException -> {
                        binding.pairingCode.error = context.getString(R.string.paring_code_is_wrong)
                        updateOverlayWindow()
                    }
                    is AdbKeyException -> {
                        Toast.makeText(context, context.getString(R.string.adb_error_key_store), Toast.LENGTH_LONG)
                            .apply { setGravity(Gravity.CENTER, 0, 0) }.show()
                        updateOverlayWindow()
                    }
                }
            }
        }
    }

    fun show(fragmentManager: FragmentManager) {
        if (fragmentManager.isStateSaved) return
        show(fragmentManager, javaClass.simpleName)
    }

    override fun getDialog(): AlertDialog? {
        return super.getDialog() as AlertDialog?
    }
}

@SuppressLint("NewApi")
private class ViewModel(context: Context) : androidx.lifecycle.ViewModel() {

    private val _result = MutableLiveData<Throwable?>()
    val result = _result as LiveData<Throwable?>

    private val _port = MutableLiveData<Int>()
    val port = _port as LiveData<Int>

    private val adbMdns: AdbMdns = AdbMdns(context, AdbMdns.TLS_PAIRING) {
        _port.postValue(it)
    }

    init {
        adbMdns.start()
    }

    fun run(port: Int, password: String) {
        GlobalScope.launch(Dispatchers.IO) {
            val host = "127.0.0.1"

            val key = try {
                AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
            } catch (e: Throwable) {
                e.printStackTrace()
                _result.postValue(AdbKeyException(e))
                return@launch
            }

            AdbPairingClient(host, port, password, key).runCatching {
                start()
            }.onFailure {
                _result.postValue(it)
                it.printStackTrace()
            }.onSuccess {
                if (it) {
                    _result.postValue(null)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        adbMdns.stop()
    }
}
