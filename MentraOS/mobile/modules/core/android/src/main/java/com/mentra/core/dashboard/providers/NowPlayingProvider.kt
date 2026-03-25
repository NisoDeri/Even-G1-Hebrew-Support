package com.mentra.core.dashboard.providers

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import com.mentra.core.Bridge
import com.mentra.core.services.NotificationListenerServiceImpl

/**
 * Reads currently playing media info from active MediaSessions.
 * Uses the notification listener permission (already granted) to access sessions.
 */
class NowPlayingProvider(private val context: Context) {

    fun getNowPlaying(): String? {
        return try {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return null

            val component = ComponentName(context, NotificationListenerServiceImpl::class.java)
            val controllers: List<MediaController> = try {
                manager.getActiveSessions(component)
            } catch (e: SecurityException) {
                Bridge.log("NowPlayingProvider: No notification listener permission")
                return null
            }

            for (controller in controllers) {
                val metadata = controller.metadata ?: continue
                val playbackState = controller.playbackState
                val isPlaying = playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING

                if (!isPlaying) continue

                val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)

                if (title != null) {
                    return if (artist != null) "$title - $artist" else title
                }
            }
            null
        } catch (e: Exception) {
            Bridge.log("NowPlayingProvider: Error: ${e.message}")
            null
        }
    }
}
