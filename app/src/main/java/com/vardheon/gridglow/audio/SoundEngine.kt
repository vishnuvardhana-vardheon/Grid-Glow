package com.vardheon.gridglow.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Sfx { PICK, PLACE, INVALID, BOMB, GAME_OVER, NEW_BEST, CLICK, COIN, POWER, TICK, ACHIEVE, ROTATE }

/**
 * All audio is synthesised on first launch (no asset files): short effects are
 * rendered to WAV and played through SoundPool; music is a generative synth
 * that reacts to combo intensity.
 */
class SoundEngine(private val context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(10)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<Sfx, Int>()
    private val clearIds = IntArray(8)
    @Volatile private var loaded = false

    var sfxEnabled = true
    var musicEnabled = true
        set(v) { field = v; if (v) startMusic() else stopMusic() }

    private val rate = 44100

    fun load() {
        if (loaded) return
        Thread {
            val dir = File(context.cacheDir, "sfx_v2").apply { mkdirs() }
            fun reg(name: String, gen: () -> FloatArray): Int {
                val f = File(dir, "$name.wav")
                if (!f.exists()) writeWav(f, gen())
                return pool.load(f.absolutePath, 1)
            }
            ids[Sfx.PICK] = reg("pick") { blip(1100f, 1500f, 0.05f, 0.35f) }
            ids[Sfx.PLACE] = reg("place") { thock() }
            ids[Sfx.INVALID] = reg("invalid") { buzz() }
            ids[Sfx.BOMB] = reg("bomb") { boom() }
            ids[Sfx.GAME_OVER] = reg("over") { melody(floatArrayOf(659f, 523f, 440f, 330f), 0.16f, 0.5f) }
            ids[Sfx.NEW_BEST] = reg("best") { melody(floatArrayOf(523f, 659f, 784f, 1047f, 1319f), 0.09f, 0.6f) }
            ids[Sfx.CLICK] = reg("click") { blip(1800f, 1600f, 0.025f, 0.25f) }
            ids[Sfx.COIN] = reg("coin") { coin() }
            ids[Sfx.POWER] = reg("power") { sweep(300f, 1400f, 0.35f) }
            ids[Sfx.TICK] = reg("tick") { blip(1000f, 1000f, 0.03f, 0.3f) }
            ids[Sfx.ACHIEVE] = reg("ach") { melody(floatArrayOf(784f, 988f, 1175f, 1568f), 0.07f, 0.55f) }
            ids[Sfx.ROTATE] = reg("rot") { sweep(600f, 900f, 0.12f) }
            for (k in 0 until 8) clearIds[k] = reg("clear$k") { chime(k) }
            loaded = true
        }.start()
    }

    fun play(s: Sfx, volume: Float = 1f, pitch: Float = 1f) {
        if (!sfxEnabled || !loaded) return
        ids[s]?.let { pool.play(it, volume, volume, 1, 0, pitch.coerceIn(0.5f, 2f)) }
    }

    /** Line clear chime; higher combos climb the scale. */
    fun playClear(combo: Int, lines: Int) {
        if (!sfxEnabled || !loaded) return
        val idx = (combo - 1).coerceIn(0, 7)
        pool.play(clearIds[idx], 1f, 1f, 2, 0, 1f)
        if (lines >= 3) pool.play(clearIds[(idx + 2).coerceAtMost(7)], 0.6f, 0.6f, 1, 0, 1.0f)
        music?.intensity = (combo / 6f).coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------ synthesis

    private fun env(t: Float, a: Float, d: Float) = if (t < a) t / a else exp(-(t - a) / d)

    private fun blip(f0: Float, f1: Float, dur: Float, amp: Float): FloatArray {
        val n = (dur * rate).toInt(); var ph = 0.0
        return FloatArray(n) { i ->
            val t = i / rate.toFloat(); val k = t / dur
            ph += 2 * PI * (f0 + (f1 - f0) * k) / rate
            (sin(ph) * amp * env(t, 0.002f, dur / 3f)).toFloat()
        }
    }

    private fun thock(): FloatArray {
        val dur = 0.16f; val n = (dur * rate).toInt(); var ph = 0.0; var lp = 0f
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (90f + 160f * exp(-t * 40f)) / rate
            lp += (Random.nextFloat() * 2 - 1 - lp) * 0.25f
            ((sin(ph) * 0.75f + lp * 0.5f * exp(-t * 60f)) * env(t, 0.001f, 0.045f)).toFloat()
        }
    }

    private fun buzz(): FloatArray {
        val dur = 0.18f; val n = (dur * rate).toInt(); var ph = 0.0
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (if (t < 0.08f) 220f else 175f) / rate
            val sq = if (sin(ph) > 0) 1f else -1f
            (sq * 0.12f * env(t, 0.005f, 0.07f) + sin(ph) * 0.15f * env(t, 0.005f, 0.07f)).toFloat()
        }
    }

    private fun boom(): FloatArray {
        val dur = 0.9f; val n = (dur * rate).toInt(); var ph = 0.0; var lp = 0f
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (40f + 120f * exp(-t * 12f)) / rate
            lp += (Random.nextFloat() * 2 - 1 - lp) * (0.08f + 0.3f * exp(-t * 8f))
            ((sin(ph) * 0.8f * env(t, 0.002f, 0.25f)) + lp * 0.9f * env(t, 0.001f, 0.18f)).toFloat()
        }
    }

    private fun bell(f: Double, t: Float, decay: Float): Double =
        (sin(2 * PI * f * t) + 0.45 * sin(2 * PI * f * 2.0 * t) * exp(-t * 6.0) + 0.2 * sin(2 * PI * f * 3.01 * t) * exp(-t * 10.0)) * exp(-t / decay.toDouble())

    private fun chime(k: Int): FloatArray {
        // Major pentatonic climbing with combo level.
        val steps = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)
        val base = 523.25 * 2.0.pow(steps[k] / 12.0)
        val notes = doubleArrayOf(base, base * 1.25, base * 1.5, base * 2.0)
        val dur = 0.9f; val n = (dur * rate).toInt()
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            var s = 0.0
            notes.forEachIndexed { j, f ->
                val tt = t - j * 0.045f
                if (tt > 0) s += bell(f, tt, 0.28f) * (if (j == 3) 0.5 else 0.8)
            }
            val sparkle = if (t < 0.25f) (Random.nextFloat() * 2 - 1) * 0.04f * exp(-t * 14f) else 0f
            (s * 0.22 + sparkle).toFloat()
        }
    }

    private fun melody(notes: FloatArray, step: Float, amp: Float): FloatArray {
        val dur = notes.size * step + 0.5f; val n = (dur * rate).toInt()
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            var s = 0.0
            notes.forEachIndexed { j, f -> val tt = t - j * step; if (tt > 0) s += bell(f.toDouble(), tt, 0.22f) }
            (s * amp * 0.35).toFloat()
        }
    }

    private fun coin(): FloatArray {
        val dur = 0.35f; val n = (dur * rate).toInt()
        return FloatArray(n) { i ->
            val t = i / rate.toFloat()
            val f = if (t < 0.07f) 988.0 else 1319.0
            val tt = if (t < 0.07f) t else t - 0.07f
            (bell(f, tt, 0.12f) * 0.3).toFloat()
        }
    }

    private fun sweep(f0: Float, f1: Float, dur: Float): FloatArray {
        val n = (dur * rate).toInt(); var ph = 0.0
        return FloatArray(n) { i ->
            val t = i / rate.toFloat(); val k = t / dur
            ph += 2 * PI * (f0 * (f1 / f0).pow(k)) / rate
            ((sin(ph) + 0.3 * sin(ph * 2)) * 0.25 * env(t, 0.01f, dur / 2.5f)).toFloat()
        }
    }

    private fun writeWav(f: File, data: FloatArray) {
        val bytes = ByteBuffer.allocate(44 + data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + data.size * 2).put("WAVE".toByteArray())
        bytes.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        bytes.put("data".toByteArray()).putInt(data.size * 2)
        // Short fade-out avoids clicks.
        val fade = minOf(400, data.size)
        for (i in data.indices) {
            var v = data[i]
            if (i > data.size - fade) v *= (data.size - i) / fade.toFloat()
            bytes.putShort((v.coerceIn(-1f, 1f) * 32000).toInt().toShort())
        }
        FileOutputStream(f).use { it.write(bytes.array()) }
    }

    // ---------------------------------------------------------------- music

    private var music: MusicSynth? = null

    fun startMusic() {
        if (!musicEnabled || music != null) return
        music = MusicSynth().also { it.start() }
    }

    fun stopMusic() { music?.stop(); music = null }

    fun release() { stopMusic(); pool.release() }
}

