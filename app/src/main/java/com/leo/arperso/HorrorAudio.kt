package com.leo.arperso

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Sons du jeu, tous synthétisés (aucun fichier audio).
 *
 * Les fonctions ponctuelles et les variables peuvent être appelées de n'importe quel fil : elles ne font
 * que poser une demande, lue par le fil audio toutes les 20 ms.
 */
class HorrorAudio {
    private val mixer = HorrorMixer()

    /** Grésillement du caméscope. */
    var staticOn by mixer::staticOn
    /** Souffle de la radio. Il baisse tout seul pendant une réponse. */
    var radioOn by mixer::radioOn
    /** Outil brouillé : crachotements irréguliers. */
    var jamOn by mixer::jamOn
    var muted by mixer::muted

    /** Intervalle entre deux battements de cœur, en secondes (0 = pas de cœur). Se tait pendant [telegraph]. */
    var heartbeatInterval by mixer::heartbeatInterval
    var heartbeatVolume by mixer::heartbeatVolume

    /** Détecteur EMF : intervalle entre deux bips en secondes (0 = silencieux) et hauteur du bip. */
    var beepInterval by mixer::beepInterval
    var beepPitch by mixer::beepPitch

    /** Signal de 3 s avant le passage : souffle qui monte et cœur qui s'emballe. */
    fun telegraph(volume: Float = 1f) = mixer.telegraph.play(volume)
    fun telegraphStop() = mixer.telegraph.stop()

    /** Elle traverse le joueur : un grand souffle. Coupe le signal. */
    fun passThrough() {
        mixer.telegraph.stop()
        mixer.passThrough.play()
    }

    /** Vrai signe : cinq pas lourds et réguliers. */
    fun steps() = mixer.steps.play()
    /** Faux ami des pas : un seul craquement sec. */
    fun crack() = mixer.crack.play()
    /** Vrai signe : une voyelle traînante, à hauteur de voix humaine. */
    fun voiceWord() = mixer.voiceWord.play()
    /** Faux ami de la voix : souffles hachés, sans note ni voyelle. */
    fun voiceChopped() = mixer.voiceChopped.play()
    /** Vrai signe de la lumière : cri bref et aigu. */
    fun cry() = mixer.cry.play()
    /** Faux ami de la lumière : grognement sourd et long. */
    fun growl() = mixer.growl.play()
    fun glitch() = mixer.glitch.play()

    /** Coupe tout, sons continus et ponctuels, sans libérer la sortie son. Tout peut repartir ensuite. */
    fun hush() = mixer.hush()

    @Volatile private var running = true
    private val thread = Thread(::loop, "horror-audio").apply { priority = Thread.MAX_PRIORITY }

    fun start() = thread.start()

    fun release() {
        running = false
    }

    private fun loop() {
        val out = ShortArray(Synth.RATE / 50) // 20 ms
        while (running) {
            val track = newTrack(out.size)
            track.play()
            // write() rend une valeur négative si la sortie son a disparu : on en recrée une.
            while (running && track.write(mixer.render(out), 0, out.size) >= 0) Unit
            runCatching { track.stop() }
            track.release()
            if (running) Thread.sleep(200)
        }
    }

