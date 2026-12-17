
package com.archwave.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.math.sin

@RequiresApi(Build.VERSION_CODES.Q)
class AudioCaptureManager(
    private val projection: MediaProjection,
    private val onLevelChanged: (
        bass: Float,
        mid: Float,
        treble: Float
    ) -> Unit
) {
    @Volatile
    private var recorder: AudioRecord? = null

    @Volatile
    private var stopped = false

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val FFT_SIZE = 2048
    }

    suspend fun start() = withContext(Dispatchers.IO) {
        stopped = false

        val channelMask = AudioFormat.CHANNEL_IN_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            channelMask,
            encoding
        )

        require(minBuffer > 0) {
            "Unsupported audio format: $minBuffer"
        }

        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(channelMask)
            .build()

        val audioRecord = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(
                maxOf(minBuffer * 2, FFT_SIZE * 4)
            )
            .setAudioPlaybackCaptureConfig(config)
            .build()

        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) {
            "AudioRecord initialization failed"
        }

        recorder = audioRecord

        val buffer = ShortArray(FFT_SIZE * 2)
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)

        try {
            audioRecord.startRecording()

            while (coroutineContext.isActive && !stopped) {
                val count = audioRecord.read(
                    buffer,
                    0,
                    buffer.size
                )

                if (count > 0) {
                    val frames = count / 2
                    if (frames < FFT_SIZE) continue

                    for (i in 0 until FFT_SIZE) {
                        val left = buffer[i * 2].toDouble() / 32768.0
                        val right = buffer[i * 2 + 1].toDouble() / 32768.0
                        val sample = (left + right) * 0.5

                        val window = 0.5 * (
                                1.0 - cos(
                                    2.0 * PI * i / (FFT_SIZE - 1)
                                )
                                )

                        real[i] = sample * window
                        imag[i] = 0.0
                    }

                    fft(real, imag)

                    val bass = bandEnergy(
                        real, imag, 20.0, 250.0
                    )

                    val mid = bandEnergy(
                        real, imag, 250.0, 2000.0
                    )

                    val treble = bandEnergy(
                        real, imag, 2000.0, 10000.0
                    )

                    onLevelChanged(
                        normalize(bass),
                        normalize(mid),
                        normalize(treble)
                    )
                } else if (count < 0) {
                    throw IllegalStateException(
                        "AudioRecord read error: $count"
                    )
                }
            }
        } finally {
            recorder = null

            try {
                if (audioRecord.recordingState ==
                    AudioRecord.RECORDSTATE_RECORDING
                ) {
                    audioRecord.stop()
                }
            } catch (_: IllegalStateException) {
            }

            audioRecord.release()
        }
    }

    private fun fft(
        real: DoubleArray,
        imag: DoubleArray
    ) {
        val n = real.size
        var j = 0

        for (i in 1 until n) {
            var bit = n shr 1

            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }

            j = j xor bit

            if (i < j) {
                val tempReal = real[i]
                real[i] = real[j]
                real[j] = tempReal

                val tempImag = imag[i]
                imag[i] = imag[j]
                imag[j] = tempImag
            }
        }

        var length = 2

        while (length <= n) {
            val angle = -2.0 * PI / length
            val wLenReal = cos(angle)
            val wLenImag = sin(angle)

            var i = 0

            while (i < n) {
                var wReal = 1.0
                var wImag = 0.0

                for (k in 0 until length / 2) {
                    val even = i + k
                    val odd = even + length / 2

                    val oddReal =
                        real[odd] * wReal - imag[odd] * wImag

                    val oddImag =
                        real[odd] * wImag + imag[odd] * wReal

                    real[odd] = real[even] - oddReal
                    imag[odd] = imag[even] - oddImag

                    real[even] += oddReal
                    imag[even] += oddImag

                    val nextWReal =
                        wReal * wLenReal - wImag * wLenImag

                    wImag =
                        wReal * wLenImag + wImag * wLenReal

                    wReal = nextWReal
                }

                i += length
            }

            length = length shl 1
        }
    }

    private fun bandEnergy(
        real: DoubleArray,
        imag: DoubleArray,
        minFrequency: Double,
        maxFrequency: Double
    ): Double {
        val binWidth = SAMPLE_RATE.toDouble() / FFT_SIZE

        val firstBin = maxOf(
            1,
            (minFrequency / binWidth).toInt()
        )

        val lastBin = minOf(
            FFT_SIZE / 2,
            (maxFrequency / binWidth).toInt()
        )

        var sum = 0.0
        var count = 0

        for (i in firstBin..lastBin) {
            val magnitude = sqrt(
                real[i] * real[i] + imag[i] * imag[i]
            )

            sum += magnitude
            count++
        }

        return if (count > 0) sum / count else 0.0
    }

    private fun normalize(value: Double): Float {
        val scaled = value * 35.0

        return (scaled / (1.0 + scaled))
            .toFloat()
            .coerceIn(0f, 1f)
    }

    fun stop() {
        stopped = true

        recorder?.let {
            try {
                if (it.recordingState ==
                    AudioRecord.RECORDSTATE_RECORDING
                ) {
                    it.stop()
                }
            } catch (_: IllegalStateException) {
            }
        }
    }
}
