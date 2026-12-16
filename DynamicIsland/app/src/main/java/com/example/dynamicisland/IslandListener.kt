package com.example.dynamicisland

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.app.PendingIntent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Sistem penangkap SEMUA notifikasi masuk + panggilan + musik. */
class IslandListener : NotificationListenerService() {

    private var msm: MediaSessionManager? = null
    private var controller: MediaController? = null
    private val component by lazy { ComponentName(this, IslandListener::class.java) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushMusic()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushMusic()
        override fun onSessionDestroyed() = pickController(safeSessions())
    }
    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pickController(list) }

    override fun onListenerConnected() {
        if (Settings.canDrawOverlays(this)) {
            try { startForegroundService(Intent(this, IslandService::class.java)) } catch (e: Exception) {}
        }
        msm = getSystemService(MediaSessionManager::class.java)
        try { msm?.addOnActiveSessionsChangedListener(sessionsListener, component) } catch (e: SecurityException) {}
        pickController(safeSessions())
        try {
            activeNotifications?.sortedBy { it.postTime }?.forEach { handle(it, false) }
        } catch (e: Exception) {}
    }

    override fun onListenerDisconnected() {
        try { msm?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (e: Exception) {}
        controller?.unregisterCallback(callback)
        controller = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn, true)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (IslandBus.call?.key == sbn.key) IslandBus.setCall(null)
    }

    // ---------- Notifikasi & panggilan ----------
    private fun handle(sbn: StatusBarNotification, announce: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val extras = n.extras

        if (n.category == Notification.CATEGORY_CALL) { handleCall(sbn); return }
        // Musik ditangani lewat MediaSession
        if (n.category == Notification.CATEGORY_TRANSPORT ||
            extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val pm = packageManager
        val app = try { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }
        catch (e: Exception) { sbn.packageName }
        val icon = try { pm.getApplicationIcon(sbn.packageName) } catch (e: Exception) { null }

        IslandBus.notify(
            NotifItem(sbn.key + sbn.postTime, sbn.packageName, app, title, text, icon, sbn.postTime, n.contentIntent),
            announce
        )
    }

    private fun handleCall(sbn: StatusBarNotification) {
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        var answer: PendingIntent? = null
        var decline: PendingIntent? = null
        val answerWords = listOf("answer", "jawab", "terima", "accept")
        val declineWords = listOf("decline", "tolak", "reject", "hang", "akhiri", "end", "putus")
        n.actions?.forEach { a ->
            val t = a.title.toString().lowercase()
            when {
                answerWords.any { t.contains(it) } -> answer = a.actionIntent
                declineWords.any { t.contains(it) } -> decline = a.actionIntent
            }
        }
        val ringing = answer != null
        val status = text.ifBlank { if (ringing) "Panggilan masuk" else "Panggilan berlangsung" }
        IslandBus.setCall(CallInfo(sbn.key, title.ifBlank { "Panggilan" }, status, ringing, answer, decline))
    }

    // ---------- Musik ----------
    private fun safeSessions(): List<MediaController>? =
        try { msm?.getActiveSessions(component) } catch (e: SecurityException) { null }

    private fun pickController(list: List<MediaController>?) {
        val next = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list?.firstOrNull { it.metadata != null }
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            controller?.registerCallback(callback)
        }
        pushMusic()
    }

    private fun pushMusic() {
        val c = controller
        val md = c?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val state = c?.playbackState?.state
        if (c == null || title.isNullOrBlank() ||
            state == PlaybackState.STATE_STOPPED || state == PlaybackState.STATE_NONE) {
            IslandBus.setMusic(null); return
        }
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        IslandBus.setMusic(MusicInfo(title, artist, state == PlaybackState.STATE_PLAYING, c))
    }
}
