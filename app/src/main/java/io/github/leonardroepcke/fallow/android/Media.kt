package io.github.leonardroepcke.fallow.android

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaSessionManager

class Media(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    fun pause(packageName: String) {
        if (!audio.isMusicActive) return
        val controllers = controllers() ?: return interruptPlayback()
        controllers.filter { it.packageName == packageName }.forEach { it.transportControls.pause() }
    }

    private fun controllers() = runCatching {
        context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(context, NoticeListener::class.java))
    }.getOrNull()

    private fun interruptPlayback() {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes).build()
        audio.requestAudioFocus(request)
        audio.abandonAudioFocusRequest(request)
    }
}
