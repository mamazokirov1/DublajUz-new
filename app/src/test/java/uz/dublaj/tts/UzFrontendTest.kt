package uz.dublaj.tts

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** UzFrontend asl uz-frontend.mjs (Node) bilan bir xil natija berishini tekshiradi. Kutilgan qiymatlar Node'da hisoblangan. */
class UzFrontendTest {
    @Test fun parity0() {
        val r = UzFrontend.phonemize("Assalomu alaykum! Bugun havo ochiq, harorat 12 daraja.")
        assertArrayEquals(longArrayOf(1L, 40L, 31L, 31L, 40L, 24L, 41L, 25L, 43L, 3L, 40L, 24L, 40L, 37L, 23L, 43L, 25L, 8L, 16L, 43L, 19L, 43L, 26L, 3L, 21L, 40L, 35L, 41L, 3L, 41L, 34L, 44L, 29L, 5L, 21L, 40L, 30L, 41L, 30L, 40L, 33L, 3L, 42L, 26L, 3L, 44L, 23L, 23L, 44L, 3L, 17L, 40L, 30L, 40L, 22L, 40L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L), r.stress)
        assertEquals("assalomu alaykum! bugun havo ochiq, harorat oʻn ikki daraja.", UzFrontend.normalizeText("Assalomu alaykum! Bugun havo ochiq, harorat 12 daraja."))
    }
    @Test fun parity1() {
        val r = UzFrontend.phonemize("Men O'zbekistonda yashayman. G'ijduvon va Mang'it shaharlari.")
        assertArrayEquals(longArrayOf(1L, 25L, 45L, 26L, 3L, 42L, 38L, 16L, 45L, 23L, 44L, 31L, 33L, 41L, 26L, 17L, 40L, 3L, 37L, 40L, 32L, 40L, 37L, 25L, 40L, 26L, 6L, 20L, 44L, 22L, 17L, 43L, 35L, 41L, 26L, 3L, 35L, 40L, 3L, 25L, 40L, 26L, 20L, 44L, 33L, 3L, 32L, 40L, 21L, 40L, 30L, 24L, 40L, 30L, 44L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L), r.stress)
        assertEquals("men oʻzbekistonda yashayman. gʻijduvon va mangʻit shaharlari.", UzFrontend.normalizeText("Men O'zbekistonda yashayman. G'ijduvon va Mang'it shaharlari."))
    }
    @Test fun parity2() {
        val r = UzFrontend.phonemize("Soat 14:30 da uchrashamiz, 9:00 ga kelaman.")
        assertArrayEquals(longArrayOf(1L, 31L, 41L, 40L, 33L, 3L, 42L, 26L, 3L, 33L, 42L, 30L, 33L, 3L, 42L, 33L, 33L, 44L, 38L, 17L, 40L, 3L, 43L, 34L, 30L, 40L, 32L, 40L, 25L, 44L, 38L, 5L, 33L, 42L, 29L, 29L, 44L, 38L, 19L, 40L, 3L, 23L, 45L, 24L, 40L, 25L, 40L, 26L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L), r.stress)
        assertEquals("soat oʻn toʻrt oʻttizda uchrashamiz, toʻqqizga kelaman.", UzFrontend.normalizeText("Soat 14:30 da uchrashamiz, 9:00 ga kelaman."))
    }
    @Test fun parity3() {
        val r = UzFrontend.phonemize("15-noyabr, 2026-yil, 3-qavatida, 1-o'rinni egalladi.")
        assertArrayEquals(longArrayOf(1L, 42L, 26L, 3L, 16L, 45L, 32L, 44L, 26L, 34L, 44L, 3L, 26L, 41L, 37L, 40L, 16L, 30L, 5L, 44L, 23L, 23L, 44L, 3L, 25L, 44L, 27L, 3L, 37L, 44L, 19L, 44L, 30L, 25L, 40L, 3L, 41L, 24L, 33L, 44L, 26L, 34L, 44L, 3L, 37L, 44L, 24L, 5L, 43L, 34L, 44L, 26L, 34L, 44L, 3L, 29L, 40L, 35L, 40L, 33L, 44L, 17L, 40L, 5L, 16L, 44L, 30L, 44L, 26L, 34L, 44L, 3L, 42L, 30L, 44L, 26L, 26L, 44L, 3L, 45L, 19L, 40L, 24L, 24L, 40L, 17L, 44L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L), r.stress)
        assertEquals("oʻn beshinchi noyabr, ikki ming yigirma oltinchi yil, uchinchi qavatida, birinchi oʻrinni egalladi.", UzFrontend.normalizeText("15-noyabr, 2026-yil, 3-qavatida, 1-o'rinni egalladi."))
    }
    @Test fun parity4() {
        val r = UzFrontend.phonemize("Narxi 6 500 000 so'm, 15% chegirma, 12% ga oshdi, 4,5 foiz va 3,14 butun.")
        assertArrayEquals(longArrayOf(1L, 26L, 40L, 30L, 36L, 44L, 3L, 41L, 24L, 33L, 44L, 3L, 25L, 44L, 24L, 24L, 44L, 41L, 26L, 3L, 16L, 45L, 32L, 3L, 37L, 43L, 38L, 3L, 25L, 44L, 27L, 3L, 31L, 42L, 25L, 5L, 42L, 26L, 3L, 16L, 45L, 32L, 3L, 18L, 41L, 44L, 38L, 3L, 34L, 45L, 19L, 44L, 30L, 25L, 40L, 5L, 42L, 26L, 3L, 44L, 23L, 23L, 44L, 3L, 18L, 41L, 44L, 38L, 19L, 40L, 3L, 41L, 32L, 17L, 44L, 5L, 33L, 42L, 30L, 33L, 3L, 16L, 43L, 33L, 43L, 26L, 3L, 42L, 26L, 17L, 40L, 26L, 3L, 16L, 45L, 32L, 3L, 18L, 41L, 44L, 38L, 3L, 35L, 40L, 3L, 43L, 34L, 3L, 16L, 43L, 33L, 43L, 26L, 3L, 37L, 43L, 38L, 17L, 40L, 26L, 3L, 42L, 26L, 3L, 33L, 42L, 30L, 33L, 3L, 16L, 43L, 33L, 43L, 26L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L), r.stress)
        assertEquals("narxi olti million besh yuz ming soʻm, oʻn besh foiz chegirma, oʻn ikki foizga oshdi, toʻrt butun oʻndan besh foiz va uch butun yuzdan oʻn toʻrt butun.", UzFrontend.normalizeText("Narxi 6 500 000 so'm, 15% chegirma, 12% ga oshdi, 4,5 foiz va 3,14 butun."))
    }
    @Test fun parity5() {
        val r = UzFrontend.phonemize("Kelding-ku, bo'lsa-da, bilmayman-ku, kim-chi?")
        assertArrayEquals(longArrayOf(1L, 23L, 45L, 24L, 17L, 44L, 27L, 3L, 23L, 43L, 5L, 16L, 42L, 24L, 31L, 40L, 3L, 17L, 40L, 5L, 16L, 44L, 24L, 25L, 40L, 37L, 25L, 40L, 26L, 3L, 23L, 43L, 5L, 23L, 44L, 25L, 3L, 34L, 44L, 7L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L), r.stress)
        assertEquals("kelding-ku, boʻlsa-da, bilmayman-ku, kim-chi?", UzFrontend.normalizeText("Kelding-ku, bo'lsa-da, bilmayman-ku, kim-chi?"))
    }
    @Test fun parity6() {
        val r = UzFrontend.phonemize("Ma'lumot, san'at, qur'on, ta'lim, sa’d, mo‘jiza, g‘oya.")
        assertArrayEquals(longArrayOf(1L, 25L, 40L, 39L, 24L, 43L, 25L, 41L, 33L, 5L, 31L, 40L, 26L, 39L, 40L, 33L, 5L, 29L, 43L, 30L, 39L, 41L, 26L, 5L, 33L, 40L, 39L, 24L, 44L, 25L, 5L, 31L, 40L, 39L, 17L, 5L, 25L, 42L, 22L, 44L, 38L, 40L, 5L, 20L, 41L, 37L, 40L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L), r.stress)
        assertEquals("maʼlumot, sanʼat, qurʼon, taʼlim, saʼd, moʻjiza, gʻoya.", UzFrontend.normalizeText("Ma'lumot, san'at, qur'on, ta'lim, sa’d, mo‘jiza, g‘oya."))
    }
    @Test fun parity7() {
        val r = UzFrontend.phonemize("Электрон почта: ўзбек тилида ёзилган матн. Шаҳар, Ёшлик, цирк, цех, Ўзбекистон, ҚАЙТА.")
        assertArrayEquals(longArrayOf(1L, 45L, 24L, 45L, 23L, 33L, 30L, 41L, 26L, 3L, 28L, 41L, 34L, 33L, 40L, 10L, 42L, 38L, 16L, 45L, 23L, 3L, 33L, 44L, 24L, 44L, 17L, 40L, 3L, 37L, 41L, 38L, 44L, 24L, 19L, 40L, 26L, 3L, 25L, 40L, 33L, 26L, 6L, 32L, 40L, 21L, 40L, 30L, 5L, 37L, 41L, 32L, 24L, 44L, 23L, 5L, 31L, 44L, 30L, 23L, 5L, 31L, 45L, 36L, 5L, 42L, 38L, 16L, 45L, 23L, 44L, 31L, 33L, 41L, 26L, 5L, 29L, 40L, 37L, 33L, 40L, 6L, 2L), r.ids)
        assertArrayEquals(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 0L, 0L), r.stress)
        assertEquals("elektron pochta: oʻzbek tilida yozilgan matn. shahar, yoshlik, sirk, sex, oʻzbekiston, qayta.", UzFrontend.normalizeText("Электрон почта: ўзбек тилида ёзилган матн. Шаҳар, Ёшлик, цирк, цех, Ўзбекистон, ҚАЙТА."))
    }
    @Test(expected = UzFrontend.NothingToPronounce::class) fun onlyPunctuationFails() {
        UzFrontend.phonemize("!!! ??? ...")
    }
    @Test fun symbolsMatchModelConfig() {
        assertEquals(46, UzFrontend.SYMBOLS.size)
    }
}
