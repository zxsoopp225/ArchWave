
package com.archwave.app

import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.content.Context

fun checkAudioCaptureSupport(context: Context): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "AudioPlaybackCapture API поддерживается"
    } else {
        "Android не поддерживает AudioPlaybackCapture"
    }
}
