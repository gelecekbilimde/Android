package org.gelecekbilimde.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

/** [PlaybackService]'e bağlanan Media3 kontrolcüsü. */
object PlayerConnection {

    fun connect(context: Context, onConnected: (MediaController) -> Unit): () -> Unit {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            if (!future.isCancelled) runCatching { future.get() }.getOrNull()?.let(onConnected)
        }, ContextCompat.getMainExecutor(context))
        return { MediaController.releaseFuture(future) }
    }
}
