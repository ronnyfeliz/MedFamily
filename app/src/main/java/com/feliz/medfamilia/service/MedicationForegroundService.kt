package com.feliz.medfamilia.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MedicationForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO)
    private val repository = FirebaseRepository()

    companion object {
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
        startForeground(FOREGROUND_NOTIFICATION_ID, buildForegroundNotification())
        scheduleAlarms()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleAlarms() {
        serviceScope.launch {
            try {
                // 1. Obtener medicamentos de paciente principal (legado)
                val legacyMeds = repository.getMedications(PATIENT_ID, "")
                
                // 2. Obtener todos los tratamientos activos
                val activeTreatments = repository.getAllTreatments().filter { it.estado == "Activo" }
                val treatmentMeds = activeTreatments.flatMap { repository.getTreatmentMedications(it.treatmentId) }

                // 3. Agrupar IDs únicos para recuperar horarios en batch
                val allMedIds = (legacyMeds.map { it.medicationId } + treatmentMeds.map { it.medicationId }).distinct()
                val allSchedules = repository.getSchedulesForMedications(allMedIds)

                // 4. Reprogramar alarmas clásicas (legado)
                legacyMeds.forEach { med ->
                    allSchedules[med.medicationId]?.forEach { schedule ->
                        NotificationHelper.scheduleAllAlarms(
                            context = applicationContext,
                            medicationId = med.medicationId,
                            medicationName = med.nombre,
                            horaProgramada = schedule.horaProgramada,
                            ventanaFin = schedule.ventanaFin
                        )
                    }
                }

                // 5. Reprogramar alarmas de tratamientos activos
                treatmentMeds.forEach { med ->
                    allSchedules[med.medicationId]?.forEach { schedule ->
                        NotificationHelper.scheduleAllAlarms(
                            context = applicationContext,
                            medicationId = med.medicationId,
                            medicationName = med.nombre,
                            horaProgramada = schedule.horaProgramada,
                            ventanaFin = schedule.ventanaFin
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun createForegroundChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                FOREGROUND_CHANNEL_ID,
                "MedFamily Servicio",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Servicio activo de recordatorios"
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

        return NotificationCompat.Builder(this, FOREGROUND_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MedFamily activo")
            .setContentText("Recordatorios de medicación en curso")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}