    private fun newTrack(chunk: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(Synth.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(Synth.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, chunk * 2 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }
}

/** Un son ponctuel prêt à jouer. [play] et [stop] : tout fil. [poll] et [next] : fil audio seulement. */
internal class Shot(private val data: FloatArray) {
    /** Dernière demande : impair = jouer, pair = arrêter ; change à chaque demande, aucune n'est perdue. */
    private val command = AtomicInteger(0)
    @Volatile private var volume = 1f

    private var seen = 0
    private var pos = -1
    private var gain = 1f
    private var fade = 1f
    private var fading = false

    val playing get() = pos >= 0

    fun play(volume: Float = 1f) {
        this.volume = volume.coerceIn(0f, 1f)
        command.updateAndGet { (it or 1) + 2 }
    }

    fun stop() {
        command.updateAndGet { if (it and 1 == 1) it + 1 else it }
    }

    fun poll() {
        val c = command.get()
        if (c == seen) return
        seen = c
        if (c and 1 == 1) {
            pos = 0
            gain = volume
            fade = 1f
            fading = false
        } else {
            fading = true
        }
    }

    fun next(): Float {
        val p = pos
        if (p < 0) return 0f
        if (fading) fade -= FADE_STEP
        pos = if (p + 1 < data.size && fade > 0f) p + 1 else -1
        return data[p] * gain * maxOf(0f, fade)
    }

    private companion object {
        const val FADE_STEP = 1f / (0.05f * Synth.RATE) // fondu de 50 ms, juste assez pour éviter un clic
    }
}

/** Mélange de tous les sons, sans Android (vérifiable par test). [render] n'alloue rien. */
internal class HorrorMixer {
    @Volatile var staticOn = false
    @Volatile var radioOn = false
    @Volatile var jamOn = false
    @Volatile var muted = false
    @Volatile var heartbeatInterval = 0f
    @Volatile var heartbeatVolume = 0f
    @Volatile var beepInterval = 0f
    @Volatile var beepPitch = 1800f

    val telegraph = Shot(Synth.telegraph())
    val passThrough = Shot(Synth.passThrough())
    val steps = Shot(Synth.steps())
    val crack = Shot(Synth.crack())
    val voiceWord = Shot(Synth.voiceWord())
    val voiceChopped = Shot(Synth.voiceChopped())
    val cry = Shot(Synth.cry())
    val growl = Shot(Synth.growl())
    val glitch = Shot(Synth.glitch())
    private val beat = Shot(Synth.heartbeat())
    private val shots = arrayOf(telegraph, passThrough, steps, crack, voiceWord, voiceChopped, cry, growl, glitch, beat)

    private var seed = 0x2545F491
    private var staticGain = 0f
    private var radioGain = 0f
    private var jamGain = 0f
    private var master = 1f
    private var filtered = 0f
    private val hiss = BandPass()
    private var clock = 0.0
    private var jamLeft = 0
    private var jamLevel = 0f
    private var jamTarget = 0f
    private var beatClock = 0f
    private var beepClock = 0f
    private var beepT = 10f
    private var beepPhase = 0.0

    fun hush() {
        staticOn = false
        radioOn = false
        jamOn = false
        heartbeatInterval = 0f
        beepInterval = 0f
        for (s in shots) s.stop()
    }

    private fun noise(): Float {
        var x = seed
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        seed = x
        return x / 2147483648f
    }

    fun render(out: ShortArray): ShortArray {
        for (k in shots.indices) shots[k].poll()
        // Lus une fois par bloc : une variable qui change en cours de bloc ne crée pas d'à-coup.
        val staticTo = if (staticOn) 1f else 0f
        // La réponse, vraie ou fausse, passe devant le souffle de la radio.
        val radioTo = if (!radioOn) 0f else if (voiceWord.playing || voiceChopped.playing) 0.3f else 1f
        val jamTo = if (jamOn) 1f else 0f
        val masterTo = if (muted) 0f else 1f
        val heart = if (telegraph.playing) 0f else heartbeatInterval
        val bip = beepInterval
        val pitch = beepPitch
        hiss.tune(1700f + 300f * sin(clock * 0.9).toFloat(), 0.6f)

        for (i in out.indices) {
            var s = 0f
            staticGain += (staticTo - staticGain) * SMOOTH
            radioGain += (radioTo - radioGain) * SMOOTH
            jamGain += (jamTo - jamGain) * SMOOTH
            master += (masterTo - master) * SMOOTH

            if (staticGain > 0.001f) {
                filtered = filtered * 0.6f + noise() * 0.4f
                s += filtered * 0.07f * staticGain
                if (noise() > 0.9998f) s += noise() * 0.45f * staticGain // craquement
            }
            if (radioGain > 0.001f) s += hiss.next(noise()) * 0.16f * radioGain
            if (jamGain > 0.001f) {
                if (--jamLeft <= 0) {
                    jamLeft = (Synth.RATE * (0.03f + 0.05f * (noise() + 1f))).toInt()
                    jamTarget = if (noise() > 0f) 0.15f + 0.2f * abs(noise()) else 0.02f
                }
                jamLevel += (jamTarget - jamLevel) * 0.02f
                s += noise() * jamLevel * jamGain
            }

            if (heart > 0f) {
                beatClock += DT
                if (beatClock >= heart) {
                    beatClock = 0f
                    beat.play(heartbeatVolume)
                    beat.poll()
                }
            }
            if (bip > 0f) {
                beepClock += DT
                if (beepClock >= bip) {
                    beepClock = 0f
                    beepT = 0f
                }
            } else {
                beepClock = 0f
            }
            if (beepT < BEEP) {
                // bip court, un peu « électronique » (carré adouci)
                beepPhase += pitch * DT
                val sq = if (beepPhase % 1.0 < 0.5) 1f else -1f
                s += sq * minOf(1f, beepT / 0.004f) * minOf(1f, (BEEP - beepT) / 0.01f) * 0.16f
                beepT += DT
            }

            for (k in shots.indices) s += shots[k].next()
            out[i] = (limit(s * master) * Short.MAX_VALUE).toInt().toShort()
        }
        clock += out.size * DT.toDouble()
        return out
    }

    /** Transparent jusqu'à 0,8, puis arrondi : plusieurs sons ensemble ne saturent jamais net. */
    private fun limit(x: Float): Float {
        val a = abs(x)
        if (a <= 0.8f) return x
        val y = 0.8f + 0.18f * tanh((a - 0.8f) / 0.18f)
        return if (x < 0f) -y else y
    }

    private companion object {
        const val DT = 1f / Synth.RATE
        const val SMOOTH = 0.003f // environ 15 ms
        const val BEEP = 0.07f
    }
}

/** Filtre passe-bande accordable à chaque échantillon. Gain 1 au centre. */
internal class BandPass {
    private var g = 0f
    private var k = 1f
    private var a = 1f
    private var s1 = 0f
    private var s2 = 0f

    fun tune(freq: Float, q: Float): BandPass {
        g = tan(PI * freq / Synth.RATE).toFloat()
        k = 1f / q
        a = 1f / (1f + g * (g + k))
        return this
    }

    fun next(x: Float): Float {
        val v3 = x - s2
        val v1 = a * s1 + g * a * v3
        val v2 = s2 + g * a * s1 + g * g * a * v3
        s1 = 2f * v1 - s1
        s2 = 2f * v2 - s2
        return v1 * k
    }
}

/**
 * Fabrication des sons ponctuels, une fois au lancement.
 *
 * Un haut-parleur de téléphone ne rend presque rien sous 400 Hz : chaque son garde donc de l'énergie
 * au-dessus, même les coups graves. Un vrai signe et son faux ami diffèrent toujours par au moins deux
 * traits (hauteur, rythme, durée, note ou bruit), pour rester distincts dehors.
 */
internal object Synth {
    const val RATE = 22050
    private const val TAU = 2 * PI

    private fun n(seconds: Float) = (seconds * RATE).toInt()

    private fun make(seconds: Float, peak: Float, f: (t: Float) -> Float): FloatArray {
        val a = FloatArray(n(seconds)) { f(it / RATE.toFloat()) }
        // Fin ramenée à zéro (pas de clic parasite), puis niveau de crête voulu.
        val edge = minOf(n(0.01f), a.size / 4)
        for (i in 0 until edge) a[a.size - 1 - i] *= i / edge.toFloat()
        val max = a.maxOf { abs(it) }
        for (i in a.indices) a[i] *= peak / max
        return a
    }

    private fun Random.noise() = nextFloat() * 2f - 1f
    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)
    private fun smooth(a: Float, b: Float, x: Float): Float {
        val k = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return k * k * (3 - 2 * k)
    }

    /** Coup sourd : grave saturé (ses harmoniques passent sur un petit haut-parleur) et choc mat. */
    private class Thud(private val from: Float, private val to: Float, seed: Int) {
        private val r = Random(seed)
        private val body = BandPass().tune(480f, 1.0f)
        private val knock = BandPass().tune(900f, 0.9f)
        private var phase = 0.0
        fun next(t: Float): Float {
            if (t < 0f || t > 0.4f) return 0f
            phase += lerp(from, to, t / 0.08f) / RATE
            val low = tanh(3.5f * sin(TAU * phase).toFloat() * exp(-t * 13f))
            val x = r.noise()
            return minOf(1f, t / 0.003f) *
                (low * 0.32f + body.next(x) * 4.2f * exp(-t * 17f) + knock.next(x) * 2.2f * exp(-t * 40f))
        }
    }

    /** Cinq pas, un toutes les 0,62 s. */
    fun steps(): FloatArray {
        val gap = 0.62f
        val thuds = List(5) { Thud(105f - 6f * (it % 2), 62f, 11 + it) }
        return make(gap * 4 + 0.42f, 0.92f) { t ->
            var s = 0f
            for (k in thuds.indices) s += thuds[k].next(t - k * gap)
            s
        }
    }

    /** Une branche qui casse : un seul claquement très court, sans grave. */
    fun crack(): FloatArray {
        val r = Random(3)
        val a = BandPass().tune(2400f, 1.6f)
        val b = BandPass().tune(4300f, 1.2f)
        return make(0.12f, 0.92f) { t ->
            val x = r.noise() * exp(-t * 170f)
            a.next(x) * 1.2f + b.next(x)
        }
    }

    /** « Aaa-ooo » traînant : source vocale à 190 → 140 Hz passée dans trois formants qui glissent. */
    fun voiceWord(): FloatArray {
        val r = Random(5)
        val f1 = BandPass(); val f2 = BandPass(); val f3 = BandPass()
        var phase = 0.0
        val len = 1.7f
        return make(len, 0.92f) { t ->
            val glide = smooth(0.55f, 1.2f, t)
            val f0 = lerp(190f, 140f, t / len) * (1f + 0.018f * sin(TAU * 5.2 * t).toFloat() * smooth(0.3f, 0.7f, t))
            phase += f0 / RATE
            val p = phase - Math.floor(phase)
            // Cordes vocales : une impulsion brève à chaque période, riche en harmoniques, et un peu d'air.
            val src = (if (p < 0.12) sin(TAU * p / 0.12) else 0.0).toFloat() + 0.03f * r.noise()
            f1.tune(lerp(800f, 520f, glide), 6f)
            f2.tune(lerp(1280f, 900f, glide), 8f)
            f3.tune(lerp(2650f, 2400f, glide), 9f)
            val env = smooth(0f, 0.12f, t) * (1f - smooth(len - 0.5f, len, t))
            // Les formants hauts sont remontés : c'est eux que le téléphone rend le mieux.
            tanh((f1.next(src) + 1.6f * f2.next(src) + 2.6f * f3.next(src)) * 2f) * env
        }
    }

    /** Souffles hachés : six bouffées de bruit, longueurs et silences inégaux, aucune note. */
    fun voiceChopped(): FloatArray {
        val r = Random(9)
        val a = BandPass().tune(2300f, 0.7f)
        val b = BandPass().tune(4800f, 0.7f)
        val starts = floatArrayOf(0f, 0.17f, 0.45f, 0.58f, 0.92f, 1.21f)
        val lengths = floatArrayOf(0.09f, 0.16f, 0.06f, 0.19f, 0.10f, 0.14f)
        return make(1.4f, 0.92f) { t ->
            var env = 0f
            for (k in starts.indices) {
                val u = (t - starts[k]) / lengths[k]
                if (u in 0f..1f) env = minOf(1f, u / 0.12f) * minOf(1f, (1f - u) / 0.25f)
            }
            val x = r.noise()
            (a.next(x) + 0.7f * b.next(x)) * env
        }
    }

    /** Cri bref : note aiguë qui bondit puis retombe. */
    fun cry(): FloatArray {
        val r = Random(13)
        val throat = BandPass()
        var phase = 0.0
        return make(0.75f, 0.92f) { t ->
            val f0 = (if (t < 0.14f) lerp(820f, 1480f, t / 0.14f) else lerp(1480f, 760f, (t - 0.14f) / 0.6f)) *
                (1f + 0.035f * sin(TAU * 17 * t).toFloat())
            phase += f0 / RATE
            val x = (sin(TAU * phase) + 0.6 * sin(TAU * 2 * phase) + 0.35 * sin(TAU * 3 * phase)).toFloat()
            val breath = throat.tune(2.1f * f0, 2f).next(r.noise()) * 0.7f
            tanh((x + breath) * 1.5f) * smooth(0f, 0.025f, t) * (1f - smooth(0.35f, 0.75f, t))
        }
    }

    /** Grognement sourd : gorge à 70 Hz, rugueuse, tenue 1,6 s, rien dans l'aigu. */
    fun growl(): FloatArray {
        val r = Random(17)
        val a = BandPass().tune(380f, 1.6f)
        val b = BandPass().tune(700f, 2.2f)
        var phase = 0.0
        var drift = 0f
        val len = 1.6f
        return make(len, 0.92f) { t ->
            drift = drift * 0.9985f + r.noise() * 0.02f
            phase += (72f - 14f * t) * (1f + 0.25f * drift) / RATE
            val saw = (2.0 * (phase - Math.floor(phase)) - 1.0).toFloat()
            val rough = 0.62f + 0.38f * sin(TAU * 23 * t + 2 * drift).toFloat()
            val x = saw + 0.12f * r.noise()
            tanh((a.next(x) + 1.9f * b.next(x)) * 3.2f) * rough * smooth(0f, 0.25f, t) * (1f - smooth(1f, len, t))
        }
    }

    /** « Boum-boum » : grave saturé, pour rester audible sans casque. */
    fun heartbeat(): FloatArray {
        val one = Thud(78f, 50f, 21)
        val two = Thud(70f, 46f, 22)
        return make(0.55f, 0.95f) { t -> one.next(t) + 0.7f * two.next(t - 0.2f) }
    }

    /** Trois secondes : souffle qui enfle par respirations de plus en plus serrées, cœur qui s'emballe. */
    fun telegraph(): FloatArray {
        val r = Random(25)
        val air = BandPass()
        val beats = ArrayList<Pair<Float, Thud>>()
        var at = 0.05f
        while (at < 2.9f) {
            beats += at to Thud(82f, 52f, 31 + beats.size)
            at += lerp(0.55f, 0.24f, at / 2.6f)
        }
        var breath = 0.0
        return make(3f, 0.9f) { t ->
            val k = t / 3f
            breath += lerp(1.1f, 3.2f, k) / RATE
            val swell = 0.45f + 0.55f * sin(TAU * breath - PI / 2).toFloat()
            var s = air.tune(lerp(600f, 1700f, k), 0.9f).next(r.noise()) * (0.25f + 1.6f * k * k) * maxOf(0.1f, swell)
            for ((b, thud) in beats) s += thud.next(t - b) * (0.45f + 0.35f * k)
            s * minOf(1f, t / 0.05f) * (1f - smooth(2.9f, 3f, t))
        }
    }

    /** Grand souffle qui passe : le bruit monte d'un coup, balaie l'aigu, puis s'éloigne. */
    fun passThrough(): FloatArray {
        val r = Random(41)
        val air = BandPass()
        val chest = Thud(90f, 45f, 42)
        return make(1.6f, 0.95f) { t ->
            val up = smooth(0f, 0.22f, t)
            val f = if (t < 0.22f) lerp(500f, 2600f, t / 0.22f) else lerp(2600f, 420f, (t - 0.22f) / 1f)
            air.tune(f, 0.8f).next(r.noise()) * 1.6f * up * exp(-maxOf(0f, t - 0.25f) * 2.8f) +
                chest.next(t - 0.18f) * 0.8f
        }
    }

    fun glitch(): FloatArray {
        val r = Random(51)
        return make(0.18f, 0.75f) { t -> r.noise() * exp(-t * 14f) }
    }
}
