package com.example.dynamicisland

import android.app.PendingIntent
import android.graphics.drawable.Drawable
import android.media.session.MediaController
import android.os.Handler
import android.os.Looper

data class NotifItem(
    val key: String, val pkg: String, val app: String,
    val title: String, val text: String,
    val icon: Drawable?, val time: Long, val intent: PendingIntent?
)

data class CallInfo(
    val key: String, val name: String, val status: String, val ringing: Boolean,
    val answer: PendingIntent?, val decline: PendingIntent?
)

data class MusicInfo(
    val title: String, val artist: String, val playing: Boolean,
    val controller: MediaController?
)

interface IslandUi {
    fun onNotification(n: NotifItem)
    fun onCall(c: CallInfo?)
    fun onMusic(m: MusicInfo?)
}

/** Penghubung antara IslandListener (sumber data) dan IslandService (tampilan). */
object IslandBus {
    private val main = Handler(Looper.getMainLooper())
    val history = ArrayList<NotifItem>()
    var ui: IslandUi? = null
    var call: CallInfo? = null
    var music: MusicInfo? = null

    fun notify(n: NotifItem, announce: Boolean) = main.post {
        val last = history.firstOrNull { it.key == n.key }
        if (last != null && last.text == n.text && last.title == n.title) return@post
        history.add(0, n)
        while (history.size > 100) history.removeAt(history.size - 1)
        if (announce) ui?.onNotification(n)
    }

    fun setCall(c: CallInfo?) = main.post { call = c; ui?.onCall(c) }
    fun setMusic(m: MusicInfo?) = main.post { music = m; ui?.onMusic(m) }
}
