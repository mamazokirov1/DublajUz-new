package uz.dublaj.tts

import java.math.BigInteger
import java.text.Normalizer
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Ovoz TTS v1 (https://huggingface.co/ali10x/ovoz-tts-v1, Apache-2.0) uchun o'zbekcha matn frontendi:
 * matn -> fonema ID lari + urg'u belgisi. Modelning rasmiy `uz-frontend.mjs` (front end "uz-1") faylidan
 * 1:1 ko'chirilgan; asl JS bilan bir xil natija berishi 2500+ matnda tekshirilgan.
 *
 * MUHIM: bu qoidalar modelga mahkam bog'langan. Model yangilansa, shu fayl ham mos ravishda yangilanishi kerak.
 */
object UzFrontend {
    const val FRONTEND_VERSION = "uz-1"
    /** Model bir gapni shuncha tokengacha o'qiy oladi (uzunroq matn bo'laklanadi). */
    const val MAX_TOKENS = 512

    class Phonemes(
        val symbols: List<String>,
        val ids: LongArray,
        val stress: LongArray,
        /** Jadvalda yo'q bo'lgani uchun o'qilmagan belgilar (diagnostika uchun). */
        val unknown: List<String>
    )

    /** O'qiladigan hech narsa yo'q (faqat tinish belgilari va h.k.). */
    class NothingToPronounce(message: String) : IllegalArgumentException(message)

    // ------------------------------------------------------------ Python regex sinflari -> Java

    private const val W = "\\p{L}\\p{N}_"
    private const val D = "\\p{Nd}"
    private const val S = "\\t-\\r\\x1c-\\x20\\x85\\xa0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000"
    private const val B = "(?:(?<=[" + W + "])(?![" + W + "])|(?<![" + W + "])(?=[" + W + "]))"

    /** Python `re` andozasi -> Java Pattern (\w \d \s \b Unicode bo'yicha). */
    private fun py(source: String): Pattern {
        val out = StringBuilder()
        var inClass = false
        var i = 0
        while (i < source.length) {
            val c = source[i]
            if (c == '\\') {
                i++
                val next = source[i]
                if (next == 'w') out.append(if (inClass) W else "[" + W + "]")
                else if (next == 'd') out.append(if (inClass) D else "[" + D + "]")
                else if (next == 's') out.append(if (inClass) S else "[" + S + "]")
                else if (next == 'b' && !inClass) out.append(B)
                else {
                    out.append(c)
                    out.append(next)
                }
                i++
                continue
            }
            if (c == '[' && !inClass) inClass = true
            else if (c == ']' && inClass) inClass = false
            out.append(c)
            i++
        }
        return Pattern.compile(out.toString())
    }

    private fun sub(p: Pattern, text: String, f: (Matcher) -> String): String {
        val m = p.matcher(text)
        val sb = StringBuilder()
        var last = 0
        while (m.find()) {
            sb.append(text, last, m.start())
            sb.append(f(m))
            last = m.end()
        }
        sb.append(text, last, text.length)
        return sb.toString()
    }

    private fun isPySpace(ch: Char): Boolean {
        val c = ch.code
        return (c in 0x09..0x0d) || (c in 0x1c..0x20) || c == 0x85 || c == 0xa0 || c == 0x1680 ||
            (c in 0x2000..0x200a) || c == 0x2028 || c == 0x2029 || c == 0x202f || c == 0x205f || c == 0x3000
    }

    private fun pyStrip(s: String): String {
        var a = 0
        var b = s.length
        while (a < b && isPySpace(s[a])) a++
        while (b > a && isPySpace(s[b - 1])) b--
        return s.substring(a, b)
    }

    private val SPACES: Pattern = py("\\s+")

    private fun collapse(s: String): String = pyStrip(SPACES.matcher(s).replaceAll(" "))

    private fun pyInt(digits: String): BigInteger {
        var n = BigInteger.ZERO
        var i = 0
        while (i < digits.length) {
            val cp = digits.codePointAt(i)
            i += Character.charCount(cp)
            n = n.multiply(BigInteger.TEN).add(BigInteger.valueOf(Character.digit(cp, 10).toLong()))
        }
        return n
    }

    // ------------------------------------------------------------ uz_text.py: raqamlar va apostroflar

    private val UNITS = arrayOf("nol", "bir", "ikki", "uch", "toʻrt", "besh", "olti", "yetti", "sakkiz", "toʻqqiz")
    private val TENS = arrayOf("", "oʻn", "yigirma", "oʻttiz", "qirq", "ellik", "oltmish", "yetmish", "sakson", "toʻqson")
    private val SCALE_VALUES = arrayOf(BigInteger.TEN.pow(9), BigInteger.TEN.pow(6), BigInteger.valueOf(1000L))
    private val SCALE_NAMES = arrayOf("milliard", "million", "ming")
    private const val NUMBER_VOWELS = "aeiouoʻ"
    private const val TURNED = "‘’`'ʻʼ´"
    private val HUNDRED: BigInteger = BigInteger.valueOf(100L)

    private val CAN1: Pattern = py("([oOgG])[" + TURNED + "]")
    private val CAN2: Pattern = py("(?<=\\w)(?<![oOgG])[" + TURNED + "](?=\\w)")

    fun canonical(text: String): String {
        var t = sub(CAN1, text) { m -> m.group(1) + "ʻ" }
        t = CAN2.matcher(t).replaceAll("ʼ")
        return collapse(t)
    }

    private fun under1000(n: BigInteger): List<String> {
        val words = ArrayList<String>()
        val hundreds = n.divide(HUNDRED)
        val rest = n.mod(HUNDRED)
        if (hundreds.signum() != 0) {
            val gt1 = hundreds.compareTo(BigInteger.ONE) > 0
            if (gt1 && hundreds.compareTo(BigInteger.valueOf(UNITS.size.toLong())) >= 0) {
                throw IndexOutOfBoundsException("list index out of range")
            }
            if (gt1) words.add(UNITS[hundreds.toInt()])
            words.add("yuz")
        }
        val tens = rest.divide(BigInteger.TEN).toInt()
        val units = rest.mod(BigInteger.TEN).toInt()
        if (tens != 0) words.add(TENS[tens])
        if (units != 0) words.add(UNITS[units])
        return words
    }

    private fun cardinal(num: BigInteger): String {
        if (num.signum() == 0) return "nol"
        var n = num
        val words = ArrayList<String>()
        for (k in SCALE_VALUES.indices) {
            val value = SCALE_VALUES[k]
            val count = n.divide(value)
            n = n.mod(value)
            if (count.signum() != 0) {
                if (!(count == BigInteger.ONE && SCALE_NAMES[k] == "ming")) words.addAll(under1000(count))
                words.add(SCALE_NAMES[k])
            }
        }
        words.addAll(under1000(n))
        return words.joinToString(" ")
    }

    private fun ordinal(n: BigInteger): String {
        val words = cardinal(n)
        return words + (if (NUMBER_VOWELS.indexOf(words[words.length - 1]) >= 0) "nchi" else "inchi")
    }

    /** Son so'zga qo'shimcha: -ga/-gacha, k/q dan keyin -ka/-qa bo'ladi. */
    private fun attach(word: String, suffix: String): String {
        if (suffix.isEmpty()) return word
        var suf = suffix
        val last = word[word.length - 1]
        if (suf.startsWith("g") && (last == 'k' || last == 'q')) suf = last.toString() + suf.substring(1)
        return word + suf
    }

    private const val SUFFIX = "(?:\\s?-?(ga|gacha|da|dan|ni|ning|ta|tasi|lik|lar))?\\b"

    private fun decimal(whole: String, frac: String): String {
        val length = frac.codePointCount(0, frac.length)
        var denominator: String
        if (length > 1) {
            val parts = cardinal(BigInteger.TEN.pow(length)).split(" ")
            denominator = parts[parts.size - 1]
        } else {
            denominator = "oʻn"
        }
        if (length == 2) denominator = "yuz"
        else if (length == 3) denominator = "ming"
        return cardinal(pyInt(whole)) + " butun " + denominator + "dan " + cardinal(pyInt(frac))
    }

    private val TIME: Pattern = py("\\b(\\d{1,2}):(\\d{2})" + SUFFIX)
    private val ORDINAL: Pattern = py("\\b(\\d+)-(?=[a-zA-Zʻ])")
    private val GROUPED: Pattern = py("\\b\\d{1,3}(?: \\d{3})+\\b")
    private val DECIMAL_PERCENT: Pattern =
        py("\\b(\\d+),(\\d{1,3})\\s?%(?:\\s?-?(ga|gacha|da|dan|ni|ning|ta|tasi|lik|lar)\\b)?")
    private val PERCENT: Pattern = py("\\b(\\d+)\\s?%(?:\\s?-?(ga|gacha|da|dan|ni|ning|ta|tasi|lik|lar)\\b)?")
    private val DECIMAL: Pattern = py("\\b(\\d+),(\\d{1,3})" + SUFFIX)
    private val NUMBER: Pattern = py("\\b(\\d+)" + SUFFIX)

    private fun nz(s: String?): String = s ?: ""

    fun spoken(text: String): String {
        var t = canonical(text)
        t = sub(TIME, t) { m ->
            val hour = pyInt(m.group(1)!!)
            val minutes = pyInt(m.group(2)!!)
            attach(
                if (minutes.signum() == 0) cardinal(hour) else cardinal(hour) + " " + cardinal(minutes),
                nz(m.group(3))
            )
        }
        t = sub(ORDINAL, t) { m -> ordinal(pyInt(m.group(1)!!)) + " " }
        t = sub(GROUPED, t) { m -> m.group().replace(" ", "") }
        t = sub(DECIMAL_PERCENT, t) { m ->
            attach(decimal(m.group(1)!!, m.group(2)!!) + " foiz", nz(m.group(3)))
        }
        t = sub(PERCENT, t) { m -> attach(cardinal(pyInt(m.group(1)!!)) + " foiz", nz(m.group(2))) }
        t = sub(DECIMAL, t) { m -> attach(decimal(m.group(1)!!, m.group(2)!!), nz(m.group(3))) }
        t = sub(NUMBER, t) { m -> attach(cardinal(pyInt(m.group(1)!!)), nz(m.group(2))) }
        return collapse(t)
    }

    // ------------------------------------------------------------ text.py: belgilar jadvali

    private val SPECIALS = listOf("<pad>", "<bos>", "<eos>", "<sp>", "<unk>")
    private val PUNCTUATION = listOf(",", ".", "?", "!", ";", ":", "\"", "(", ")", "—", "…")
    private val VOWELS = listOf("a", "ɒ", "o", "u", "i", "e")
    private val CONSONANTS = listOf(
        "b", "d", "f", "g", "ʁ", "h", "dʒ", "k", "l", "m", "n", "ŋ", "p", "q", "r", "s", "ʃ", "t", "tʃ",
        "v", "χ", "j", "z", "ʔ"
    )

    /** Model belgilar jadvali (ovoz-tts-v1.json "symbols" bilan bir xil bo'lishi shart). */
    val SYMBOLS: List<String> = SPECIALS + PUNCTUATION + CONSONANTS + VOWELS

    private val SYMBOL_TO_ID: Map<String, Int> = SYMBOLS.withIndex().associate { (i, s) -> s to i }
    private val PHONE_SET: Set<String> = (CONSONANTS + VOWELS).toSet()
    private val VOWEL_SET: Set<String> = VOWELS.toSet()
    private val PUNCT_SET: Set<String> = PUNCTUATION.toSet()

    private val LETTERS: Array<Array<String>> = arrayOf(
        arrayOf("oʻ", "o"), arrayOf("gʻ", "ʁ"), arrayOf("sh", "ʃ"), arrayOf("ch", "tʃ"), arrayOf("ng", "ŋ"),
        arrayOf("a", "a"), arrayOf("o", "ɒ"), arrayOf("u", "u"), arrayOf("i", "i"), arrayOf("e", "e"),
        arrayOf("b", "b"), arrayOf("d", "d"), arrayOf("f", "f"), arrayOf("g", "g"), arrayOf("h", "h"),
        arrayOf("j", "dʒ"), arrayOf("k", "k"), arrayOf("l", "l"), arrayOf("m", "m"),
        arrayOf("n", "n"), arrayOf("p", "p"), arrayOf("q", "q"), arrayOf("r", "r"), arrayOf("s", "s"),
        arrayOf("t", "t"), arrayOf("v", "v"), arrayOf("x", "χ"), arrayOf("y", "j"),
        arrayOf("z", "z"), arrayOf("ʼ", "ʔ"), arrayOf("w", "v")
    )

    /** Tire'dan keyingi urg'usiz yuklamalar: keldi-yu, bo'lsa-da, bilmayman-ku, kim-chi. */
    private val CLITICS = setOf("da", "ta", "ku", "yu", "u", "chi", "mi", "a", "ya", "e", "oq", "yoq", "ey")

    private val CYRILLIC: Map<String, String> = mapOf(
        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "д" to "d", "ё" to "yo", "ж" to "j", "з" to "z",
        "и" to "i", "й" to "y", "к" to "k", "л" to "l", "м" to "m", "н" to "n", "о" to "o", "п" to "p",
        "р" to "r", "с" to "s", "т" to "t", "у" to "u", "ф" to "f", "х" to "x", "ч" to "ch", "ш" to "sh",
        "щ" to "sh", "ъ" to "ʼ", "ы" to "i", "ь" to "", "э" to "e", "ю" to "yu", "я" to "ya", "ў" to "oʻ",
        "қ" to "q", "ғ" to "gʻ", "ҳ" to "h"
    )
    private const val CYRILLIC_VOWELS = "аеёиоуэюяўы"

    private val QUOTES: Map<Char, Char> = mapOf(
        '“' to '"', '”' to '"', '„' to '"', '‟' to '"', '«' to '"', '»' to '"',
        '–' to '—', '―' to '—',
        '[' to '(', '{' to '(', ']' to ')', '}' to ')'
    )

    private val WORD: Pattern = Pattern.compile("[a-zʻʼ]+(?:-[a-zʻʼ]+)*")
    private val STRAY_TURNED: Pattern = Pattern.compile("(?<![oOgG])ʻ")
    private val DOTS: Pattern = Pattern.compile("\\.{3,}")
    private val DASHES: Pattern = py("-{2,}|\\s-\\s|^-\\s|\\s-\$")
    private val COMBINING: Pattern = Pattern.compile("\\p{M}")

    private fun isAlphaStr(s: String): Boolean {
        if (s.isEmpty()) return false
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (!Character.isLetter(cp)) return false
            i += Character.charCount(cp)
        }
        return true
    }

    private fun cyrillicToLatin(text: String): String {
        var has = false
        for (ch in text) {
            if (ch.code in 0x0400..0x04FF) {
                has = true
                break
            }
        }
        if (!has) return text
        val chars = IntArray(text.codePointCount(0, text.length))
        run {
            var idx = 0
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                chars[idx++] = cp
                i += Character.charCount(cp)
            }
        }
        val out = StringBuilder()
        for (i in chars.indices) {
            val ch = String(Character.toChars(chars[i]))
            val lower = ch.lowercase(Locale.ROOT)
            val previous = if (i > 0) String(Character.toChars(chars[i - 1])).lowercase(Locale.ROOT) else " "
            val following = if (i + 1 < chars.size) String(Character.toChars(chars[i + 1])) else " "
            var latin: String
            if (lower == "е") {
                latin = if (!isAlphaStr(previous) || CYRILLIC_VOWELS.contains(previous) || "ъь".contains(previous)) "ye" else "e"
            } else if (lower == "ц") {
                latin = if (CYRILLIC_VOWELS.contains(previous) &&
                    CYRILLIC_VOWELS.contains(following.lowercase(Locale.ROOT))
                ) "ts" else "s"
            } else if (CYRILLIC.containsKey(lower)) {
                latin = CYRILLIC.getValue(lower)
            } else {
                out.append(ch)
                continue
            }
            if (ch != lower && latin.isNotEmpty()) {
                val up = following.codePointCount(0, following.length) == 1 &&
                    Character.isUpperCase(following.codePointAt(0))
                latin = if (up) latin.uppercase(Locale.ROOT)
                else latin.substring(0, 1).uppercase(Locale.ROOT) + latin.substring(1)
            }
            out.append(latin)
        }
        return out.toString()
    }

    fun normalizeText(input: String): String {
        var text = Normalizer.normalize(input, Normalizer.Form.NFC)
        text = cyrillicToLatin(text)
        text = spoken(canonical(text))
        text = text.replace("%", " foiz ")
        val q = StringBuilder()
        for (c in text) q.append(QUOTES[c] ?: c)
        text = q.toString()
        text = STRAY_TURNED.matcher(text).replaceAll("")
        text = DOTS.matcher(text).replaceAll("…")
        text = DASHES.matcher(text).replaceAll(" — ")
        text = Normalizer.normalize(text, Normalizer.Form.NFD)
        text = COMBINING.matcher(text).replaceAll("")
        return collapse(text).lowercase(Locale.ROOT)
    }

    /** Bitta so'z (tiresiz) -> [fonemalar, noma'lum belgilar]. */
    private fun wordPhones(word: String): Pair<List<String>, List<String>> {
        val phones = ArrayList<String>()
        val unknown = ArrayList<String>()
        var i = 0
        while (i < word.length) {
            if (word[i] == 'c' && !word.startsWith("ch", i)) {
                val next = if (i + 1 < word.length) word.substring(i + 1, i + 2) else ""
                phones.add(if (next == "e" || next == "i" || next == "y") "s" else "k")
                i += 1 + (if (next == "k") 1 else 0)
                continue
            }
            if (word.startsWith("ngʻ", i)) {
                phones.add("n")
                i += 1
                continue
            }
            var letter: Array<String>? = null
            for (l in LETTERS) {
                if (word.startsWith(l[0], i)) {
                    letter = l
                    break
                }
            }
            if (letter != null) {
                phones.add(letter[1])
                i += letter[0].length
            } else {
                if (word[i] != 'ʻ') unknown.add(word[i].toString())
                i += 1
            }
        }
        return Pair(phones, unknown)
    }

    private class Piece(
        val punct: String?,
        val phones: List<String>,
        val missing: List<String>,
        val stressed: Int
    )

    /** Matn -> ovozga aylanadigan fonemalar va urg'u (asl Python/JS phonemize() bilan bir xil). */
    fun phonemize(input: String): Phonemes {
        if (pyStrip(input).isEmpty()) throw IllegalArgumentException("text must not be empty")
        val text = normalizeText(input)
        val items = ArrayList<Piece>()

        fun punctRange(from: Int, to: Int, apostropheAsQuote: Boolean) {
            var j = from
            while (j < to) {
                val cp = text.codePointAt(j)
                j += Character.charCount(cp)
                val s = String(Character.toChars(cp))
                if (PUNCT_SET.contains(s)) items.add(Piece(s, emptyList(), emptyList(), -1))
                else if (apostropheAsQuote && s == "'") items.add(Piece("\"", emptyList(), emptyList(), -1))
            }
        }

        var position = 0
        val m = WORD.matcher(text)
        while (m.find()) {
            punctRange(position, m.start(), true)
            position = m.end()
            val parts = m.group().split("-")
            for (index in parts.indices) {
                val part = parts[index]
                val pu = wordPhones(part)
                val phones = pu.first
                val clitic = index > 0 && CLITICS.contains(part)
                var lastVowel = -1
                for (k in phones.indices) if (VOWEL_SET.contains(phones[k])) lastVowel = k
                val stressed = if (clitic || lastVowel < 0) -1 else lastVowel
                items.add(Piece(null, phones, pu.second, stressed))
            }
        }
        punctRange(position, text.length, false)

        val symbols = ArrayList<String>()
        val stress = ArrayList<Int>()
        val unknown = ArrayList<String>()
        symbols.add("<bos>")
        stress.add(0)
        for (piece in items) {
            if (piece.punct != null) {
                if (symbols[symbols.size - 1] != piece.punct) { // "!!" kabi takrorlarni birlashtirish
                    symbols.add(piece.punct)
                    stress.add(0)
                }
                continue
            }
            unknown.addAll(piece.missing)
            var phones = piece.phones
            var st = piece.stressed
            if (phones.isEmpty() && piece.missing.isNotEmpty()) {
                phones = listOf("<unk>")
                st = -1
            }
            if (phones.isEmpty()) continue
            val lastSym = symbols[symbols.size - 1]
            if (PHONE_SET.contains(lastSym) || lastSym == "<unk>") {
                symbols.add("<sp>")
                stress.add(0)
            }
            for (k in phones.indices) {
                symbols.add(phones[k])
                stress.add(if (k == st) 1 else 0)
            }
        }
        symbols.add("<eos>")
        stress.add(0)
        var any = false
        for (s in symbols) {
            if (PHONE_SET.contains(s) || s == "<unk>") {
                any = true
                break
            }
        }
        if (!any) throw NothingToPronounce("the text has nothing to pronounce")
        val ids = LongArray(symbols.size) { SYMBOL_TO_ID.getValue(symbols[it]).toLong() }
        val stressIds = LongArray(stress.size) { stress[it].toLong() }
        return Phonemes(symbols, ids, stressIds, unknown)
    }

    private val LINES: Pattern = Pattern.compile("\\r\\n|[\\n\\r\\u000b\\f\\x1c-\\x1e\\x85\\u2028\\u2029]")
    private val SENTENCE_END: Pattern = py("(?<=[.!?…])\\s+")

    /** Matnni gaplarga bo'ladi: . ! ? … dan keyingi bo'shliqda va qator oxirida. */
    fun splitSentences(text: String): List<String> {
        val out = ArrayList<String>()
        for (line in LINES.split(text, -1)) {
            for (s in SENTENCE_END.split(line, -1)) {
                val t = pyStrip(s)
                if (t.isNotEmpty()) out.add(t)
            }
        }
        return out
    }
}
