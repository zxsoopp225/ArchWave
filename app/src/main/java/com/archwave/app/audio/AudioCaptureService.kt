
package com.archwave.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.archwave.app.AudioLevelState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AudioCaptureService : Service() {

    companion object {
        const val CHANNEL_ID = "archwave_audio"
        const val NOTIFICATION_ID = 1001

        const val ACTION_STOP =
            "com.archwave.app.STOP_CAPTURE"
    }

    private var projection: MediaProjection? = null
    private var captureJob: Job? = null

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            captureJob?.cancel()

            val currentProjection = projection
            projection = null

            currentProjection?.stop()

            AudioLevelState.reset()

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()

            return START_NOT_STICKY
        }

        val resultCode =
            intent?.getIntExtra("resultCode", 0) ?: 0

        val resultData: Intent? =
            if (Build.VERSION.SDK_INT >= 33) {
                intent?.getParcelableExtra(
                    "resultData",
                    Intent::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra("resultData")
            }

        if (
            resultData == null ||
            resultCode == 0 ||
            Build.VERSION.SDK_INT < 29
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (projection != null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(
            NOTIFICATION_ID,
            createNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        try {
            val manager = getSystemService(
                MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            val mediaProjection = manager.getMediaProjection(
                resultCode,
                resultData
            ) ?: throw IllegalStateException(
                "MediaProjection is null"
            )

            projection = mediaProjection

            mediaProjection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        captureJob?.cancel()
                        projection = null
                        AudioLevelState.reset()
                        stopSelf()
                    }
                },
                Handler(Looper.getMainLooper())
            )

            captureJob = serviceScope.launch {
                try {
                    AudioCaptureManager(mediaProjection) {
                            bass, mid, treble ->

                        AudioLevelState.update(
                            bass,
                            mid,
                            treble
                        )
                    }.start()

                } catch (e: Exception) {
                    if (e !is CancellationException) {
                        android.util.Log.e(
                            "ArchWave",
                            "Audio capture error",
                            e
                        )
                    }
                }
            }

        } catch (e: Exception) {
            android.util.Log.e(
                "ArchWave",
                "Capture failed",
                e
            )

            projection?.stop()
            projection = null
            AudioLevelState.reset()
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ArchWave Audio",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("ArchWave")
                .setContentText("Audio visualizer is active")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("ArchWave")
                .setContentText("Audio visualizer is active")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
        }
    }

    override fun onDestroy() {
        captureJob?.cancel()

        projection?.stop()
        projection = null

        AudioLevelState.reset()

        serviceScope.cancel()

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
