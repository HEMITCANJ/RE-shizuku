package moe.shizuku.manager

import android.os.Bundle
import androidx.core.os.bundleOf
import moe.shizuku.api.BinderContainer
import moe.shizuku.manager.utils.Logger.LOGGER
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants.USER_SERVICE_ARG_TOKEN
import rikka.shizuku.ShizukuProvider
import rikka.shizuku.server.ktx.workerHandler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class ShizukuManagerProvider : ShizukuProvider() {

    companion object {
        private const val EXTRA_BINDER = "io.gitee.reshizuku.intent.extra.BINDER"
        private const val EXTRA_BINDER_SHIZUKU = "moe.shizuku.privileged.api.intent.extra.BINDER"
        private const val METHOD_SEND_BINDER = "sendBinder"
        private const val METHOD_SEND_USER_SERVICE = "sendUserService"
    }

    override fun onCreate(): Boolean {
        disableAutomaticSuiInitialization()
        return super.onCreate()
    }

    private fun Bundle.getShizukuBinder(): android.os.IBinder? {
        classLoader = BinderContainer::class.java.classLoader
        return (getParcelable<BinderContainer>(EXTRA_BINDER_SHIZUKU)
            ?: getParcelable<BinderContainer>(EXTRA_BINDER))?.binder
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (extras == null) return null

        if (method == METHOD_SEND_BINDER) {
            return try {
                val binder = extras.getShizukuBinder() ?: return null
                val packageName = context?.packageName ?: return null
                Shizuku.onBinderReceived(binder, packageName)
                LOGGER.i("received Shizuku Binder from server")
                Bundle()
            } catch (e: Throwable) {
                LOGGER.e(e, "receive Shizuku Binder")
                null
            }
        }

        return if (method == METHOD_SEND_USER_SERVICE) {
            try {
                val token = extras.getString(USER_SERVICE_ARG_TOKEN) ?: return null
                val binder = extras.getShizukuBinder() ?: return null

                val countDownLatch = CountDownLatch(1)
                var reply: Bundle? = Bundle()

                val listener = object : Shizuku.OnBinderReceivedListener {

                    override fun onBinderReceived() {
                        try {
                            Shizuku.attachUserService(binder, bundleOf(
                                USER_SERVICE_ARG_TOKEN to token
                            ))
                            reply!!.putParcelable(EXTRA_BINDER_SHIZUKU, BinderContainer(Shizuku.getBinder()))
                        } catch (e: Throwable) {
                            LOGGER.e(e, "attachUserService $token")
                            reply = null
                        }

                        Shizuku.removeBinderReceivedListener(this)

                        countDownLatch.countDown()
                    }
                }

                Shizuku.addBinderReceivedListenerSticky(listener, workerHandler)

                return try {
                    countDownLatch.await(5, TimeUnit.SECONDS)
                    reply
                } catch (e: TimeoutException) {
                    LOGGER.e(e, "Binder not received in 5s")
                    null
                }
            } catch (e: Throwable) {
                LOGGER.e(e, "sendUserService")
                null
            }
        } else {
            super.call(method, arg, extras)
        }
    }
}