/** Lightweight generative ambient track: pads, plucked arpeggio, soft kick, echo. */
private class MusicSynth {
    private val sr = 22050
    @Volatile private var running = false
    @Volatile var intensity = 0f
    private var thread: Thread? = null
    private val table = FloatArray(4096) { sin(2 * PI * it / 4096).toFloat() }
    private fun osc(ph: Double) = table[((ph - Math.floor(ph)) * 4096).toInt() and 4095]

    fun start() {
        running = true
        thread = Thread({ loop() }, "music").apply { priority = Thread.NORM_PRIORITY; start() }
    }

    fun stop() { running = false; thread?.join(300); thread = null }

    private fun midi(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, sr))
            .build()
        track.play()
        // Am  F  C  G  (two bars each), dreamy and loopable
        val chords = arrayOf(intArrayOf(57, 60, 64, 69), intArrayOf(53, 57, 60, 65), intArrayOf(48, 55, 60, 64), intArrayOf(55, 59, 62, 67))
        val bpm = 96.0
        val spb = sr * 60.0 / bpm // samples per beat
        val buf = ShortArray(1024)
        val delay = FloatArray((spb * 0.75).toInt())
        var di = 0
        var n = 0L
        val padPh = DoubleArray(8)
        var arpPh = 0.0; var arpEnv = 0f; var arpFreq = 440.0
        var kickPh = 0.0; var kickT = 10f
        var hatEnv = 0f; var lp = 0f
        var vol = 0f
        val pattern = intArrayOf(0, 2, 1, 3, 2, 1, 3, 2)
        while (running) {
            for (i in buf.indices) {
                val beat = n / spb
                val bar = (beat / 4).toInt()
                val chord = chords[(bar / 2) % chords.size]
                val eighth = (n / (spb / 2)).toLong()
                val inEighth = n % (spb / 2).toLong()
                if (inEighth == 0L) {
                    arpFreq = midi(chord[pattern[(eighth % 8).toInt()]] + 12)
                    arpEnv = 0.55f + 0.45f * intensity
                    if (intensity > 0.25f) hatEnv = 0.25f * intensity
                }
                if (n % spb.toLong() == 0L && (beat.toLong() % 2L == 0L)) { kickT = 0f; kickPh = 0.0 }

                var s = 0f
                // Pads: two slightly detuned sines per chord tone.
                for (v in 0 until 4) {
                    val f = midi(chord[v])
                    padPh[v * 2] += f / sr; padPh[v * 2 + 1] += f * 1.004 / sr
                    s += (osc(padPh[v * 2]) + osc(padPh[v * 2 + 1])) * 0.045f
                }
                // Pluck
                arpPh += arpFreq / sr
                s += (osc(arpPh) + 0.3f * osc(arpPh * 2)) * arpEnv * 0.12f
                arpEnv *= 0.99975f
                // Kick
                if (kickT < 0.3f) {
                    kickPh += (45 + 90 * exp(-kickT * 30.0)) / sr
                    s += osc(kickPh) * 0.35f * exp(-kickT * 9.0).toFloat()
                    kickT += 1f / sr
                }
                // Hat (filtered noise)
                if (hatEnv > 0.001f) {
                    val noise = Random.nextFloat() * 2 - 1
                    lp += (noise - lp) * 0.6f
                    s += (noise - lp) * hatEnv * 0.25f
                    hatEnv *= 0.9985f
                }
                // Echo
                val echoed = s + delay[di] * 0.38f
                delay[di] = echoed
                di = (di + 1) % delay.size
                vol += (0.5f - vol) * 0.00005f // fade in
                buf[i] = (echoed * vol * 32767 * 0.55f).coerceIn(-32767f, 32767f).toInt().toShort()
                n++
            }
            track.write(buf, 0, buf.size)
        }
        track.pause(); track.flush(); track.release()
    }
}
