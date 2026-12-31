package com.cloudtodo.util

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.cloudtodo.R

/**
 * Lightweight zero-latency SoundPool helper for the task completion chime (G5 -> D6 bell ding).
 * Uses USAGE_ASSISTANCE_SONIFICATION so it respects the device's system sound / silent settings.
 */
object SoundEffects {
    @Volatile
    private var pool: SoundPool? = null

    @Volatile
    private var completeSoundId: Int = 0

    @Volatile
    private var isLoaded: Boolean = false

    @Volatile
    private var pendingPlay: Boolean = false

    @Synchronized
    private fun ensurePool(context: Context) {
        if (pool != null) return
        val appCtx = context.applicationContext
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(attrs)
            .build()
        sp.setOnLoadCompleteListener { loadedPool, sampleId, status ->
            if (status == 0 && sampleId == completeSoundId) {
                isLoaded = true
                if (pendingPlay) {
                    pendingPlay = false
                    loadedPool.play(sampleId, 0.85f, 0.85f, 1, 0, 1.0f)
                }
            }
        }
        completeSoundId = sp.load(appCtx, R.raw.task_complete, 1)
        pool = sp
    }

    fun preload(context: Context) {
        runCatching { ensurePool(context) }
    }

    fun playComplete(context: Context) {
        runCatching {
            ensurePool(context)
            val sp = pool ?: return
            if (isLoaded && completeSoundId != 0) {
                sp.play(completeSoundId, 0.85f, 0.85f, 1, 0, 1.0f)
            } else {
                pendingPlay = true
            }
        }
    }
}
