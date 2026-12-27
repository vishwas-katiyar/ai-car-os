package com.aicaros.app.media

object MediaStateHolder {
    @Volatile
    var trackTitle: String? = null

    @Volatile
    var trackArtist: String? = null

    @Volatile
    var sourceApp: String? = null

    fun summary(isPlaying: Boolean): String {
        val title = trackTitle?.takeIf { it.isNotBlank() }
        val artist = trackArtist?.takeIf { it.isNotBlank() }
        return when {
            title != null && artist != null -> "$title — $artist"
            title != null -> title
            isPlaying -> "Playing"
            else -> "Paused"
        }
    }
}
