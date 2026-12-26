package com.feliz.medfamilia.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.util.ChatMessageNotifier
import com.feliz.medfamilia.util.FamilyMedicationNotifier
import com.feliz.medfamilia.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MedicationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository = FirebaseRepository()

    companion object {
        private const val TAG = "MedForegroundService"
        const val FOREGROUND_CHANNEL_ID = "med_familia_foreground"
        const val FOREGROUND_NOTIFICATION_ID = 1001
        const val PATIENT_ID = "paciente_principal"

        fun start(context: Context) {
            val intent = Intent(context, MedicationForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MedicationForegroundService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createForegroundChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notification = buildForegroundNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter foreground mode", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scheduleAlarms()
        ChatMessageNotifier.startMonitor(applicationContext)
        FamilyMedicationNotifier.startMonitor(applicationContext)
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout reached for type=$fgsType; stopping safely")
        stopSelf(startId)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleAlarms() {
        serviceScope.launch {
            try {
                repository.syncDeviceReminders(applicationContext)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync device reminders", e)
            }
        }
    }

    private fun createForegroundChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val lctx = com.feliz.medfamilia.util.AppLocaleManager.localizedContext(this)
            val channel = NotificationChannel(
                FOREGROUND_CHANNEL_ID,
                lctx.getString(R.string.svc_fg_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = lctx.getString(R.string.svc_fg_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val tapIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lctx = com.feliz.medfamilia.util.AppLocaleManager.localizedContext(this)
        return NotificationCompat.Builder(this, FOREGROUND_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(lctx.getString(R.string.svc_fg_title))
            .setContentText(lctx.getString(R.string.svc_fg_body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}