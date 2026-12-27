package com.aicaros.app.media

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MediaMetadataService : NotificationListenerService() {

    private val mediaPackages = setOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.google.android.youtube",
        "com.sec.android.app.music",
        "com.gaana",
        "com.jio.media.jiobeats",
        "com.amazon.mp3"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val extras = sbn.notification?.extras ?: return
        val isMediaStyle = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
            sbn.packageName in mediaPackages
        if (!isMediaStyle) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        if (!title.isNullOrBlank()) {
            MediaStateHolder.trackTitle = title
            MediaStateHolder.trackArtist = artist
            MediaStateHolder.sourceApp = sbn.packageName
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == MediaStateHolder.sourceApp) {
            MediaStateHolder.trackTitle = null
            MediaStateHolder.trackArtist = null
            MediaStateHolder.sourceApp = null
        }
    }
}
