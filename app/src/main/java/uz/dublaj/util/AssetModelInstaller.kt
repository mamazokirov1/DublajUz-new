package uz.dublaj.util

import android.content.Context
import android.content.res.AssetManager
import timber.log.Timber
import java.io.File

/**
 * APK ichidagi assets/models/ dagi modellarni (Ovoz TTS v1: ovoz-tts-v1.onnx + ovoz-tts-v1.json)
 * ilova papkasiga (WorkDir.models) ko'chiradi. Ilova ochilganda DublajApp chaqiradi; fayl allaqachon
 * to'liq bo'lsa hech narsa qilmaydi (hajmi solishtiriladi), shuning uchun ilova yangilanganda eski yoki
 * yarim nusxa avtomatik almashadi.
 *
 * Fayllar nusxalash paytida `.part` ga yoziladi va tayyor bo'lgach nomi o'zgartiriladi: jarayon o'rtada
 * to'xtasa ham yarim fayl qolmaydi.
 */
object AssetModelInstaller {

    /** Eski (litsenziyasi muammoli) VITS modeli: yangilangan ilovada kerak emas, joyni bo'shatamiz. */
    private val LEGACY_FILES = listOf("vits_uzbek.onnx", "uz_tts_base.json")

    /** Faqat shu turdagi fayllar ko'chiriladi (README va h.k. emas). */
    private val EXTENSIONS = setOf("onnx", "json", "bin")

    /**
     * @param force true bo'lsa mavjud fayllar ham qayta yoziladi («Ovozni qayta o'rnatish»).
     * @return nusxa qilingan fayllar soni
     */
    @Synchronized
    fun installIfNeeded(context: Context, work: WorkDir, force: Boolean = false): Int {
        var count = 0
        try {
            work.models.mkdirs()
            for (name in LEGACY_FILES) {
                val old = File(work.models, name)
                if (old.isFile && old.delete()) Timber.i("Eski ovoz fayli o'chirildi: $name")
            }
            count += copyAssetTree(context.assets, "models", work.models, force)
        } catch (e: Exception) {
            Timber.w(e, "Asset models install")
        }
        return count
    }

    private fun assetLength(am: AssetManager, path: String): Long = try {
        am.openFd(path).use { it.length }
    } catch (_: Exception) {
        -1L
    }

    private fun copyAssetTree(am: AssetManager, assetPath: String, destDir: File, force: Boolean): Int {
        val list = try {
            am.list(assetPath) ?: return 0
        } catch (_: Exception) {
            return 0
        }
        var n = 0
        destDir.mkdirs()
        for (name in list) {
            val childAsset = "$assetPath/$name"
            val children = try { am.list(childAsset) } catch (_: Exception) { null }
            if (children != null && children.isNotEmpty()) {
                n += copyAssetTree(am, childAsset, File(destDir, name), force)
                continue
            }
            if (name.substringAfterLast('.', "").lowercase() !in EXTENSIONS) continue
            val dest = File(destDir, name)
            val expected = assetLength(am, childAsset)
            val upToDate = dest.isFile && dest.length() > 0 &&
                (if (expected > 0) dest.length() == expected else dest.length() > 10)
            if (upToDate && !force) continue
            val part = File(destDir, "$name.part")
            try {
                am.open(childAsset).use { input ->
                    part.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
                }
                if (expected > 0 && part.length() != expected) {
                    throw IllegalStateException("$name to'liq ko'chmadi (${part.length()} / $expected bayt)")
                }
                if (dest.exists()) dest.delete()
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                Timber.i("Asset → ${dest.absolutePath} (${dest.length() / 1024} KB)")
                n++
            } catch (e: Exception) {
                part.delete()
                Timber.w(e, "copy $childAsset")
            }
        }
        return n
    }
}
