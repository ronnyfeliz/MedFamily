package com.feliz.medfamilia

import android.app.Application
import android.os.Looper
import android.os.StrictMode
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatScheduleCoordinator
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.ReportScheduleCoordinator
import com.feliz.medfamilia.util.SettingsManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MedFamiliaApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader = ChatMediaService.getImageLoader(this)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        SettingsManager.init(this)
        com.feliz.medfamilia.util.AppLocaleManager.syncDefaultLocale(this)
        NotificationHelper.createNotificationChannel(this)
        if (com.feliz.medfamilia.util.ReportScheduleStore.hasAnyEnabledCachedSchedules(this)) {
            ReportScheduleCoordinator.enqueuePeriodicCheck(this)
        } else {
            ReportScheduleCoordinator.cancelPeriodicCheck(this)
        }
        ChatScheduleCoordinator.enqueuePeriodicCheck(this)
        warmUpFirebase()
        installStrictMode()
        installAnrHandler()
        Log.d(TAG, "Application onCreate complete")
    }

    private fun warmUpFirebase() {
        try {
            FirebaseApp.initializeApp(this)
            appScope.launch {
                try {
                    FirebaseAuth.getInstance()
                    FirebaseFirestore.getInstance()
                    Log.d(TAG, "Firebase warmed up on IO thread")
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase warmup failed", e)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase init failed", e)
        }
    }

    private fun installStrictMode() {
        val isDebug = try {
            (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        } catch (_: Exception) {
            false
        }
        if (!isDebug) return
        try {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .detectCustomSlowCalls()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
            Log.d(TAG, "StrictMode enabled (debug only)")
        } catch (e: Exception) {
            Log.w(TAG, "StrictMode setup failed", e)
        }
    }

    private fun installAnrHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
            try {
                val crashlyticsClass = Class.forName("com.google.firebase.crashlytics.FirebaseCrashlytics")
                val getInstance = crashlyticsClass.getMethod("getInstance")
                val crashlytics = getInstance.invoke(null)
                val setCustomKey = crashlyticsClass.getMethod("setCustomKey", String::class.java, String::class.java)
                setCustomKey.invoke(crashlytics, "thread_name", thread.name)
                setCustomKey.invoke(crashlytics, "is_main_thread", (thread === Looper.getMainLooper().thread).toString())
                val recordException = crashlyticsClass.getMethod("recordException", Throwable::class.java)
                recordException.invoke(crashlytics, throwable)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "MedFamiliaApp"
    }
}
