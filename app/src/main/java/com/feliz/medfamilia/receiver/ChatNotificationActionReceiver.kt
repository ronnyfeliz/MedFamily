package com.feliz.medfamilia.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.repository.ChatRepository
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.util.ChatMessageNotifier
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Atiende las acciones directas de las notificaciones del chat familiar:
 * - Responder (RemoteInput) sin abrir la app
 * - Marcar como leído (actualiza Firestore y cierra la notificación)
 * - Silenciar chat (actualiza mutedIndefinite en user_prefs y cierra la notificación)
 */
class ChatNotificationActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ChatNotifActionRcv"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val familyId = intent.getStringExtra(ChatMessageNotifier.EXTRA_FAMILY_ID).orEmpty()
        val familyName = intent.getStringExtra(ChatMessageNotifier.EXTRA_FAMILY_NAME).orEmpty()
        if (familyId.isBlank()) return

        val pendingResult = goAsync()
        val appCtx = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val lctx = AppLocaleManager.localizedContext(appCtx)
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid.isNullOrBlank()) {
                    showToast(appCtx, lctx.getString(R.string.rcv_sign_in_required))
                    return@launch
                }
                val mainRepo = FirebaseRepository()
                val chatRepo = ChatRepository(mainRepo)

                when (action) {
                    ChatMessageNotifier.ACTION_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(ChatMessageNotifier.KEY_REPLY_TEXT)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (replyText.isBlank()) return@launch

                        val family = mainRepo.getFamily(familyId)
                            ?: throw IllegalStateException(lctx.getString(R.string.rcv_family_unavailable))
                        val membersWithProfiles = chatRepo.getMembersWithProfiles(familyId)
                        val member = membersWithProfiles.first.firstOrNull { it.uid == uid }
                        val cfg = chatRepo.getChatConfig(family)

                        val sendRes = chatRepo.sendMessage(
                            family = family,
                            member = member,
                            config = cfg,
                            type = ChatMessageType.TEXT,
                            text = replyText,
                            membersWithProfiles = membersWithProfiles
                        )
                        sendRes.onSuccess { sent ->
                            chatRepo.markConversationRead(familyId, uid, System.currentTimeMillis())
                            ChatMessageNotifier.appendSelfReplyAndRefresh(
                                context = appCtx,
                                familyId = familyId,
                                familyName = familyName.ifBlank { family.name },
                                messageId = sent.messageId,
                                replyText = replyText,
                                currentUid = uid
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Inline reply failed: ${err.message}")
                            showToast(appCtx, err.message ?: lctx.getString(R.string.rcv_reply_err))
                        }
                    }

                    ChatMessageNotifier.ACTION_MARK_READ -> {
                        chatRepo.markConversationRead(familyId, uid, System.currentTimeMillis())
                        ChatMessageNotifier.clearChatNotification(appCtx, familyId)
                    }

                    ChatMessageNotifier.ACTION_MUTE -> {
                        FirebaseFirestore.getInstance()
                            .collection("family_chats")
                            .document(familyId)
                            .collection("user_prefs")
                            .document(uid)
                            .set(
                                mapOf(
                                    "uid" to uid,
                                    "familyId" to familyId,
                                    "mutedIndefinite" to true
                                ),
                                SetOptions.merge()
                            )
                            .await()
                        ChatMessageNotifier.clearChatNotification(appCtx, familyId)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Action $action failed for family=$familyId", e)
                showToast(appCtx, e.message ?: AppLocaleManager.localizedContext(appCtx).getString(R.string.rcv_action_err))
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
