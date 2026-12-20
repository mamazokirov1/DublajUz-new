package uz.dublaj.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import timber.log.Timber
import uz.dublaj.pipeline.PitchShift
import uz.dublaj.text.TextNormalizer
import uz.dublaj.util.WorkDir
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * O'zbekcha oflayn ovoz: Ovoz TTS v1 (OvozAI, Apache-2.0, https://huggingface.co/ali10x/ovoz-tts-v1).
 *
 * Model APK ichida (assets/models/ovoz-tts-v1.onnx + .json), birinchi ishga tushishda ilova papkasiga
 * ko'chiriladi (AssetModelInstaller). Alohida yuklab olish yo'q.
 *
 * Kirishlar: tokens/stress (int64 [1,T]), voice (int64 [1]), speed, pitch_shift, pitch_range (float32 [1]).
 * Chiqish: audio (float32, 24 kHz) va durations. Matn -> token: [UzFrontend] (modelning rasmiy frontendi porti).
 * Model bir vaqtda BITTA gapni o'qiydi, shuning uchun matn gaplarga bo'linadi.
 *
 * Eski VITS API saqlangan (load/synthesize/configure ...), shuning uchun qolgan kod o'zgarmaydi.
 */
class VitsSynthesizer(
    private val session: OrtSession,
    private val env: OrtEnvironment,
    private val sampleRate: Int,
    private var minLengthScale: Float,
    private val maxChars: Int,
    private var pauseS: Float,
    private val normalizer: TextNormalizer
) {
    private val closed = AtomicBoolean(false)

    /** Eski ko'p spikerli API bilan moslik uchun; Ovoz TTS v1 bitta ovozli. */
    @Volatile var speakerId: Int? = null

    /** Model bitta ovozli: rollar (erkak/ayol/bola) ton siljitish bilan beriladi. */
    @Suppress("UNUSED_PARAMETER")
    fun speakerIdFor(role: String): Int? = null

    /** length_scale boshlang'ich qiymati (1 / nutq tezligi). */
    @Volatile private var baseScale = 1.0f

    /** Ovoz tembri (yarim ton). Kichik siljish modelning o'z pitch_shift kirishi bilan, qolgani DSP bilan. */
    @Volatile var pitchSemitones = 0f

    @Volatile private var userPron: List<Pair<Regex, String>> = emptyList()

    /** Talaffuz lug'ati: har qatorda "so'z = qanday o'qilsin". */
    fun setUserPronunciations(raw: String) {
        val list = ArrayList<Pair<Regex, String>>()
        for (line in raw.lines()) {
            val parts = line.trim().split(Regex("\\s*(=>|->|=)\\s*"), limit = 2)
            if (parts.size != 2) continue
            val key = parts[0].trim()
            val value = parts[1].trim()
            if (key.isEmpty() || value.isEmpty()) continue
            list.add(
                Pair(
                    Regex("(?<![\\p{L}'])" + Regex.escape(key) + "(?![\\p{L}'])", RegexOption.IGNORE_CASE),
                    value
                )
            )
        }
        userPron = list
    }

    private fun applyUserPron(text: String): String {
        var t = text
        for ((re, v) in userPron) t = t.replace(re) { v }
        return t
    }

    /** Chunk boshi/oxiridagi jimlikni kesadi: vaqt hisobi aniqroq bo'ladi. */
    private fun trimSilence(a: ShortArray): ShortArray {
        if (a.size < sampleRate / 10) return a
        var peak = 0
        for (v in a) {
            val x = if (v < 0) -v.toInt() else v.toInt()
            if (x > peak) peak = x
        }
        if (peak < 300) return a
        val thr = maxOf(120, (peak * 0.012f).toInt())
        val win = maxOf(1, sampleRate / 200) // 5 ms
        fun loud(start: Int): Boolean {
            val end = minOf(a.size, start + win)
            if (end <= start) return false
            var s = 0L
            for (i in start until end) s += if (a[i] < 0) -a[i].toInt() else a[i].toInt()
            return s / (end - start) > thr
        }
        var first = 0
        while (first < a.size && !loud(first)) first += win
        var last = a.size
        while (last > 0 && !loud(maxOf(0, last - win))) last -= win
        if (first >= last) return a
        val from = maxOf(0, first - sampleRate * 20 / 1000)
        val to = minOf(a.size, last + sampleRate * 50 / 1000)
        return a.copyOfRange(from, to)
    }

    /**
     * Sintez parametrlarini almashtirish (modelni qayta yuklamasdan).
     * [noise] va [noiseW] eski VITS uchun edi; Ovoz TTS v1 da ishlatilmaydi (imzo moslik uchun qoldirilgan).
     */
    @Suppress("UNUSED_PARAMETER")
    fun configure(noise: Float, noiseW: Float, baseLength: Float, minLength: Float, pause: Float, pitch: Float = 0f) {
        pitchSemitones = pitch
        baseScale = baseLength
        minLengthScale = minLength
        pauseS = pause
    }

    data class SegmentAudio(
        val pcm: ShortArray,
        val sampleRate: Int,
        val lengthScale: Float
    ) {
        val durationSec: Double get() = pcm.size.toDouble() / sampleRate
    }

    fun synthesize(text: String, slotSec: Double? = null): SegmentAudio {
        check(!closed.get())
        var prepared = normalizer.normalize(applyUserPron(text))
        prepared = prepared.replace(Regex("\\s*[–—―]\\s*|\\s+-\\s+"), ", ")
        if (prepared.isBlank()) {
            return SegmentAudio(ShortArray(0), sampleRate, 1f)
        }

        val semis = pitchSemitones
        val nativeSemis = semis.coerceIn(-NATIVE_SEMITONES_MAX, NATIVE_SEMITONES_MAX)
        val restSemis = semis - nativeSemis
        val pitchLog = nativeSemis * LOG_F0_PER_SEMITONE

        var scale = baseScale
        var audio = synthInternal(prepared, scale, pitchLog)

        if (slotSec != null && slotSec > 0 && minLengthScale < scale) {
            val dur = audio.size.toDouble() / sampleRate
            if (dur > slotSec) {
                scale = maxOf(minLengthScale, (scale * (slotSec / dur) * 0.97).toFloat())
                audio = synthInternal(prepared, scale, pitchLog)
            }
        }
        audio = fade(PitchShift.shift(audio, sampleRate, restSemis))
        return SegmentAudio(audio, sampleRate, scale)
    }

    /** Boshi va oxiridagi "chiq" ovozini yo'qotish uchun 6 ms yumshoq kirish/chiqish. */
    private fun fade(a: ShortArray): ShortArray {
        val n = minOf(a.size / 2, (sampleRate * 0.006).toInt())
        for (i in 0 until n) {
            val g = i.toFloat() / n
            a[i] = (a[i] * g).toInt().toShort()
            a[a.size - 1 - i] = (a[a.size - 1 - i] * g).toInt().toShort()
        }
        return a
    }

    private fun synthInternal(text: String, lengthScale: Float, pitchLog: Float): ShortArray {
        // Model bir gapni o'qiydi: avval uzun matnni bo'laklaymiz, keyin har bo'lakni gaplarga ajratamiz
        val sentences = ArrayList<String>()
        for (chunk in splitText(text, maxChars)) sentences.addAll(UzFrontend.splitSentences(chunk))

        val speed = (1f / lengthScale.coerceAtLeast(0.01f)).coerceIn(MIN_SPEED, MAX_SPEED)
        val parts = mutableListOf<ShortArray>()
        val pause = ShortArray((sampleRate * pauseS).toInt())
        val pauseShort = ShortArray((sampleRate * pauseS * 0.5f).toInt())

        sentences.forEachIndexed { i, sentence ->
            val pcm = synthSentence(sentence, speed, pitchLog, 0)
            if (pcm.isNotEmpty()) parts += pcm
            if (i < sentences.lastIndex && pcm.isNotEmpty()) {
                val endCh = sentence.trimEnd().lastOrNull()
                val sentenceEnd = endCh != null && ".!?…".indexOf(endCh) >= 0
                parts += if (sentenceEnd) pause else pauseShort
            }
        }

        if (parts.isEmpty()) return ShortArray(0)
        val total = parts.sumOf { it.size }
        val out = ShortArray(total)
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }

    /** Bitta gapni o'qiydi. Juda uzun bo'lsa (512 token) o'rtasidan ikkiga bo'ladi. */
    private fun synthSentence(sentence: String, speed: Float, pitchLog: Float, depth: Int): ShortArray {
        val ph: UzFrontend.Phonemes = try {
            UzFrontend.phonemize(sentence)
        } catch (e: UzFrontend.NothingToPronounce) {
            return ShortArray(0)
        } catch (e: IndexOutOfBoundsException) {
            // Juda katta son (13+ xonali): raqamlarsiz o'qiymiz
            val stripped = sentence.replace(Regex("\\p{Nd}+"), " ").trim()
            if (stripped.isEmpty() || stripped == sentence || depth > 8) return ShortArray(0)
            return synthSentence(stripped, speed, pitchLog, depth + 1)
        } catch (e: IllegalArgumentException) {
            return ShortArray(0)
        }
        for (u in ph.unknown) if (u.isNotEmpty()) dropped.add(u[0])

        if (ph.ids.size > UzFrontend.MAX_TOKENS) {
            if (depth > 8 || sentence.length < 2) return ShortArray(0)
            val mid = sentence.length / 2
            var cut = sentence.lastIndexOf(' ', mid)
            if (cut <= 0) cut = sentence.indexOf(' ', mid)
            if (cut <= 0) cut = mid
            val a = synthSentence(sentence.substring(0, cut).trim(), speed, pitchLog, depth + 1)
            val b = synthSentence(sentence.substring(cut).trim(), speed, pitchLog, depth + 1)
            val gap = ShortArray((sampleRate * pauseS * 0.5f).toInt())
            val out = ShortArray(a.size + gap.size + b.size)
            System.arraycopy(a, 0, out, 0, a.size)
            System.arraycopy(gap, 0, out, a.size, gap.size)
            System.arraycopy(b, 0, out, a.size + gap.size, b.size)
            return out
        }

        val inputs = HashMap<String, OnnxTensor>()
        val out: ShortArray = try {
            inputs["tokens"] = OnnxTensor.createTensor(env, arrayOf(ph.ids))
            inputs["stress"] = OnnxTensor.createTensor(env, arrayOf(ph.stress))
            inputs["voice"] = OnnxTensor.createTensor(env, longArrayOf(0L))
            inputs["speed"] = OnnxTensor.createTensor(env, floatArrayOf(speed))
            inputs["pitch_shift"] = OnnxTensor.createTensor(env, floatArrayOf(pitchLog))
            inputs["pitch_range"] = OnnxTensor.createTensor(env, floatArrayOf(1f))
            session.run(inputs).use { result ->
                val value = result.get("audio").orElse(null) ?: result.get(0)
                val tensor = value as OnnxTensor
                val buf = tensor.floatBuffer.duplicate()
                val floats = FloatArray(buf.remaining())
                buf.get(floats)
                val pcm = ShortArray(floats.size) { i ->
                    (floats[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                trimSilence(pcm)
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
        return out
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                session.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val MODEL_FILE = "ovoz-tts-v1.onnx"
        const val CONFIG_FILE = "ovoz-tts-v1.json"

        /** To'liq model ~21,4 MB; undan kichik fayl — uzilib qolgan nusxa. */
        const val MIN_MODEL_BYTES = 21_000_000L

        private const val NATIVE_SEMITONES_MAX = 4f
        /** pitch_shift log F0 ga qo'shiladi: 1 yarim ton ≈ ln(2)/12. */
        private const val LOG_F0_PER_SEMITONE = 0.0578f
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 2.0f

        /** Oxirgi sintezda modelga noma'lum bo'lgani uchun o'qilmagan belgilar (talaffuz buzilishi sababi bo'lishi mumkin). */
        val dropped: MutableSet<Char> = java.util.concurrent.ConcurrentHashMap.newKeySet<Char>()

        /** Eski ko'p spikerli model uchun edi; Ovoz TTS v1 da bo'sh (rollar ton siljitish bilan). */
        @Suppress("UNUSED_PARAMETER")
        fun readSpeakers(work: WorkDir): Map<String, Int> = emptyMap()

        fun modelFiles(work: WorkDir): Pair<File, File> =
            File(work.models, MODEL_FILE) to File(work.models, CONFIG_FILE)

        fun isReady(work: WorkDir): Boolean {
            val (m, c) = modelFiles(work)
            return m.isFile && m.length() >= MIN_MODEL_BYTES && c.isFile && c.length() > 10
        }

        @Suppress("UNUSED_PARAMETER")
        fun load(
            work: WorkDir,
            normalizer: TextNormalizer,
            noiseScale: Float = 0.667f,
            noiseScaleW: Float = 0.4f,
            minLengthScale: Float = 0.8f,
            maxChars: Int = 220,
            pauseS: Float = 0.25f,
            threads: Int = 4,
            baseLengthScale: Float = 1.0f,
            pitchSemitones: Float = 0f,
            userPron: String = ""
        ): VitsSynthesizer {
            val (model, configFile) = modelFiles(work)
            if (!isReady(work)) {
                throw IllegalStateException(
                    "Ovoz komponenti topilmadi yoki to'liq emas.\n" +
                        "Kutiladi:\n  ${model.absolutePath}\n  ${configFile.absolutePath}\n" +
                        "Sozlamalardan «Ovozni qayta o'rnatish» ni bosing yoki ilovani qayta o'rnating."
                )
            }
            val cfg = JSONObject(configFile.readText())
            val sr = cfg.optInt("sample_rate", 24000)
            val syms = cfg.optJSONArray("symbols")
            if (syms != null) {
                var same = syms.length() == UzFrontend.SYMBOLS.size
                if (same) {
                    for (i in 0 until syms.length()) {
                        if (syms.getString(i) != UzFrontend.SYMBOLS[i]) {
                            same = false
                            break
                        }
                    }
                }
                if (!same) throw IllegalStateException("Ovoz sozlamasi (belgilar jadvali) frontend bilan mos emas")
            }

            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads.coerceIn(1, 8))
            }
            Timber.i("Ovoz modeli yuklanmoqda: ${model.name} (${model.length() / 1024 / 1024} MB)")
            val session = env.createSession(model.absolutePath, opts)
            val names = session.inputNames
            val required = setOf("tokens", "stress", "voice", "speed", "pitch_shift", "pitch_range")
            if (!names.containsAll(required)) {
                session.close()
                throw IllegalStateException("Ovoz modeli kirishlari mos emas: $names")
            }
            Timber.i("Ovoz modeli tayyor, sr=$sr")
            return VitsSynthesizer(
                session, env, sr, minLengthScale, maxChars, pauseS, normalizer
            ).also {
                it.baseScale = baseLengthScale
                it.pitchSemitones = pitchSemitones
                it.setUserPronunciations(userPron)
            }
        }

        fun splitText(text: String, maxChars: Int): List<String> {
            val t = text.replace(Regex("\\s+"), " ").trim()
            if (t.length <= maxChars) return listOf(t)
            val sentences = t.split(Regex("(?<=[.!?])\\s+"))
            val chunks = mutableListOf<String>()
            var cur = ""
            for (s in sentences) {
                var sentence = s
                while (sentence.length > maxChars) {
                    var cut = -1
                    val window = sentence.substring(0, minOf(sentence.length, maxChars))
                    val clause = Regex("[,;:]\\s").findAll(window).lastOrNull()
                    if (clause != null && clause.range.first >= maxChars * 4 / 10) cut = clause.range.first + 1
                    if (cut <= 0) {
                        cut = sentence.lastIndexOf(' ', maxChars)
                        if (cut <= 0) cut = maxChars
                    }
                    val piece = sentence.substring(0, cut).trim()
                    if (piece.isNotEmpty()) {
                        if (cur.isNotEmpty()) {
                            chunks += cur
                            cur = ""
                        }
                        chunks += piece
                    }
                    sentence = sentence.substring(cut).trim()
                }
                if (sentence.isEmpty()) continue
                if (cur.isNotEmpty() && cur.length + sentence.length + 1 > maxChars) {
                    chunks += cur
                    cur = sentence
                } else {
                    cur = if (cur.isEmpty()) sentence else "$cur $sentence"
                }
            }
            if (cur.isNotEmpty()) chunks += cur
            return chunks.ifEmpty { listOf(t) }
        }
    }
}
