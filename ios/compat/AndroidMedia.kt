@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.media

import com.leo.arperso.PcmOutput

class AudioAttributes private constructor() {
    class Builder {
        fun setUsage(usage: Int) = this
        fun setContentType(type: Int) = this
        fun build() = AudioAttributes()
    }
    companion object {
        const val USAGE_GAME = 14
        const val CONTENT_TYPE_SONIFICATION = 4
    }
}

class AudioFormat private constructor(internal val rate: Int) {
    class Builder {
        private var rate = 44_100
        fun setSampleRate(hz: Int) = apply { rate = hz }
        fun setEncoding(encoding: Int) = this
        fun setChannelMask(mask: Int) = this
        fun build() = AudioFormat(rate)
    }
    companion object {
        const val CHANNEL_OUT_MONO = 4
        const val ENCODING_PCM_16BIT = 2
    }
}

/** Sortie son en flux, mono 16 bits. [write] attend qu'il y ait de la place, comme sur Android. */
class AudioTrack private constructor(rate: Int) {
    private val output = PcmOutput(rate)
    fun play() = output.start()
    /** Négatif si la sortie a disparu (appel, casque débranché) : l'appelant en recrée une. */
    fun write(data: ShortArray, offset: Int, size: Int): Int = if (output.write(data, offset, size)) size else -6
    fun stop() = output.stop()
    fun release() = output.stop()

    class Builder {
        private var rate = 44_100
        fun setAudioAttributes(a: AudioAttributes) = this
        fun setAudioFormat(f: AudioFormat) = apply { rate = f.rate }
        fun setBufferSizeInBytes(bytes: Int) = this
        fun setTransferMode(mode: Int) = this
        fun build() = AudioTrack(rate)
    }
    companion object {
        const val MODE_STREAM = 1
        fun getMinBufferSize(rate: Int, channels: Int, encoding: Int) = rate / 50 * 2
    }
}
