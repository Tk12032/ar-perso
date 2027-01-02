package com.leo.arperso

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_time

/** Joue des blocs de son à la suite, avec au plus [AHEAD] blocs d'avance. */
@OptIn(ExperimentalForeignApi::class)
internal class PcmOutput(rate: Int) {
    private val format = AVAudioFormat(standardFormatWithSampleRate = rate.toDouble(), channels = 1u)
    private val engine = AVAudioEngine()
    private val player = AVAudioPlayerNode()
    private val room = dispatch_semaphore_create(AHEAD)
    private var alive = false

    fun start() {
        val session = AVAudioSession.sharedInstance()
        // « Playback » : les sons sont des indices, ils passent même si l'iPhone est en silencieux.
        session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionMixWithOthers, null)
        session.setActive(true, null)
        engine.attachNode(player)
        engine.connect(player, engine.mainMixerNode, format)
        alive = engine.startAndReturnError(null)
        if (alive) player.play()
    }

    fun write(data: ShortArray, offset: Int, size: Int): Boolean {
        if (!alive || !engine.running) return false
        // Une demi-seconde sans qu'un bloc soit joué : la sortie est morte.
        if (dispatch_semaphore_wait(room, dispatch_time(DISPATCH_TIME_NOW, 500_000_000)) != 0L) return false
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = size.toUInt())
        buffer.frameLength = size.toUInt()
        val out = buffer.floatChannelData?.get(0) ?: return false
        for (i in 0 until size) out[i] = data[offset + i] / 32768f
        player.scheduleBuffer(buffer) { dispatch_semaphore_signal(room) }
        return true
    }

    fun stop() {
        if (!alive) return
        alive = false
        player.stop() // rend aussi les blocs en attente
        engine.stop()
    }

    private companion object { const val AHEAD = 4L }
}
