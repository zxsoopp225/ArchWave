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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

@RequiresApi(Build.VERSION_CODES.Q)
class AudioCaptureManager(
    private val projection: MediaProjection,
    private val onSpectrumChanged: (FloatArray) -> Unit
) {
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var stopped = false

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val FFT_SIZE = 2048
        private const val BAND_COUNT = 48
        private const val MIN_FREQ = 25.0
        private const val MAX_FREQ = 16000.0
    }

    suspend fun start() = withContext(Dispatchers.IO) {
        stopped = false

        val channelMask = AudioFormat.CHANNEL_IN_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, channelMask, encoding
        )
        require(minBuffer > 0) { "Unsupported audio format: $minBuffer" }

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
            .setBufferSizeInBytes(maxOf(minBuffer * 2, FFT_SIZE * 4))
            .setAudioPlaybackCaptureConfig(config)
            .build()

        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) {
            "AudioRecord initialization failed"
        }

        recorder = audioRecord

        val pcm = ShortArray(FFT_SIZE * 2)
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val window = DoubleArray(FFT_SIZE) { i ->
            0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
        }

        try {
            audioRecord.startRecording()

            while (coroutineContext.isActive && !stopped) {
                var received = 0

                while (received < pcm.size && !stopped &&
                    coroutineContext.isActive
                ) {
                    val count = audioRecord.read(
                        pcm, received, pcm.size - received,
                        AudioRecord.READ_BLOCKING
                    )

                    if (count < 0) {
                        throw IllegalStateException("AudioRecord read error: $count")
                    }
                    if (count == 0) break
                    received += count
                }

                if (received < pcm.size || stopped) continue

                for (i in 0 until FFT_SIZE) {
                    val left = pcm[i * 2].toDouble() / 32768.0
                    val right = pcm[i * 2 + 1].toDouble() / 32768.0
                    real[i] = (left + right) * 0.5 * window[i]
                    imag[i] = 0.0
                }

                fft(real, imag)
                onSpectrumChanged(buildSpectrum(real, imag))
            }
        } finally {
            recorder = null
            try {
                if (audioRecord.recordingState ==
                    AudioRecord.RECORDSTATE_RECORDING
                ) audioRecord.stop()
            } catch (_: IllegalStateException) {
            }
            audioRecord.release()
        }
    }

    private fun buildSpectrum(
        real: DoubleArray,
        imag: DoubleArray
    ): FloatArray {
        val result = FloatArray(BAND_COUNT)
        val binWidth = SAMPLE_RATE.toDouble() / FFT_SIZE
        val ratio = (MAX_FREQ / MIN_FREQ).pow(1.0 / BAND_COUNT)

        for (band in 0 until BAND_COUNT) {
            val low = MIN_FREQ * ratio.pow(band)
            val high = MIN_FREQ * ratio.pow(band + 1)

            val first = maxOf(1, floor(low / binWidth).toInt())
            val last = minOf(
                FFT_SIZE / 2,
                maxOf(first, ceil(high / binWidth).toInt())
            )

            var sum = 0.0
            var count = 0

            for (bin in first..last) {
                val magnitude = sqrt(
                    real[bin] * real[bin] + imag[bin] * imag[bin]
                )
                sum += magnitude * magnitude
                count++
            }

            val rms = if (count > 0) sqrt(sum / count) else 0.0
            val amplitude = (rms / (FFT_SIZE * 0.25)).coerceIn(0.0, 1.0)

            result[band] = amplitude.pow(0.72).toFloat()
        }

        return result
    }

    private fun fft(real: DoubleArray, imag: DoubleArray) {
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
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr

                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val wrLen = cos(angle)
            val wiLen = kotlin.math.sin(angle)
            var start = 0

            while (start < n) {
                var wr = 1.0
                var wi = 0.0

                for (k in 0 until length / 2) {
                    val even = start + k
                    val odd = even + length / 2

                    val oddR = real[odd] * wr - imag[odd] * wi
                    val oddI = real[odd] * wi + imag[odd] * wr

                    real[odd] = real[even] - oddR
                    imag[odd] = imag[even] - oddI
                    real[even] += oddR
                    imag[even] += oddI

                    val nextWr = wr * wrLen - wi * wiLen
                    wi = wr * wiLen + wi * wrLen
                    wr = nextWr
                }
                start += length
            }
            length = length shl 1
        }
    }

    fun stop() {
        stopped = true
        recorder?.let {
            try {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
            } catch (_: IllegalStateException) {
            }
        }
    }
}
