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
import kotlin.math.tanh
import kotlin.random.Random

enum class Sfx { PICK, PLACE, INVALID, BOMB, GAME_OVER, NEW_BEST, CLICK, COIN, POWER, TICK, ACHIEVE, ROTATE, WHOOSH, SHATTER, BASS_HIT, LEVEL_UP, SPIN_TICK, WIN, UNDO, HINT, SWOOSH_UI, GEM, FEVER, CHEST }

enum class MusicMood { MENU, GAME }

/**
 * Procedural audio. Effects are synthesised once to WAV (cached) and played via
 * SoundPool with stereo panning; music is a two-mood generative synth (menu and
 * game) that brightens and speeds its arpeggio with combo intensity.
 */
class SoundEngine(private val context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(14)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<Sfx, Int>()
    private val clearIds = IntArray(8)
    @Volatile private var loaded = false

    var sfxEnabled = true
    var musicEnabled = true
        set(v) { field = v; if (v) startMusic() else stopMusic() }
    var mood = MusicMood.MENU
        set(v) { field = v; music?.mood = v }

    private val rate = 44100

    fun load() {
        if (loaded) return
        Thread {
            val dir = File(context.cacheDir, "sfx_v3").apply { mkdirs() }
            fun reg(name: String, gen: () -> FloatArray): Int {
                val f = File(dir, "$name.wav")
                if (!f.exists()) writeWav(f, gen())
                return pool.load(f.absolutePath, 1)
            }
            ids[Sfx.PICK] = reg("pick") { layer(blip(900f, 1400f, 0.06f, 0.28f), noiseBurst(0.03f, 0.06f, 0.5f)) }
            ids[Sfx.PLACE] = reg("place") { thock() }
            ids[Sfx.INVALID] = reg("invalid") { buzz() }
            ids[Sfx.BOMB] = reg("bomb") { boom() }
            ids[Sfx.GAME_OVER] = reg("over") { melody(floatArrayOf(659f, 587f, 523f, 440f, 349f), 0.17f, 0.5f, soft = true) }
            ids[Sfx.NEW_BEST] = reg("best") { fanfare() }
            ids[Sfx.CLICK] = reg("click") { layer(blip(2200f, 1700f, 0.03f, 0.22f), noiseBurst(0.012f, 0.05f, 0.8f)) }
            ids[Sfx.COIN] = reg("coin") { coin() }
            ids[Sfx.POWER] = reg("power") { sweep(250f, 1600f, 0.42f) }
            ids[Sfx.TICK] = reg("tick") { blip(1200f, 1150f, 0.035f, 0.3f) }
            ids[Sfx.ACHIEVE] = reg("ach") { melody(floatArrayOf(784f, 988f, 1175f, 1568f, 1976f), 0.065f, 0.55f) }
            ids[Sfx.ROTATE] = reg("rot") { layer(sweep(500f, 1000f, 0.14f), noiseBurst(0.12f, 0.08f, 0.3f)) }
            ids[Sfx.WHOOSH] = reg("whoosh") { whoosh(0.45f, rising = true) }
            ids[Sfx.SWOOSH_UI] = reg("swoosh") { whoosh(0.22f, rising = false) }
            ids[Sfx.SHATTER] = reg("shatter") { shatter() }
            ids[Sfx.BASS_HIT] = reg("bass") { bassHit() }
            ids[Sfx.LEVEL_UP] = reg("lvl") { levelUp() }
            ids[Sfx.SPIN_TICK] = reg("spin") { layer(blip(2600f, 2400f, 0.018f, 0.2f), noiseBurst(0.01f, 0.1f, 0.9f)) }
            ids[Sfx.WIN] = reg("win") { chord(doubleArrayOf(523.25, 659.25, 783.99, 1046.5), 1.4f) }
            ids[Sfx.UNDO] = reg("undo") { sweep(1400f, 350f, 0.3f) }
            ids[Sfx.HINT] = reg("hint") { melody(floatArrayOf(1319f, 1760f), 0.08f, 0.35f) }
            ids[Sfx.GEM] = reg("gem") { layer(melody(floatArrayOf(1568f, 2093f, 2637f), 0.05f, 0.5f), noiseBurst(0.2f, 0.05f, 0.95f)) }
            ids[Sfx.FEVER] = reg("fever") { layer(sweep(200f, 2400f, 0.6f), chord(doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 1318.5), 1.3f), bassHit()) }
            ids[Sfx.CHEST] = reg("chest") { layer(thock(), melody(floatArrayOf(523f, 784f, 1047f, 1568f, 2093f, 2637f), 0.06f, 0.6f), noiseBurst(0.5f, 0.08f, 0.9f)) }
            for (k in 0 until 8) clearIds[k] = reg("clear$k") { chime(k) }
            loaded = true
        }.start()
    }

    /** [pan] -1 (left) .. 1 (right). */
    fun play(s: Sfx, volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f) {
        if (!sfxEnabled || !loaded) return
        val l = volume * (1f - pan.coerceIn(0f, 1f) * 0.7f)
        val r = volume * (1f + pan.coerceIn(-1f, 0f) * 0.7f)
        ids[s]?.let { pool.play(it, l, r, 1, 0, pitch.coerceIn(0.5f, 2f)) }
    }

    /** Layered line-clear: chime climbing with combo + shatter + bass hit on big clears. */
    fun playClear(combo: Int, lines: Int, pan: Float = 0f) {
        if (!sfxEnabled || !loaded) return
        val idx = (combo - 1).coerceIn(0, 7)
        val l = 1f - pan.coerceIn(0f, 1f) * 0.5f
        val r = 1f + pan.coerceIn(-1f, 0f) * 0.5f
        pool.play(clearIds[idx], l, r, 2, 0, 1f)
        play(Sfx.SHATTER, 0.55f + 0.1f * lines, 0.9f + Random.nextFloat() * 0.2f, pan)
        if (lines >= 2) play(Sfx.BASS_HIT, 0.8f, 1f)
        if (lines >= 3) { pool.play(clearIds[(idx + 2).coerceAtMost(7)], 0.6f, 0.6f, 1, 0, 1f); play(Sfx.WHOOSH, 0.7f) }
        music?.boost((combo / 6f + lines * 0.08f).coerceIn(0f, 1f))
    }

    // ------------------------------------------------------------ synthesis

    private fun env(t: Float, a: Float, d: Float) = if (t < a) t / a else exp(-(t - a) / d)
    private fun n(dur: Float) = (dur * rate).toInt()

    private fun layer(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.maxOf { it.size })
        parts.forEach { p -> for (i in p.indices) out[i] += p[i] }
        return out
    }

    private fun blip(f0: Float, f1: Float, dur: Float, amp: Float): FloatArray {
        var ph = 0.0
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat(); val k = t / dur
            ph += 2 * PI * (f0 + (f1 - f0) * k) / rate
            (sin(ph) * amp * env(t, 0.002f, dur / 3f)).toFloat()
        }
    }

    private fun noiseBurst(dur: Float, amp: Float, bright: Float): FloatArray {
        var lp = 0f
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat()
            val w = Random.nextFloat() * 2 - 1
            lp += (w - lp) * (1f - bright)
            ((w - lp) * amp * env(t, 0.001f, dur / 4f))
        }
    }

    private fun thock(): FloatArray {
        var ph = 0.0; var lp = 0f
        return FloatArray(n(0.2f)) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (85f + 190f * exp(-t * 38f)) / rate
            lp += (Random.nextFloat() * 2 - 1 - lp) * 0.3f
            val click = if (t < 0.004f) (Random.nextFloat() * 2 - 1) * 0.4f else 0f
            ((sin(ph) * 0.8f + lp * 0.45f * exp(-t * 70f)) * env(t, 0.001f, 0.05f) + click).toFloat()
        }
    }

    private fun buzz(): FloatArray {
        var ph = 0.0
        return FloatArray(n(0.2f)) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (if (t < 0.08f) 210f else 165f) / rate
            (tanh(sin(ph) * 3.0) * 0.16 * env(t, 0.004f, 0.07f)).toFloat()
        }
    }

    private fun boom(): FloatArray {
        var ph = 0.0; var lp = 0f
        return FloatArray(n(1.2f)) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (38f + 140f * exp(-t * 11f)) / rate
            lp += (Random.nextFloat() * 2 - 1 - lp) * (0.06f + 0.35f * exp(-t * 7f))
            val body = tanh(sin(ph) * 1.8) * 0.85 * env(t, 0.002f, 0.3f)
            (body + lp * 1.1f * env(t, 0.001f, 0.22f) + shimmerAt(t) * 0.0).toFloat()
        }
    }

    private fun shimmerAt(t: Float) = 0f

    private fun bassHit(): FloatArray {
        var ph = 0.0
        return FloatArray(n(0.6f)) { i ->
            val t = i / rate.toFloat()
            ph += 2 * PI * (55f + 70f * exp(-t * 25f)) / rate
            (tanh(sin(ph) * 2.2) * 0.75 * env(t, 0.002f, 0.16f)).toFloat()
        }
    }

    private fun shatter(): FloatArray {
        // Glassy crunch: bright noise + random high tinkles.
        val out = noiseBurst(0.35f, 0.35f, 0.85f)
        val rnd = Random(7)
        repeat(9) {
            val start = (rnd.nextFloat() * 0.18f * rate).toInt()
            val f = 2500.0 + rnd.nextDouble() * 4500.0
            for (i in 0 until n(0.12f)) {
                if (start + i >= out.size) break
                val t = i / rate.toFloat()
                out[start + i] += (sin(2 * PI * f * t) * 0.09 * exp(-t * 40.0)).toFloat()
            }
        }
        return out
    }

    private fun whoosh(dur: Float, rising: Boolean): FloatArray {
        var lp = 0f; var lp2 = 0f
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat(); val k = t / dur
            val cut = if (rising) 0.02f + 0.5f * k else 0.5f - 0.45f * k
            val w = Random.nextFloat() * 2 - 1
            lp += (w - lp) * cut; lp2 += (lp - lp2) * cut
            (lp2 * 0.9f * sin(PI * k).toFloat())
        }
    }

    private fun bell(f: Double, t: Float, decay: Float): Double =
        (sin(2 * PI * f * t) + 0.5 * sin(2 * PI * f * 2.0 * t) * exp(-t * 5.0) + 0.22 * sin(2 * PI * f * 3.01 * t) * exp(-t * 9.0) +
            0.1 * sin(2 * PI * f * 4.2 * t) * exp(-t * 14.0)) * exp(-t / decay.toDouble())

    private fun chime(k: Int): FloatArray {
        val steps = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)
        val base = 523.25 * 2.0.pow(steps[k] / 12.0)
        val notes = doubleArrayOf(base, base * 1.25, base * 1.5, base * 2.0, base * 2.5)
        val dur = 1.1f
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat()
            var s = 0.0
            notes.forEachIndexed { j, f ->
                val tt = t - j * 0.038f
                if (tt > 0) s += bell(f, tt, 0.32f) * (if (j >= 3) 0.45 else 0.8)
            }
            // Soft "air" tail
            val air = (Random.nextFloat() * 2 - 1) * 0.025f * exp(-t * 6f)
            (s * 0.18 + air).toFloat()
        }
    }

    private fun chord(freqs: DoubleArray, dur: Float): FloatArray = FloatArray(n(dur)) { i ->
        val t = i / rate.toFloat()
        var s = 0.0
        freqs.forEachIndexed { j, f -> s += (sin(2 * PI * f * t) + 0.3 * sin(2 * PI * f * 2.003 * t)) * env(t, 0.01f + j * 0.02f, 0.5f) }
        (s * 0.12).toFloat()
    }

    private fun melody(notes: FloatArray, step: Float, amp: Float, soft: Boolean = false): FloatArray {
        val dur = notes.size * step + 0.6f
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat()
            var s = 0.0
            notes.forEachIndexed { j, f -> val tt = t - j * step; if (tt > 0) s += bell(f.toDouble(), tt, if (soft) 0.3f else 0.22f) }
            (s * amp * 0.33).toFloat()
        }
    }

    private fun fanfare(): FloatArray = layer(
        melody(floatArrayOf(523f, 659f, 784f, 1047f, 1319f, 1568f), 0.075f, 0.6f),
        chord(doubleArrayOf(523.25, 659.25, 783.99), 1.2f).let { c -> FloatArray(c.size + n(0.42f)).also { c.copyInto(it, n(0.42f)) } },
    )

    private fun levelUp(): FloatArray = layer(sweep(300f, 1200f, 0.35f), melody(floatArrayOf(784f, 1047f, 1319f, 1568f, 2093f), 0.06f, 0.5f))

    private fun coin(): FloatArray = FloatArray(n(0.4f)) { i ->
        val t = i / rate.toFloat()
        val f = if (t < 0.065f) 1046.5 else 1568.0
        val tt = if (t < 0.065f) t else t - 0.065f
        (bell(f, tt, 0.13f) * 0.3).toFloat()
    }

    private fun sweep(f0: Float, f1: Float, dur: Float): FloatArray {
        var ph = 0.0
        return FloatArray(n(dur)) { i ->
            val t = i / rate.toFloat(); val k = t / dur
            ph += 2 * PI * (f0 * (f1 / f0).pow(k)) / rate
            ((sin(ph) + 0.3 * sin(ph * 2) + 0.12 * sin(ph * 3)) * 0.22 * env(t, 0.01f, dur / 2.5f)).toFloat()
        }
    }

    private fun writeWav(f: File, data: FloatArray) {
        val peak = data.maxOf { kotlin.math.abs(it) }.coerceAtLeast(0.001f)
        val gain = if (peak > 0.95f) 0.95f / peak else 1f
        val bytes = ByteBuffer.allocate(44 + data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + data.size * 2).put("WAVE".toByteArray())
        bytes.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        bytes.put("data".toByteArray()).putInt(data.size * 2)
        val fade = minOf(600, data.size)
        for (i in data.indices) {
            var v = data[i] * gain
            if (i > data.size - fade) v *= (data.size - i) / fade.toFloat()
            bytes.putShort((v.coerceIn(-1f, 1f) * 32000).toInt().toShort())
        }
        FileOutputStream(f).use { it.write(bytes.array()) }
    }

    // ---------------------------------------------------------------- music

    private var music: MusicSynth? = null

    fun startMusic() {
        if (!musicEnabled || music != null) return
        music = MusicSynth().also { it.mood = mood; it.start() }
    }

    fun stopMusic() { music?.stop(); music = null }

    /** Fever layer: doubles the arpeggio rate and opens the filter fully. */
    fun setFever(on: Boolean) { music?.fever = on }

    fun release() { stopMusic(); pool.release() }
}

