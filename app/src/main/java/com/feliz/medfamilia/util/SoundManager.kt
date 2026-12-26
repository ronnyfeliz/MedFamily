package com.feliz.medfamilia.util

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.feliz.medfamilia.R

object SoundManager {

    private const val TAG = "SoundManager"

    fun playClick(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.INTERACTION)) return
        playRaw(context, R.raw.click_sound)
    }

    fun playStockAgotado(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.NOTIFICATIONS)) return
        playRaw(context, R.raw.agotado_stock)
    }

    fun playStockRepuesto(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.CONFIRMATION)) return
        playRaw(context, R.raw.repuesto_stock)
    }

    fun playUndo(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.INTERACTION)) return
        playRaw(context, R.raw.sound_undo)
    }

    fun playTaken(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.CONFIRMATION)) return
        playRaw(context, R.raw.sound_tomado)
    }

    fun playNotTaken(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.REMINDERS)) return
        playRaw(context, R.raw.sound_no_tomado)
    }

    fun playAlarm(context: Context) {
        if (!SettingsManager.canPlaySound(SettingsManager.SoundCategory.ALARMS)) return
        playRaw(context, R.raw.notification_med)
    }

    fun playChatMessage(context: Context) {
        if (!ChatMessageNotifier.isRingerAndDndAllowingSound(context)) return
        playRaw(context, R.raw.chat_message_notification)
    }

    private fun playRaw(context: Context, rawRes: Int) {
        var player: MediaPlayer? = null
        try {
            player = MediaPlayer.create(context, rawRes)
            if (player == null) {
                Log.w(TAG, "MediaPlayer.create returned null for rawRes=$rawRes")
                return
            }
            player.setOnCompletionListener { mp ->
                try { mp.stop() } catch (_: Exception) {}
                try { mp.release() } catch (_: Exception) {}
            }
            player.setOnErrorListener { mp, _, _ ->
                try { mp.release() } catch (_: Exception) {}
                true
            }
            player.start()
        } catch (e: Exception) {
            Log.e(TAG, "playRaw failed for rawRes=$rawRes", e)
            try { player?.release() } catch (_: Exception) {}
        }
    }
}
