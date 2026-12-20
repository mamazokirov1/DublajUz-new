package uz.dublaj.util

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import timber.log.Timber
import uz.dublaj.stt.WhisperRecognizer

/**
 * Foydalanuvchi tanlagan papkadan (Storage Access Framework) model fayllarini topib,
 * ilova papkasiga nusxalaydi. "Barcha fayllarga kirish" (MANAGE_EXTERNAL_STORAGE) kerak EMAS —
 * bu Google Play siyosatiga mos.
 */
object StorageScanner {

    private const val MB = 1024L * 1024L
    private val WHISPER_BY_FILE: Map<String, WhisperRecognizer.Companion.ModelInfo> =
        WhisperRecognizer.MODEL_OPTIONS.associateBy { it.fileName }

    class ScanResult(val whisper: Map<String, DocumentFile>)

    class ImportReport(val copied: Int, val found: Int, val notFound: List<String>)

    private fun scan(root: DocumentFile): ScanResult {
        val whisper = HashMap<String, DocumentFile>()
        var visited = 0

        fun visit(dir: DocumentFile, depth: Int) {
            if (depth > 4 || visited > 3000) return
            for (f in dir.listFiles()) {
                visited++
                val name = f.name ?: continue
                if (f.isDirectory) {
                    visit(f, depth + 1)
                } else if (name in WHISPER_BY_FILE) {
                    whisper.putIfAbsent(name, f)
                }
            }
        }
        visit(root, 0)
        Timber.i("Scan: whisper=${whisper.keys} visited=$visited")
        return ScanResult(whisper)
    }

    /** Tanlangan papkadan topilgan modellarni nusxalaydi (bor va to'liq bo'lsa o'tkazib yuboradi). */
    fun importFromTree(context: Context, tree: Uri, work: WorkDir, onProgress: (String) -> Unit): ImportReport {
        val root = DocumentFile.fromTreeUri(context, tree)
            ?: throw IllegalStateException("Papka ochilmadi")
        onProgress("Papka qidirilmoqda…")
        val r = scan(root)
        var copied = 0
        var found = 0
        val notFound = ArrayList<String>()

        if (r.whisper.isEmpty()) notFound.add("Matn aniqlash fayli (ggml-base.bin, ggml-small.bin yoki ggml-tiny.bin)")
        for ((name, src) in r.whisper) {
            found++
            val info = WHISPER_BY_FILE.getValue(name)
            if (src.length() < info.minBytes) {
                Timber.w("Whisper $name to'liq emas (${src.length()} bayt), o'tkazildi")
                continue
            }
            val dest = java.io.File(work.models, name)
            if (isSame(src, dest)) continue
            copy(context, src, dest, "Matn aniqlash (${info.id})", onProgress); copied++
        }

        return ImportReport(copied, found, notFound)
    }

    private fun isSame(src: DocumentFile, dest: java.io.File) = dest.isFile && dest.length() == src.length()

    private fun copy(context: Context, src: DocumentFile, dest: java.io.File, label: String, onProgress: (String) -> Unit) {
        dest.parentFile?.mkdirs()
        val total = src.length()
        FileUtils.ensureSpace(dest.parentFile!!, total + 50L * MB)
        val part = java.io.File(dest.parentFile, dest.name + ".part")
        val input = context.contentResolver.openInputStream(src.uri)
            ?: throw IllegalStateException("Fayl ochilmadi: ${src.name}")
        input.use { ins ->
            part.outputStream().use { out ->
                val buf = ByteArray(256 * 1024)
                var done = 0L
                var lastReport = 0L
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (done - lastReport >= 4 * MB) {
                        lastReport = done
                        onProgress("$label: ${done / MB} / ${total / MB} MB")
                    }
                }
            }
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
        }
        Timber.i("Import: ${src.name} → ${dest.path}")
    }
}