/**
 * Stereo generative music. MENU: slow lush 7th chords. GAME: driving pulse with
 * bass line, hats and an arpeggio; a low-pass filter opens as intensity rises.
 */
private class MusicSynth {
    private val sr = 32000
    @Volatile private var running = false
    @Volatile var mood = MusicMood.MENU
    @Volatile var fever = false
    @Volatile private var target = 0f
    private var thread: Thread? = null
    private val table = FloatArray(4096) { sin(2 * PI * it / 4096).toFloat() }
    private fun osc(ph: Double) = table[((ph - Math.floor(ph)) * 4096).toInt() and 4095]
    private fun saw(ph: Double): Float { val x = (ph - Math.floor(ph)).toFloat(); return 2f * x - 1f }

    fun boost(v: Float) { target = maxOf(target, v) }

    fun start() {
        running = true
        thread = Thread({ loop() }, "music").apply { priority = Thread.NORM_PRIORITY; start() }
    }

    fun stop() { running = false; thread?.join(400); thread = null }

    private fun midi(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(minBuf, sr * 2))
            .build()
        track.play()
        // Menu: Fmaj7 Em7 Dm7 Cmaj7  |  Game: Am F C G  Am F G E
        val menuChords = arrayOf(intArrayOf(53, 57, 60, 64), intArrayOf(52, 55, 59, 62), intArrayOf(50, 53, 57, 60), intArrayOf(48, 52, 55, 59))
        val gameChords = arrayOf(intArrayOf(57, 60, 64, 69), intArrayOf(53, 57, 60, 65), intArrayOf(48, 55, 60, 64), intArrayOf(55, 59, 62, 67),
            intArrayOf(57, 60, 64, 69), intArrayOf(53, 57, 60, 65), intArrayOf(55, 59, 62, 67), intArrayOf(52, 56, 59, 64))
        val bassPattern = intArrayOf(0, -1, 0, 12, -1, 0, 7, -1)
        val arp = intArrayOf(0, 1, 2, 3, 2, 1, 3, 2)
        val frames = 512
        val buf = ShortArray(frames * 2)
        val dl = FloatArray(sr); val dr = FloatArray(sr); var di = 0
        val pad = DoubleArray(8)
        var arpPh = 0.0; var arpEnv = 0f; var arpF = 440.0
        var bassPh = 0.0; var bassEnv = 0f; var bassF = 55.0
        var kickPh = 0.0; var kickT = 10f
        var hatEnv = 0f; var hp = 0f
        var lpL = 0f; var lpR = 0f; var bassLp = 0f
        var vol = 0f; var intensity = 0f; var duck = 1f
        var n = 0L; var curMood = mood; var moodFade = 1f
        while (running) {
            val game = curMood == MusicMood.GAME
            val bpm = if (game) 104.0 else 80.0
            val spb = sr * 60.0 / bpm
            val delayLen = (spb * 0.75).toInt().coerceAtMost(sr - 1)
            for (f in 0 until frames) {
                // Mood change: fade out, switch, fade in.
                if (mood != curMood) { moodFade -= 1f / (sr * 0.8f); if (moodFade <= 0f) { curMood = mood; moodFade = 0f; n = 0 } }
                else if (moodFade < 1f) moodFade = (moodFade + 1f / (sr * 1.2f)).coerceAtMost(1f)
                if (fever) target = 1f
                intensity += (target - intensity) * 0.00002f
                target *= 0.999992f

                val sixteenth = (spb / 4).toLong()
                val step = n / sixteenth
                val chords = if (game) gameChords else menuChords
                val barLen = (spb * 4).toLong()
                val chord = chords[((n / (barLen * (if (game) 1 else 2))) % chords.size).toInt()]
                val onStep = n % sixteenth == 0L
                if (onStep) {
                    val s16 = (step % 16).toInt()
                    if (game) {
                        if (s16 % 2 == 0 || fever) { arpF = midi(chord[arp[(s16 / (if (fever) 1 else 2)) % 8]] + 12 + if ((intensity > 0.5f && s16 % 4 == 2) || fever && s16 % 2 == 1) 12 else 0); arpEnv = 0.45f + 0.5f * intensity }
                        if (s16 % 4 == 0) { kickT = 0f; kickPh = 0.0 }
                        if (s16 % 4 == 2 || (intensity > 0.3f && s16 % 2 == 1)) hatEnv = 0.18f + 0.25f * intensity
                        val bp = bassPattern[(s16 / 2) % 8]
                        if (s16 % 2 == 0 && bp >= 0) { bassF = midi(chord[0] - 24 + bp); bassEnv = 1f }
                    } else if (s16 % 4 == 0) {
                        arpF = midi(chord[arp[(s16 / 4) % 8]] + 12); arpEnv = 0.35f
                    }
                }
                // Pads (wide stereo via detune per side)
                var padL = 0f; var padR = 0f
                for (v in 0 until 4) {
                    val fr = midi(chord[v])
                    pad[v * 2] += fr / sr; pad[v * 2 + 1] += fr * 1.006 / sr
                    padL += osc(pad[v * 2]) * 0.05f + saw(pad[v * 2]) * 0.012f
                    padR += osc(pad[v * 2 + 1]) * 0.05f + saw(pad[v * 2 + 1]) * 0.012f
                }
                // Filter opens with intensity
                val cut = (if (game) 0.08f else 0.05f) + 0.25f * intensity
                lpL += (padL - lpL) * cut; lpR += (padR - lpR) * cut
                // Pluck arpeggio
                arpPh += arpF / sr
                val pl = (osc(arpPh) + 0.35f * osc(arpPh * 2) + 0.1f * osc(arpPh * 3)) * arpEnv * 0.11f
                arpEnv *= if (game) 0.99966f else 0.99988f
                // Bass
                var bass = 0f
                if (game) {
                    bassPh += bassF / sr
                    bassLp += (saw(bassPh) - bassLp) * (0.04f + 0.08f * intensity)
                    bass = (bassLp * 0.6f + osc(bassPh) * 0.4f) * bassEnv * 0.32f
                    bassEnv *= 0.99985f
                }
                // Kick with sidechain duck
                var kick = 0f
                if (kickT < 0.35f) {
                    kickPh += (42 + 110 * exp(-kickT * 32.0)) / sr
                    kick = osc(kickPh) * 0.42f * exp(-kickT * 8.0).toFloat()
                    kickT += 1f / sr
                    duck = 0.55f + 0.45f * (kickT / 0.35f)
                } else duck += (1f - duck) * 0.001f
                // Hat
                var hat = 0f
                if (hatEnv > 0.001f) {
                    val w = Random.nextFloat() * 2 - 1
                    hp += (w - hp) * 0.7f
                    hat = (w - hp) * hatEnv * 0.22f
                    hatEnv *= 0.9975f
                }
                val panArp = sin(n / sr.toDouble() * 0.7).toFloat() * 0.5f
                var l = (lpL * duck + pl * (1f - panArp) + bass + kick + hat * 0.8f)
                var r = (lpR * duck + pl * (1f + panArp) + bass + kick + hat * 1.2f)
                // Ping-pong delay
                val rl = (di - delayLen + sr) % sr
                val outL = l + dr[rl] * 0.33f
                val outR = r + dl[rl] * 0.33f
                dl[di] = l * 0.6f + dr[rl] * 0.33f
                dr[di] = r * 0.6f + dl[rl] * 0.33f
                di = (di + 1) % sr
                vol += (0.5f - vol) * 0.00004f
                val g = vol * moodFade * 32767 * 0.5f
                buf[f * 2] = (tanh((outL * g / 32767).toDouble()) * 32767).toInt().toShort()
                buf[f * 2 + 1] = (tanh((outR * g / 32767).toDouble()) * 32767).toInt().toShort()
                n++
            }
            track.write(buf, 0, buf.size)
        }
        track.pause(); track.flush(); track.release()
    }
}
