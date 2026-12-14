package com.writingstudio.core.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * 공유/저장용 임시 파일(PDF, 백업 ZIP)을 cache/exports 에 만들고 다른 앱에 넘긴다.
 * 원본 데이터 폴더는 외부에 노출하지 않는다.
 */
class ExportFiles(private val context: Context) {

    val exportsDir: File get() = File(context.cacheDir, "exports").also { it.mkdirs() }

    fun newFile(baseName: String, extension: String): File {
        val safe = sanitizeFileName(baseName).ifBlank { "export" }
        return File(exportsDir, "$safe.$extension")
    }

    fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = uriFor(file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }

    fun viewIntent(file: File, mimeType: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(file), mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** 사용자가 고른 위치(SAF: 기기 저장소, Google Drive 등)로 파일을 복사한다. */
    suspend fun copyTo(file: File, target: Uri) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(target, "wt")
            ?: throw IOException("저장 위치를 열 수 없습니다")
        out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
    }

    /** 사용자가 고른 파일(SAF)을 앱 안의 [target] 으로 복사한다. (복원 전 검증용) */
    suspend fun copyFrom(source: Uri, target: File) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(source)
            ?: throw IOException("파일을 열 수 없습니다")
        input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
    }

    /** 하루 넘은 임시 내보내기 파일 정리 */
    fun purgeOld(maxAgeMillis: Long = 24L * 60 * 60 * 1000) {
        val limit = System.currentTimeMillis() - maxAgeMillis
        exportsDir.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.deleteRecursively() }
    }

    companion object {
        private val illegal = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

        fun sanitizeFileName(name: String): String =
            name.replace(illegal, "_").trim().trim('.').take(80)
    }
}
